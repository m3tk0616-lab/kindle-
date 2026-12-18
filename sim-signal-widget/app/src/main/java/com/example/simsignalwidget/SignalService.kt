package com.example.simsignalwidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.TrafficStats
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager

/**
 * 5秒ごとに SIM 情報を読み取ってウィジェットを書き換える常駐サービス。
 * 画面オフ中は更新を止めて電池消費を抑える。
 */
class SignalService : Service() {

    companion object {
        const val INTERVAL_MS = 5_000L
        private const val CHANNEL_ID = "signal_widget"
        private const val NOTIF_ID = 1

        @Volatile
        var running = false
            private set

        private var instance: SignalService? = null

        fun start(context: Context) {
            context.startForegroundService(Intent(context, SignalService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SignalService::class.java))
        }

        fun requestRefresh() {
            instance?.let { it.handler.post { it.tick(reschedule = false) } }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val callbacks = mutableMapOf<Int, TelephonyCallback>()

    private var lastRx = -1L
    private var lastTx = -1L
    private var lastTime = 0L

    private val loop = Runnable { tick(reschedule = true) }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> handler.removeCallbacks(loop)
                Intent.ACTION_SCREEN_ON -> {
                    handler.removeCallbacks(loop)
                    lastRx = -1 // 画面オフ中の通信量で速度が跳ねないようリセット
                    handler.post(loop)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        running = true
        createChannel()
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            // Wi-Fi 名の取得には位置情報が必要。許可済みなら location タイプも付ける
            val withLocation = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            try {
                if (WifiReader.hasLocation(this)) {
                    startForeground(NOTIF_ID, notif, withLocation)
                } else {
                    startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                }
            } catch (e: Exception) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            }
        } else {
            startForeground(NOTIF_ID, notif)
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
        if (getSystemService(PowerManager::class.java)?.isInteractive != false) {
            handler.post(loop)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        unregisterDisplayCallbacks()
        running = false
        instance = null
        WidgetRenderer.render(this, null, null, null, "停止中 — タップして開始")
        super.onDestroy()
    }

    private fun tick(reschedule: Boolean) {
        try {
            syncDisplayCallbacks()
            val sims = SimReader.read(this)
            val sp = measureSpeed()
            val wifi = WifiReader.read(this, WifiPrefs.get(this))
            val status = if (sims.isEmpty()) "電話の権限を許可してください" else WidgetRenderer.nowLabel()
            WidgetRenderer.render(this, sims, sp.mobileRx, sp.mobileTx, status, wifi, sp.wifiRx, sp.wifiTx)
        } catch (e: Exception) {
            WidgetRenderer.render(this, null, null, null, "取得エラー: ${e.javaClass.simpleName}")
        }
        if (reschedule) {
            handler.removeCallbacks(loop)
            handler.postDelayed(loop, INTERVAL_MS)
        }
    }

    private data class Speeds(val mobileRx: Long?, val mobileTx: Long?, val wifiRx: Long?, val wifiTx: Long?)

    private var lastTotalRx = -1L
    private var lastTotalTx = -1L

    /**
     * 実測スループット (bit/s)。
     * モバイル: データ用 SIM の通信量（データ通信は1枚でしか行われない）。
     * Wi-Fi: 端末全体の通信量 − モバイル通信量 で算出。
     */
    private fun measureSpeed(): Speeds {
        val rx = TrafficStats.getMobileRxBytes()
        val tx = TrafficStats.getMobileTxBytes()
        val trx = TrafficStats.getTotalRxBytes()
        val ttx = TrafficStats.getTotalTxBytes()
        val now = SystemClock.elapsedRealtime()
        val unsupported = TrafficStats.UNSUPPORTED.toLong()
        if (rx == unsupported || tx == unsupported || trx == unsupported || ttx == unsupported) {
            return Speeds(null, null, null, null)
        }
        val result = if (lastRx >= 0 && now > lastTime) {
            val sec = (now - lastTime) / 1000.0
            fun bps(cur: Long, prev: Long) = ((cur - prev).coerceAtLeast(0) * 8 / sec).toLong()
            val mRx = bps(rx, lastRx)
            val mTx = bps(tx, lastTx)
            Speeds(
                mRx, mTx,
                (bps(trx, lastTotalRx) - mRx).coerceAtLeast(0),
                (bps(ttx, lastTotalTx) - mTx).coerceAtLeast(0),
            )
        } else {
            Speeds(null, null, null, null)
        }
        lastRx = rx; lastTx = tx; lastTotalRx = trx; lastTotalTx = ttx; lastTime = now
        return result
    }

    /** 5G (NSA) / 4G+ の表示判定のため、SIM ごとに表示用ネットワーク種別を監視 (Android 12+) */
    private fun syncDisplayCallbacks() {
        if (Build.VERSION.SDK_INT < 31) return
        val base = getSystemService(TelephonyManager::class.java) ?: return
        val current = SimReader.activeSubIds(this).map { it.second }.toSet()

        (callbacks.keys - current).forEach { subId ->
            callbacks.remove(subId)?.let { base.unregisterTelephonyCallback(it) }
            SimReader.overrideTypes.remove(subId)
        }
        (current - callbacks.keys).forEach { subId ->
            val cb = object : TelephonyCallback(), TelephonyCallback.DisplayInfoListener {
                override fun onDisplayInfoChanged(info: TelephonyDisplayInfo) {
                    SimReader.overrideTypes[subId] = info.overrideNetworkType
                }
            }
            try {
                base.createForSubscriptionId(subId).registerTelephonyCallback(mainExecutor, cb)
                callbacks[subId] = cb
            } catch (_: SecurityException) {
            }
        }
    }

    private fun unregisterDisplayCallbacks() {
        if (Build.VERSION.SDK_INT < 31) return
        val base = getSystemService(TelephonyManager::class.java) ?: return
        callbacks.values.forEach { base.unregisterTelephonyCallback(it) }
        callbacks.clear()
    }

    private fun createChannel() {
        val ch = NotificationChannel(CHANNEL_ID, "ウィジェット更新", NotificationManager.IMPORTANCE_MIN)
        ch.setShowBadge(false)
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_signal)
            .setContentTitle("SIM電波ウィジェット")
            .setContentText("5秒ごとに更新中（画面オフ中は停止）")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }
}
