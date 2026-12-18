package com.example.simsignalwidget

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build

/** Wi-Fi 1件分の表示用情報 */
data class WifiStatus(
    val label: String,          // 表示名（SSID、または設定した頭文字）
    val connected: Boolean,
    val found: Boolean,         // 接続中またはスキャンで見えている
    val rssi: Int?,
    val level: Int,             // 0..4
    val band: String?,          // 2.4GHz / 5GHz / 6GHz
    val standard: String?,      // Wi-Fi 4/5/6/7
    val linkMbps: Int?,         // リンク速度（理論値）
)

/**
 * Wi-Fi の電波情報を読み取る（読み取りのみ・外部通信なし）。
 * SSID を読むには Android の仕様で「位置情報」権限が必要。
 */
object WifiReader {

    fun hasLocation(c: Context) =
        c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** 設定した頭文字ごとの状態。頭文字が未設定なら接続中の Wi-Fi 1件だけ返す */
    @Suppress("DEPRECATION")
    fun read(context: Context, prefixes: List<String>): List<WifiStatus> {
        val wm = context.applicationContext.getSystemService(WifiManager::class.java) ?: return emptyList()
        if (!wm.isWifiEnabled) {
            return prefixes.ifEmpty { listOf("Wi-Fi") }.map { offline(it, "Wi-Fiオフ") }
        }

        val info: WifiInfo? = wm.connectionInfo
        val connSsid = info?.ssid?.removeSurrounding("\"")
            ?.takeIf { it.isNotEmpty() && it != WifiManager.UNKNOWN_SSID.removeSurrounding("\"") && it != "<unknown ssid>" }
        val isConnected = info != null && info.frequency > 0 && info.rssi > -127

        val scans: List<ScanResult> = if (hasLocation(context)) {
            try { wm.scanResults.orEmpty() } catch (_: SecurityException) { emptyList() }
        } else emptyList()

        if (prefixes.isEmpty()) {
            if (info == null || !isConnected) return listOf(offline("Wi-Fi", "未接続"))
            return listOf(fromInfo(connSsid ?: "接続中（名前は位置情報の許可が必要）", info))
        }

        return prefixes.map { prefix ->
            if (connSsid != null && connSsid.startsWith(prefix, ignoreCase = true) && info != null) {
                fromInfo(connSsid, info)
            } else {
                val best = scans.filter { it.SSID.orEmpty().startsWith(prefix, ignoreCase = true) }
                    .maxByOrNull { it.level }
                if (best == null) {
                    offline("$prefix…", if (hasLocation(context)) "見つかりません" else "位置情報の許可が必要")
                } else {
                    WifiStatus(
                        label = best.SSID,
                        connected = false,
                        found = true,
                        rssi = best.level,
                        level = levelOf(best.level),
                        band = bandOf(best.frequency),
                        standard = if (Build.VERSION.SDK_INT >= 30) standardOf(best.wifiStandard) else null,
                        linkMbps = null,
                    )
                }
            }
        }
    }

    private fun fromInfo(ssid: String, info: WifiInfo) = WifiStatus(
        label = ssid,
        connected = true,
        found = true,
        rssi = info.rssi,
        level = levelOf(info.rssi),
        band = bandOf(info.frequency),
        standard = if (Build.VERSION.SDK_INT >= 30) standardOf(info.wifiStandard) else null,
        linkMbps = info.linkSpeed.takeIf { it > 0 },
    )

    private fun offline(label: String, why: String) =
        WifiStatus("$label  $why", false, false, null, 0, null, null, null)

    private fun levelOf(rssi: Int) = when {
        rssi >= -55 -> 4
        rssi >= -66 -> 3
        rssi >= -77 -> 2
        rssi >= -88 -> 1
        else -> 0
    }

    private fun bandOf(freq: Int) = when (freq) {
        in 2400..2500 -> "2.4GHz"
        in 4900..5900 -> "5GHz"
        in 5925..7125 -> "6GHz"
        else -> null
    }

    private fun standardOf(std: Int) = when (std) {
        ScanResult.WIFI_STANDARD_11N -> "Wi-Fi4"
        ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi5"
        ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi6"
        8 /* WIFI_STANDARD_11BE */ -> "Wi-Fi7"
        ScanResult.WIFI_STANDARD_LEGACY -> "旧規格"
        else -> null
    }
}
