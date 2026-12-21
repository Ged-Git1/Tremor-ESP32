package com.tremoresp32.phone.ble

import org.json.JSONObject
import java.util.Locale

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
    val battMv: Int = -1,
    val battPct: Int = -1,
    val chgState: Int = 0,
    val sessionRemSec: Int = 900,
    val timestampMs: Long = System.currentTimeMillis()
) {
    val hasBatteryGauge: Boolean get() = battPct >= 0 && battMv > 0
    val isCharging: Boolean get() = chgState == 1
    val isChargeFull: Boolean get() = chgState == 2
    val isUsbConnected: Boolean get() = chgState >= 1
    val sessionRemainingFormatted: String
        get() {
            val clamped = sessionRemSec.coerceAtLeast(0)
            return String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
        }

    fun toCsvRow(): String = String.format(
        Locale.US,
        "%d,%.3f,%.2f,%d,%d,%d,%d,%d,%.1f,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d",
        timestampMs,
        tremorAcc,
        trackedHz,
        if (locked) 1 else 0,
        emdMs,
        intensityLimitUs,
        if (triggering) 1 else 0,
        activePulseWidthUs,
        hvBusVolts,
        if (armed) 1 else 0,
        if (fault) 1 else 0,
        if (neuromodMode) 1 else 0,
        if (standby) 1 else 0,
        if (paused) 1 else 0,
        if (suspended) 1 else 0,
        battMv,
        battPct,
        chgState,
        sessionRemSec
    )

    companion object {
        const val CSV_HEADER =
            "timestampMs,tremorAcc,trackedHz,locked,emdMs,intensityLimitUs,triggering,activePulseWidthUs,hvBusVolts,armed,fault,neuromodMode,standby,paused,suspended,battMv,battPct,chgState,sessionRemSec"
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

data class SavedRecording(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

data class TremorUiState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val deviceName: String = "",
    val firmwareVersion: String = "",
    val latest: TelemetrySample = TelemetrySample(),
    val history: List<TelemetrySample> = emptyList(),
    val lastMessage: String? = null,
    val serviceRunning: Boolean = false,
    val isRecording: Boolean = false,
    val recordedSamples: Int = 0,
    val recordingStartedAtMs: Long = 0L,
    val activeRecordingName: String? = null,
    val savedRecordings: List<SavedRecording> = emptyList()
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

data class JsonReply(
    val fw: String? = null,
    val state: String? = null,
    val mode: String? = null,
    val error: String? = null,
    val ok: Boolean? = null
)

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
