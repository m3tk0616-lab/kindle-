package com.example.simsignalwidget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 再起動後、ユーザーが「開始」していた場合のみ自動で再開する */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (Prefs.isEnabled(context)) {
            try {
                SignalService.start(context)
            } catch (e: Exception) {
                // 起動制限で開始できない端末ではウィジェットのタップで再開してもらう
            }
        }
    }
}
