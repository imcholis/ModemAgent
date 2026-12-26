package com.modemagent.core

import org.json.JSONObject

/**
 * Mutable, thread-safe-enough snapshot of everything the agent knows right now.
 * Written by the agent loop (single thread) and read by the UI, HTTP API and
 * `am broadcast ... STATUS` (other threads).
 */
object AgentState {
    @Volatile var serviceRunning: Boolean = false
    @Volatile var rootAvailable: Boolean? = null
    @Volatile var phase: String = "IDLE"
    @Volatile var internetOk: Boolean? = null
    @Volatile var consecutiveFailures: Int = 0
    @Volatile var lastProbeAt: Long = 0L
    @Volatile var lastProbeLatencyMs: Long = -1L
    @Volatile var lastProbeHost: String = ""
    @Volatile var lastProbeDetail: String = ""
    @Volatile var lastRefreshAt: Long = 0L
    @Volatile var lastRefreshOk: Boolean? = null
    @Volatile var lastRefreshTrigger: String = ""
    @Volatile var refreshCount: Int = 0
    @Volatile var rebootCount: Int = 0
    @Volatile var tetheringOn: Boolean? = null
    @Volatile var stbRouteActive: Boolean? = null
    @Volatile var stbRoutePeerIp: String = ""
    @Volatile var stbRouteInterface: String = ""
    @Volatile var stbRouteError: String = ""
    @Volatile var airplaneOn: Boolean? = null
    @Volatile var adbEnabled: Boolean? = null
    @Volatile var adbdRunning: Boolean? = null
    @Volatile var usbFunctions: String = ""
    @Volatile var adbTcpPort: Int = 0
    @Volatile var adbTcpListening: Boolean? = null
    @Volatile var batteryPct: Int = -1
    @Volatile var chargingPaused: Boolean? = null
    @Volatile var batteryTempTenthsC: Int = -1
    @Volatile var batteryPlugged: Boolean? = null
    @Volatile var cpuTempC: Double? = null
    @Volatile var thermalHot: Boolean = false
    @Volatile var operatorName: String = ""
    @Volatile var networkType: String = ""
    @Volatile var signalLevel: Int = -1
    @Volatile var signalDbm: Int = Int.MIN_VALUE
    @Volatile var signalRsrp: Int = Int.MIN_VALUE
    @Volatile var signalRsrq: Int = Int.MIN_VALUE
    @Volatile var lteBand: String = ""
    @Volatile var lteEarfcn: Int = Int.MIN_VALUE
    @Volatile var bandLockState: String = "off"
    @Volatile var bandLockBackend: String = ""
    @Volatile var bandLockBands: String = ""
    @Volatile var bandLockError: String = ""
    @Volatile var bandLockAppliedAt: Long = 0L
    @Volatile var mobileIp: String = ""
    @Volatile var ipChangedAt: Long = 0L
    @Volatile var tetherRxBytes: Long = -1L
    @Volatile var tetherTxBytes: Long = -1L
    @Volatile var dataUsageBytes: Long = -1L
    @Volatile var dataQuotaMb: Int = 0
    @Volatile var apnNumeric: String = ""
    @Volatile var apnOperator: String = ""
    @Volatile var apnPreferredId: Long = -1L
    @Volatile var apnPreferredName: String = ""
    @Volatile var apnPreferredApn: String = ""
    @Volatile var apnCount: Int = -1
    @Volatile var apnGuardState: String = "off"
    @Volatile var apnError: String = ""
    @Volatile var apnSource: String = ""
    @Volatile var lastError: String = ""
    @Volatile var heartbeatAt: Long = 0L
    @Volatile var lastRebootAtEpochMs: Long = 0L
    @Volatile var startedAtEpochMs: Long = 0L
    @Volatile var policy: RefreshPolicy = RefreshPolicy(2, 2, true, 30 * 60_000L)

