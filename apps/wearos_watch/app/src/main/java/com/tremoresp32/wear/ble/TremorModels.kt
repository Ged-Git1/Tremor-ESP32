package com.tremoresp32.wear.ble

import org.json.JSONObject

data class TelemetrySample(
    val tremorAcc: Float = 0f,
    val trackedHz: Float = 0f,
    val locked: Boolean = false,
    val emdMs: Int = 45,
    val intensityLimitUs: Int = 350,
    val triggering: Boolean = false,
    val activePulseWidthUs: Int = 0,
    val hvBusVolts: Float = 0f,
    val armed: Boolean = false,
    val fault: Boolean = false,
    val neuromodMode: Boolean = false,
    val standby: Boolean = true,
    val paused: Boolean = false,
    val suspended: Boolean = false,
    val battMv: Int = -1,       // -1 when MAX17048 fuel gauge is not attached
    val battPct: Int = -1,      // -1 when MAX17048 fuel gauge is not attached
    val chgState: Int = 0,      // 0 = On Battery, 1 = Charging (USB), 2 = Full (USB)
    val sessionRemSec: Int = 900, // Remaining seconds in 15-min auto-pause session timer
    val gyroMag: Float = 0f,
    val bandPwr: Float = 0f,
    val domAxis: Int = 2,
    val muxCh: Int = 0,
    val jitterOn: Boolean = false,
    val adaptOn: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
) {
    val hasBatteryGauge: Boolean get() = battPct >= 0 && battMv > 0
    val isCharging: Boolean get() = chgState == 1
    val isChargeFull: Boolean get() = chgState == 2
    val isUsbConnected: Boolean get() = chgState >= 1
    val muxChannelName: String
        get() = when (muxCh) {
            1 -> "MED"
            2 -> "RAD"
            3 -> "ULN"
            else -> "OFF"
        }
    val sessionRemainingFormatted: String
        get() {
            val clamped = sessionRemSec.coerceAtLeast(0)
            return "%02d:%02d".format(clamped / 60, clamped % 60)
        }
}

enum class ConnectionState {
    DISCONNECTED,
    SCANNING,
    CONNECTING,
    CONNECTED
}

enum class DeviceBannerState {
    OFFLINE,
    SCANNING,
    CONNECTING,
    CHARGING,
    FAULT,
    SUSPENDED,
    PAUSED,
    STANDBY,
    ACTIVE
}

data class TremorUiState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val deviceName: String = "",
    val deviceId: String = "",
    val firmwareVersion: String = "",
    val latest: TelemetrySample = TelemetrySample(),
    val history: List<TelemetrySample> = emptyList(),
    val lastMessage: String? = null,
    val serviceRunning: Boolean = false
) {
    val bannerState: DeviceBannerState
        get() = when {
            connectionState == ConnectionState.SCANNING -> DeviceBannerState.SCANNING
            connectionState == ConnectionState.CONNECTING -> DeviceBannerState.CONNECTING
            connectionState != ConnectionState.CONNECTED -> DeviceBannerState.OFFLINE
            latest.isUsbConnected -> DeviceBannerState.CHARGING
            latest.fault -> DeviceBannerState.FAULT
            latest.suspended -> DeviceBannerState.SUSPENDED
            latest.paused -> DeviceBannerState.PAUSED
            latest.standby -> DeviceBannerState.STANDBY
            else -> DeviceBannerState.ACTIVE
        }
}

object TremorTelemetryParser {
    fun parseCsv(line: String): TelemetrySample? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("{")) return null
        val parts = trimmed.split(',')
        if (parts.size < 10) return null
        return try {
            TelemetrySample(
                tremorAcc = parts[0].toFloat(),
                trackedHz = parts[1].toFloat(),
                locked = parts[2] == "1",
                emdMs = parts[3].toFloat().toInt(),
                intensityLimitUs = parts[4].toInt(),
                triggering = parts[5] == "1",
                activePulseWidthUs = parts[6].toInt(),
                hvBusVolts = parts[7].toFloat(),
                armed = parts[8] == "1",
                fault = parts[9] == "1",
                neuromodMode = parts.getOrNull(10) == "1",
                standby = parts.getOrNull(11)?.let { it == "1" } ?: false,
                paused = parts.getOrNull(12) == "1",
                suspended = parts.getOrNull(13) == "1",
                battMv = parts.getOrNull(14)?.toIntOrNull() ?: -1,
                battPct = parts.getOrNull(15)?.toIntOrNull() ?: -1,
                chgState = parts.getOrNull(16)?.toIntOrNull() ?: 0,
                sessionRemSec = parts.getOrNull(17)?.toIntOrNull() ?: 900,
                gyroMag = parts.getOrNull(18)?.toFloatOrNull() ?: 0f,
                bandPwr = parts.getOrNull(19)?.toFloatOrNull() ?: 0f,
                domAxis = parts.getOrNull(20)?.toIntOrNull() ?: 2,
                muxCh = parts.getOrNull(21)?.toIntOrNull() ?: 0,
                jitterOn = parts.getOrNull(22) == "1",
                adaptOn = parts.getOrNull(23) == "1",
                timestampMs = System.currentTimeMillis()
            )
        } catch (_: Exception) {
            null
        }
    }

    fun parseJsonReply(raw: String): JsonReply? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{")) return null
        return try {
            val obj = JSONObject(trimmed)
            JsonReply(
                fw = obj.optString("fw", "").ifEmpty { null },
                deviceId = obj.optString("deviceId", "").ifEmpty { null },
                state = obj.optString("state", "").ifEmpty { null },
                mode = obj.optString("mode", "").ifEmpty { null },
                error = obj.optString("err", "").ifEmpty { null },
                ok = if (obj.has("ok")) obj.optInt("ok") == 1 else null
            )
        } catch (_: Exception) {
            null
        }
    }
}

data class JsonReply(
    val fw: String? = null,
    val deviceId: String? = null,
    val state: String? = null,
    val mode: String? = null,
    val error: String? = null,
    val ok: Boolean? = null
)
