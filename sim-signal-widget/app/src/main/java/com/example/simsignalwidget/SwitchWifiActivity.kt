package com.example.simsignalwidget

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings

/**
 * ウィジェットの「Wi-Fi切替」から呼ばれ、Android 標準の Wi-Fi 選択パネル
 * （画面下から出るネットワーク一覧）を開く。一覧で接続先をタップすれば切り替わる。
 *
 * ※ Android 10 以降、一般アプリが保存済み Wi-Fi へ勝手に接続先を切り替えることは
 *   できない仕様のため、標準パネルを開く方式にしている。
 */
class SwitchWifiActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val candidates = listOf(
            Intent(Settings.Panel.ACTION_WIFI),
            Intent(Settings.ACTION_WIFI_SETTINGS),
        )
        for (intent in candidates) {
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                break
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        finish()
    }
}