    fun snapshot(): JSONObject {
        val o = JSONObject()
        o.put("serviceRunning", serviceRunning)
        o.put("rootAvailable", rootAvailable ?: JSONObject.NULL)
        o.put("phase", phase)
        o.put("internetOk", internetOk ?: JSONObject.NULL)
        o.put("consecutiveFailures", consecutiveFailures)
        o.put("lastProbeAt", lastProbeAt)
        o.put("lastProbeLatencyMs", lastProbeLatencyMs)
        o.put("lastProbeHost", lastProbeHost)
        o.put("lastProbeDetail", lastProbeDetail)
        o.put("lastRefreshAt", lastRefreshAt)
        o.put("lastRefreshOk", lastRefreshOk ?: JSONObject.NULL)
        o.put("lastRefreshTrigger", lastRefreshTrigger)
        o.put("refreshCount", refreshCount)
        o.put("rebootCount", rebootCount)
        o.put("tetheringOn", tetheringOn ?: JSONObject.NULL)
        o.put("stbRouteActive", stbRouteActive ?: JSONObject.NULL)
        o.put("stbRoutePeerIp", stbRoutePeerIp)
        o.put("stbRouteInterface", stbRouteInterface)
        o.put("stbRouteError", stbRouteError)
        o.put("airplaneOn", airplaneOn ?: JSONObject.NULL)
        o.put("adbEnabled", adbEnabled ?: JSONObject.NULL)
        o.put("adbdRunning", adbdRunning ?: JSONObject.NULL)
        o.put("usbFunctions", usbFunctions)
        o.put("adbTcpPort", adbTcpPort)
        o.put("adbTcpListening", adbTcpListening ?: JSONObject.NULL)
        o.put("batteryPct", batteryPct)
        o.put("chargingPaused", chargingPaused ?: JSONObject.NULL)
        o.put("batteryTempC", if (batteryTempTenthsC >= 0) batteryTempTenthsC / 10.0 else JSONObject.NULL)
        o.put("batteryPlugged", batteryPlugged ?: JSONObject.NULL)
        o.put("cpuTempC", cpuTempC ?: JSONObject.NULL)
        o.put("thermalHot", thermalHot)
        o.put("operator", operatorName)
        o.put("networkType", networkType)
        o.put("signalLevel", signalLevel)
        o.put("signalDbm", if (signalDbm != Int.MIN_VALUE) signalDbm else JSONObject.NULL)
        o.put("signalRsrp", if (signalRsrp != Int.MIN_VALUE) signalRsrp else JSONObject.NULL)
        o.put("signalRsrq", if (signalRsrq != Int.MIN_VALUE) signalRsrq else JSONObject.NULL)
        o.put("lteBand", lteBand)
        o.put("lteEarfcn", if (lteEarfcn != Int.MIN_VALUE) lteEarfcn else JSONObject.NULL)
        o.put("bandLockState", bandLockState)
        o.put("bandLockBackend", bandLockBackend)
        o.put("bandLockBands", bandLockBands)
        o.put("bandLockError", bandLockError)
        o.put("bandLockAppliedAt", bandLockAppliedAt)
        o.put("mobileIp", mobileIp)
        o.put("ipChangedAt", ipChangedAt)
        o.put("tetherRxBytes", tetherRxBytes)
        o.put("tetherTxBytes", tetherTxBytes)
        o.put("dataUsageBytes", dataUsageBytes)
        o.put("dataQuotaMb", dataQuotaMb)
        o.put("apnNumeric", apnNumeric)
        o.put("apnOperator", apnOperator)
        o.put("apnPreferredId", apnPreferredId)
        o.put("apnPreferredName", apnPreferredName)
        o.put("apnPreferredApn", apnPreferredApn)
        o.put("apnCount", apnCount)
        o.put("apnGuardState", apnGuardState)
        o.put("apnError", apnError)
        o.put("apnSource", apnSource)
        o.put("lastError", lastError)
        o.put("heartbeatAt", heartbeatAt)
        o.put("lastRebootAt", lastRebootAtEpochMs)
        o.put("startedAt", startedAtEpochMs)
        o.put("ts", System.currentTimeMillis())
        return o
    }

    /** Plain-text block used by `adb shell cat /sdcard/ModemAgent/status.txt`. */
    fun text(): String {
        val sb = StringBuilder()
        sb.appendLine("Modem Agent status")
        sb.appendLine("ts=${System.currentTimeMillis()}")
        sb.appendLine("serviceRunning=$serviceRunning rootAvailable=${rootAvailable?.toString() ?: "unknown"} phase=$phase")
        sb.appendLine("internetOk=${internetOk?.toString() ?: "unknown"} failures=$consecutiveFailures lastProbeLatencyMs=$lastProbeLatencyMs lastProbeHost=$lastProbeHost")
        sb.appendLine("lastProbeDetail=$lastProbeDetail")
        sb.appendLine("tetheringOn=${tetheringOn?.toString() ?: "unknown"} airplaneOn=${airplaneOn?.toString() ?: "unknown"}")
        sb.appendLine("stbRouteActive=${stbRouteActive?.toString() ?: "unknown"} stbRoutePeerIp=$stbRoutePeerIp stbRouteInterface=$stbRouteInterface stbRouteError=$stbRouteError")
        sb.appendLine("adbEnabled=${adbEnabled?.toString() ?: "unknown"} adbdRunning=${adbdRunning?.toString() ?: "unknown"} usbFunctions=$usbFunctions")
        sb.appendLine("adbTcpPort=$adbTcpPort adbTcpListening=${adbTcpListening?.toString() ?: "unknown"}")
        sb.appendLine("batteryPct=$batteryPct chargingPaused=${chargingPaused?.toString() ?: "unknown"} batteryTempTenthsC=$batteryTempTenthsC batteryPlugged=${batteryPlugged?.toString() ?: "unknown"}")
        sb.appendLine("cpuTempC=${cpuTempC?.toString() ?: "unknown"} thermalHot=$thermalHot")
        sb.appendLine("refreshCount=$refreshCount lastRefreshAt=$lastRefreshAt lastRefreshOk=${lastRefreshOk?.toString() ?: "unknown"} trigger=$lastRefreshTrigger")
        sb.appendLine("rebootCount=$rebootCount lastRebootAt=$lastRebootAtEpochMs")
        sb.appendLine("operator=$operatorName networkType=$networkType signalLevel=$signalLevel signalDbm=$signalDbm signalRsrp=$signalRsrp signalRsrq=$signalRsrq lteBand=$lteBand mobileIp=$mobileIp ipChangedAt=$ipChangedAt tetherRx=$tetherRxBytes tetherTx=$tetherTxBytes")
        sb.appendLine("lteEarfcn=$lteEarfcn bandLockState=$bandLockState bandLockBackend=$bandLockBackend bandLockBands=$bandLockBands bandLockError=$bandLockError bandLockAppliedAt=$bandLockAppliedAt")
        sb.appendLine("dataUsageBytes=$dataUsageBytes dataQuotaMb=$dataQuotaMb")
        sb.appendLine("apnNumeric=$apnNumeric apnOperator=$apnOperator apnPreferredId=$apnPreferredId apnPreferredName=$apnPreferredName apnPreferredApn=$apnPreferredApn apnCount=$apnCount apnGuardState=$apnGuardState apnSource=$apnSource apnError=$apnError")
        sb.appendLine("lastError=$lastError")
        sb.appendLine("heartbeatAt=$heartbeatAt startedAt=$startedAtEpochMs")
        return sb.toString()
    }
}
