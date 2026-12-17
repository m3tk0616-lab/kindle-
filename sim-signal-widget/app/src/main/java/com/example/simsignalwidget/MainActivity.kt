package com.example.simsignalwidget

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView

class MainActivity : Activity() {

    private val requiredPermissions: Array<String>
        get() = buildList {
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<Button>(R.id.btnStart).setOnClickListener {
            if (hasPhonePermission()) startUpdates() else requestPermissions(requiredPermissions, 1)
        }
        findViewById<Button>(R.id.btnStop).setOnClickListener {
            Prefs.setEnabled(this, false)
            SignalService.stop(this)
            refreshInfo()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshInfo()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (hasPhonePermission()) startUpdates() else refreshInfo()
    }

    private fun hasPhonePermission() =
        checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    private fun startUpdates() {
        Prefs.setEnabled(this, true)
        SignalService.start(this)
        refreshInfo()
    }

    private fun refreshInfo() {
        val state = when {
            !hasPhonePermission() -> "⚠ 「電話」の権限が必要です（SIM情報の読み取りのみ）"
            Prefs.isEnabled(this) -> "✅ 更新中（5秒ごと・画面オフ中は自動停止）"
            else -> "⏸ 停止中"
        }
        findViewById<TextView>(R.id.info).text = """
            |$state
            |
            |使い方:
            |1. 「更新を開始」を押して権限を許可
            |2. ホーム画面を長押し →「ウィジェット」→ このアプリを追加
            |
            |・速度はデータ通信中の SIM の実測値です（もう一方は「待機中」）
            |・このアプリはインターネット権限を持たず、情報を外部へ送信しません
        """.trimMargin()
    }
}
