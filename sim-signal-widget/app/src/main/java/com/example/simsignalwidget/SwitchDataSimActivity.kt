package com.example.simsignalwidget

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast

/**
 * ウィジェットの「データSIM切替」ボタンから呼ばれ、
 * 端末の「データ通信に使う SIM」を選ぶ設定画面を直接開く。
 *
 * ※ Android の仕様で、一般アプリがデータ SIM を勝手に切り替えることはできない
 *   （システム専用権限が必要）。そのため設定画面を最短で開く方式にしている。
 */
class SwitchDataSimActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Intent(Settings.ACTION_MANAGE_ALL_SIM_PROFILES_SETTINGS))
            add(Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS))
            add(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            add(Intent(Settings.ACTION_SETTINGS))
        }

        for (intent in candidates) {
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                Toast.makeText(this, "「モバイルデータ」で楽天 / povo を選んでください", Toast.LENGTH_LONG).show()
                break
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        finish()
    }
}
