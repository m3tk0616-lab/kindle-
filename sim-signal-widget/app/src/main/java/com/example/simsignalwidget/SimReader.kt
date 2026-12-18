package com.example.simsignalwidget

import android.content.Context
import android.telephony.CellInfo
import android.telephony.CellSignalStrength
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.SubscriptionManager
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager

/** 1枚の SIM の表示用情報 */
data class SimInfo(
    val slot: Int,              // 0 = SIM1, 1 = SIM2
    val subId: Int,
    val name: String,           // SIM の表示名（例: Rakuten / povo）
    val carrier: String,
    val type: String,
    val level: Int,             // 0..4
    val dbm: Int?,              // 取得できない場合は null
    val isDataSim: Boolean,
)

/** 端末内の SIM 情報を読み取るだけのクラス（外部通信は一切しない） */
object SimReader {

    /** subId -> TelephonyDisplayInfo の overrideNetworkType（5G NSA 判定用） */
    val overrideTypes = mutableMapOf<Int, Int>()

    fun activeSubIds(context: Context): List<Pair<Int, Int>> {
        val sm = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        return try {
            sm.activeSubscriptionInfoList.orEmpty().map { it.simSlotIndex to it.subscriptionId }
        } catch (e: SecurityException) {
            emptyList()
        }
    }

    fun read(context: Context): List<SimInfo> {
        val sm = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        val baseTm = context.getSystemService(TelephonyManager::class.java) ?: return emptyList()
        val subs = try {
            sm.activeSubscriptionInfoList.orEmpty()
        } catch (e: SecurityException) {
            return emptyList()
        }
        val dataSubId = SubscriptionManager.getDefaultDataSubscriptionId()

        return subs.sortedBy { it.simSlotIndex }.map { sub ->
            val tm = baseTm.createForSubscriptionId(sub.subscriptionId)

            val operator = tm.networkOperatorName.orEmpty().trim()
            val simName = sub.displayName?.toString().orEmpty().trim()
                .ifEmpty { sub.carrierName?.toString().orEmpty().trim() }
            val carrier = operator.ifEmpty { simName }.ifEmpty { "不明" }

            val rawType = try {
                tm.dataNetworkType.takeIf { it != TelephonyManager.NETWORK_TYPE_UNKNOWN }
                    ?: tm.voiceNetworkType
            } catch (e: SecurityException) {
                TelephonyManager.NETWORK_TYPE_UNKNOWN
            }
            val type = typeLabel(rawType, overrideTypes[sub.subscriptionId])

            val ss = tm.signalStrength
            val level = ss?.level ?: 0
            val dbm = ss?.cellSignalStrengths?.let { pickDbm(it) }

            SimInfo(
                slot = sub.simSlotIndex,
                subId = sub.subscriptionId,
                name = simName.ifEmpty { carrier },
                carrier = if (type == "圏外") "圏外" else carrier,
                type = type,
                level = if (type == "圏外") 0 else level,
                dbm = dbm,
                isDataSim = sub.subscriptionId == dataSubId,
            )
        }
    }

    /** 楽天 / povo / その他 の判定（表示色の切り替え用） */
    enum class Brand { RAKUTEN, POVO, OTHER }

    fun brandOf(sim: SimInfo): Brand {
        val t = (sim.name + " " + sim.carrier).lowercase()
        return when {
            "rakuten" in t || "楽天" in t -> Brand.RAKUTEN
            "povo" in t || "kddi" in t || Regex("\\bau\\b").containsMatchIn(t) -> Brand.POVO
            else -> Brand.OTHER
        }
    }

    /** 5G があれば優先し、LTE は RSRP を使う */
    private fun pickDbm(list: List<CellSignalStrength>): Int? {
        val chosen = list.firstOrNull { it is CellSignalStrengthNr } ?: list.firstOrNull() ?: return null
        val v = when (chosen) {
            is CellSignalStrengthNr -> chosen.ssRsrp.takeIf { it != CellInfo.UNAVAILABLE } ?: chosen.dbm
            is CellSignalStrengthLte -> chosen.rsrp.takeIf { it != CellInfo.UNAVAILABLE } ?: chosen.dbm
            else -> chosen.dbm
        }
        return v.takeIf { it != CellInfo.UNAVAILABLE && it < 0 }
    }

    private fun typeLabel(type: Int, override: Int?): String {
        if (override != null) {
            when (override) {
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> return "5G"
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> return "5G+"
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO,
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA -> return "4G+"
            }
        }
        return when (type) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G SA"
            TelephonyManager.NETWORK_TYPE_LTE -> "4G"
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA,
            TelephonyManager.NETWORK_TYPE_UMTS,
            TelephonyManager.NETWORK_TYPE_TD_SCDMA,
            TelephonyManager.NETWORK_TYPE_EVDO_0,
            TelephonyManager.NETWORK_TYPE_EVDO_A,
            TelephonyManager.NETWORK_TYPE_EVDO_B,
            TelephonyManager.NETWORK_TYPE_EHRPD -> "3G"
            TelephonyManager.NETWORK_TYPE_GSM,
            TelephonyManager.NETWORK_TYPE_GPRS,
            TelephonyManager.NETWORK_TYPE_EDGE,
            TelephonyManager.NETWORK_TYPE_CDMA,
            TelephonyManager.NETWORK_TYPE_1xRTT,
            TelephonyManager.NETWORK_TYPE_IDEN -> "2G"
            TelephonyManager.NETWORK_TYPE_IWLAN -> "WiFi通話"
            else -> "圏外"
        }
    }
}
