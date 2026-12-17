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

    private data class Row(val slot: Int, val carrier: Int, val type: Int, val bars: Int, val dbm: Int, val speed: Int)

    /**
     * @param sims 読み取った SIM 情報（null = 未取得 / 停止中）
     * @param rxBps 受信速度 (bit/s) 、null = 計測不可
     * @param txBps 送信速度 (bit/s) 、null = 計測不可
     */
    fun render(context: Context, sims: List<SimInfo>?, rxBps: Long?, txBps: Long?, status: String) {
        val mgr = AppWidgetManager.getInstance(context)
        val widgetIds = mgr.getAppWidgetIds(ComponentName(context, SignalWidgetProvider::class.java))
        if (widgetIds.isEmpty()) return

        val v = RemoteViews(context.packageName, R.layout.widget_signal)

        for (slot in 0..1) {
            val r = ids[slot]
            v.setTextViewText(r.slot, "SIM${slot + 1}")
            val sim = sims?.firstOrNull { it.slot == slot }
            if (sim == null) {
                v.setTextViewText(r.carrier, if (sims == null) "—" else "SIMなし")
                v.setTextViewText(r.type, "")
                v.setTextViewText(r.bars, "▯▯▯▯")
                v.setTextColor(r.bars, 0xFF606060.toInt())
                v.setTextViewText(r.dbm, "")
                v.setTextViewText(r.speed, "")
                continue
            }
            v.setTextViewText(r.carrier, sim.carrier + if (sim.isDataSim) "  [データ]" else "")
            v.setTextViewText(r.type, sim.type)
            v.setTextViewText(r.bars, "▮".repeat(sim.level) + "▯".repeat(4 - sim.level))
            v.setTextColor(r.bars, levelColor(sim.level))
            v.setTextViewText(r.dbm, sim.dbm?.let { "$it dBm" } ?: "")
            v.setTextViewText(
                r.speed,
                if (sim.isDataSim) "↓${fmt(rxBps)} ↑${fmt(txBps)}" else "待機中",
            )
        }
        v.setTextViewText(R.id.status, status)

        val tap = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        v.setOnClickPendingIntent(R.id.root, tap)

        mgr.updateAppWidget(widgetIds, v)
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
