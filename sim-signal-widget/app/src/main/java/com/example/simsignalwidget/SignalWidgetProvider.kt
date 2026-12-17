package com.example.simsignalwidget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

class SignalWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (SignalService.running) {
            SignalService.requestRefresh()
        } else {
            WidgetRenderer.render(context, null, null, null, "停止中 — タップして開始")
        }
    }
}
