package com.example.simsignalwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WidgetRenderer {

    private val ids = listOf(
        Row(R.id.slot1, R.id.carrier1, R.id.type1, R.id.bars1, R.id.dbm1, R.id.speed1),
        Row(R.id.slot2, R.id.carrier2, R.id.type2, R.id.bars2, R.id.dbm2, R.id.speed2),
    )

    private val rowIds = listOf(R.id.row1, R.id.row2)

    private data class Row(val slot: Int, val carrier: Int, val type: Int, val bars: Int, val dbm: Int, val speed: Int)

    /**
     * @param sims 読み取った SIM 情報（null = 未取得 / 停止中）
     * @param rxBps 受信速度 (bit/s) 、null = 計測不可
     * @param txBps 送信速度 (bit/s) 、null = 計測不可
     */
    fun render(
        context: Context,
        sims: List<SimInfo>?,
        rxBps: Long?,
        txBps: Long?,
        status: String,
        wifi: List<WifiStatus>? = null,
        wifiRx: Long? = null,
        wifiTx: Long? = null,
    ) {
        val mgr = AppWidgetManager.getInstance(context)
        val widgetIds = mgr.getAppWidgetIds(ComponentName(context, SignalWidgetProvider::class.java))
        if (widgetIds.isEmpty()) return

        val v = RemoteViews(context.packageName, R.layout.widget_signal)

        // ── 上部: いまデータ通信に使っている SIM を大きく表示 ──
        val dataSim = sims?.firstOrNull { it.isDataSim }
        if (dataSim != null) {
            v.setTextViewText(R.id.dataHeader, "データ通信: ${dataSim.name}（SIM${dataSim.slot + 1}）")
            v.setInt(R.id.dataHeader, "setBackgroundResource", when (SimReader.brandOf(dataSim)) {
                SimReader.Brand.RAKUTEN -> R.drawable.header_rakuten
                SimReader.Brand.POVO -> R.drawable.header_povo
                SimReader.Brand.OTHER -> R.drawable.header_other
            })
        } else {
            v.setTextViewText(R.id.dataHeader, if (sims == null) "データ通信: —" else "データ通信: オフ")
            v.setInt(R.id.dataHeader, "setBackgroundResource", R.drawable.header_bg)
        }

        for (slot in 0..1) {
            val r = ids[slot]
            v.setTextViewText(r.slot, "SIM${slot + 1}")
            val sim = sims?.firstOrNull { it.slot == slot }
            v.setInt(rowIds[slot], "setBackgroundResource",
                if (sim?.isDataSim == true) when (SimReader.brandOf(sim)) {
                    SimReader.Brand.RAKUTEN -> R.drawable.row_data_rakuten
                    SimReader.Brand.POVO -> R.drawable.row_data_povo
                    SimReader.Brand.OTHER -> R.drawable.row_data_other
                } else 0)
            if (sim == null) {
                v.setTextViewText(r.carrier, if (sims == null) "—" else "SIMなし")
                v.setTextViewText(r.type, "")
                v.setTextViewText(r.bars, "▯▯▯▯")
                v.setTextColor(r.bars, 0xFF606060.toInt())
                v.setTextViewText(r.dbm, "")
                v.setTextViewText(r.speed, "")
                continue
            }
            v.setTextViewText(r.slot, if (sim.isDataSim) "▶SIM${slot + 1}" else "SIM${slot + 1}")
            val label = if (sim.carrier == "圏外" || sim.carrier.equals(sim.name, ignoreCase = true)) {
                if (sim.carrier == "圏外") "${sim.name}（圏外）" else sim.name
            } else {
                "${sim.name}（${sim.carrier}）"
            }
            v.setTextViewText(r.carrier, label)
            v.setTextViewText(r.type, sim.type)
            v.setTextViewText(r.bars, "▮".repeat(sim.level) + "▯".repeat(4 - sim.level))
            v.setTextColor(r.bars, levelColor(sim.level))
            v.setTextViewText(r.dbm, sim.dbm?.let { "$it dBm" } ?: "")
            v.setTextViewText(
                r.speed,
                if (sim.isDataSim) "↓${fmt(rxBps)} ↑${fmt(txBps)}" else "待機中",
            )
        }
        renderWifi(v, wifi, wifiRx, wifiTx)
        v.setTextViewText(R.id.status, status)

        val tap = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        v.setOnClickPendingIntent(R.id.root, tap)

        val switch = PendingIntent.getActivity(
            context, 1,
            Intent(context, SwitchDataSimActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        v.setOnClickPendingIntent(R.id.btnSwitch, switch)

        // Wi-Fi 切替: ボタンと Wi-Fi の各行どちらからでも Wi-Fi 選択パネルを開く
        val wifiPanel = PendingIntent.getActivity(
            context, 2,
            Intent(context, SwitchWifiActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        v.setOnClickPendingIntent(R.id.btnWifi, wifiPanel)
        v.setOnClickPendingIntent(R.id.wifiRow1, wifiPanel)
        v.setOnClickPendingIntent(R.id.wifiRow2, wifiPanel)

        mgr.updateAppWidget(widgetIds, v)
    }

    private val wifiRows = listOf(
        intArrayOf(R.id.wifiRow1, R.id.wifiName1, R.id.wifiBars1, R.id.wifiDetail1, R.id.wifiSpeed1),
        intArrayOf(R.id.wifiRow2, R.id.wifiName2, R.id.wifiBars2, R.id.wifiDetail2, R.id.wifiSpeed2),
    )

    private fun renderWifi(v: RemoteViews, wifi: List<WifiStatus>?, rx: Long?, tx: Long?) {
        for (i in 0..1) {
            val (row, name, bars, detail, speed) = wifiRows[i].toList()
            val w = wifi?.getOrNull(i)
            if (w == null) {
                v.setViewVisibility(row, if (i == 0) android.view.View.VISIBLE else android.view.View.GONE)
                if (i == 0) {
                    v.setTextViewText(name, "Wi-Fi —")
                    v.setTextViewText(bars, "")
                    v.setTextViewText(detail, "")
                    v.setTextViewText(speed, "")
                }
                continue
            }
            v.setViewVisibility(row, android.view.View.VISIBLE)
            v.setInt(row, "setBackgroundResource", if (w.connected) R.drawable.row_wifi_connected else 0)
            v.setTextViewText(name, (if (w.connected) "▶" else "") + w.label)
            v.setTextViewText(bars, if (w.found) "▮".repeat(w.level) + "▯".repeat(4 - w.level) else "▯▯▯▯")
            v.setTextColor(bars, if (w.found) levelColor(w.level) else 0xFF606060.toInt())
            v.setTextViewText(detail, listOfNotNull(
                w.rssi?.let { "$it dBm" }, w.band, w.standard,
                w.linkMbps?.let { "リンク${it}Mbps" },
            ).joinToString(" "))
            v.setTextViewText(speed, when {
                w.connected -> "↓${fmt(rx)} ↑${fmt(tx)}"
                w.found -> "未接続"
                else -> ""
            })
        }
    }

    fun nowLabel(): String = SimpleDateFormat("HH:mm:ss", Locale.JAPAN).format(Date()) + " 更新"

    private fun levelColor(level: Int): Int = when (level) {
        0 -> 0xFFE53935.toInt()
        1 -> 0xFFFF7043.toInt()
        2 -> 0xFFFFC107.toInt()
        else -> 0xFF4CAF50.toInt()
    }

    private fun fmt(bps: Long?): String = when {
        bps == null -> "—"
        bps >= 1_000_000 -> String.format(Locale.US, "%.1fMbps", bps / 1_000_000.0)
        bps >= 1_000 -> String.format(Locale.US, "%.0fkbps", bps / 1_000.0)
        else -> "${bps}bps"
    }
}
