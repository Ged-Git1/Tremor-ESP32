package com.tremoresp32.phone.ble

import com.tremoresp32.phone.data.PresetStore
import com.tremoresp32.phone.data.SessionSummaryEntry
import com.tremoresp32.phone.data.TremorPreset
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
    val gyroMag: Float = 0f,
    val bandPwr: Float = 0f,
    val domAxis: Int = 2,
    val muxCh: Int = 0,
    val jitterOn: Boolean = false,
    val adaptOn: Boolean = false,
    val dacPresent: Boolean = false,
    val adcPresent: Boolean = false,
    val senseTapMv: Int = 0,
    val contactOk: Boolean = true,
    val adaptPct: Int = 100,
    val adaptSt: Int = 0,
    val hasAdaptLive: Boolean = false,
    val deviceId: String = "",
    val timestampMs: Long = System.currentTimeMillis()
) {
    val hasBatteryGauge: Boolean get() = battPct >= 0 && battMv > 0
    val isCharging: Boolean get() = chgState == 1
    val isChargeFull: Boolean get() = chgState == 2
    val isUsbConnected: Boolean get() = chgState >= 1
    val adaptStateName: String get() = adaptStateLabel(adaptSt)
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
            return String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
        }

    fun toCsvRow(): String = String.format(
        Locale.US,
        "%d,%.3f,%.2f,%d,%d,%d,%d,%d,%.1f,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%.1f,%.2f,%d,%d,%d,%d,%d,%d,%d,%d,%s,%d,%d",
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
        sessionRemSec,
        gyroMag,
        bandPwr,
        domAxis,
        muxCh,
        if (jitterOn) 1 else 0,
        if (adaptOn) 1 else 0,
        if (dacPresent) 1 else 0,
        if (adcPresent) 1 else 0,
        senseTapMv,
        if (contactOk) 1 else 0,
        deviceId,
        adaptPct.coerceIn(20, 100),
        adaptSt.coerceIn(0, 5)
    )

    companion object {
        const val CSV_HEADER =
            "timestampMs,tremorAcc,trackedHz,locked,emdMs,intensityLimitUs,triggering,activePulseWidthUs,hvBusVolts,armed,fault,neuromodMode,standby,paused,suspended,battMv,battPct,chgState,sessionRemSec,gyroMag,bandPwr,domAxis,muxCh,jitterOn,adaptOn,dacPresent,adcPresent,senseTapMv,contactOk,deviceId,adaptPct,adaptSt"

        fun adaptStateLabel(code: Int): String = when (code) {
            1 -> "ATTACK"
            2 -> "DECAY"
            3 -> "HOLD"
            4 -> "BACKOFF"
            5 -> "STEADY"
            else -> "INIT"
        }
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
    val deviceId: String = "",
    val firmwareVersion: String = "",
    val fesPhaseDeg: Int = 270,
    val tpnsPattern: Int = 0,
    val lastTpnsPattern: Int = 2,
    val neuroFreqHz: Int = 10,
    val rampOn: Boolean = false,
    val trackerMode: String = "SPLL",
    val prcActive: Boolean = false,
    val medMaxUs: Int = 100,
    val radMaxUs: Int = 100,
    val ulnMaxUs: Int = 100,
    val targetCurrentMa: Float = 8.0f,
    val targetHvVolts: Float = 80.0f,
    val openLeadGuard: Boolean = true,
    val adaptPct: Int = 100,
    val adaptSt: Int = 0,
    val adaptRef: Float = 0.8f,
    val adaptIntervalSec: Int = 60,
    val adaptMultiKnob: Boolean = false,
    val adaptOffSec: Int = 2,
    val adaptNerveWeight: Boolean = false,
    val nerveWeights: List<Int> = listOf(100, 100, 100),
    val adaptHwMode: Boolean = false,
    val activeCurrentMa: Float = 8.0f,
    val activeHvVolts: Float = 80.0f,
    val presets: List<TremorPreset?> = List(PresetStore.SLOT_COUNT) { null },
    val sessionHistory: List<SessionSummaryEntry> = emptyList(),
    val showComfortPrompt: Boolean = false,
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
    val isTpnsCapable: Boolean
        get() = firmwareVersion.contains("TPNS", ignoreCase = true) ||
            firmwareVersion.startsWith("V8.4", ignoreCase = true) ||
            firmwareVersion.startsWith("V8.5", ignoreCase = true) ||
            firmwareVersion.startsWith("V8.6", ignoreCase = true) ||
            latest.muxCh > 0 || latest.jitterOn || latest.adaptOn

    val isTpnsMode: Boolean
        get() = latest.neuromodMode && tpnsPattern in 2..7

    val isNeuroMode: Boolean
        get() = latest.neuromodMode && !isTpnsMode

    val isPhaseMode: Boolean
        get() = !latest.neuromodMode || tpnsPattern == 4

    val isJitterRelevant: Boolean
        get() = latest.neuromodMode && tpnsPattern !in listOf(4, 6, 7)

    val isRampRelevant: Boolean
        get() = latest.neuromodMode && tpnsPattern in listOf(0, 2, 3, 5)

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
    val deviceId: String? = null,
    val state: String? = null,
    val mode: String? = null,
    val phaseDeg: Int? = null,
    val tpnsPat: Int? = null,
    val neuroHz: Int? = null,
    val intensityUs: Int? = null,
    val emdMs: Int? = null,
    val jitter: Boolean? = null,
    val ramp: Boolean? = null,
    val track: String? = null,
    val prc: String? = null,
    val adapt: Boolean? = null,
    val adaptPct: Int? = null,
    val adaptSt: Int? = null,
    val adaptRef: Float? = null,
    val adaptSec: Int? = null,
    val adaptMk: Boolean? = null,
    val adaptOff: Int? = null,
    val adaptNw: Boolean? = null,
    val nw: List<Int>? = null,
    val adaptHw: Boolean? = null,
    val actMa: Float? = null,
    val actHv: Float? = null,
    val dac: Boolean? = null,
    val adc: Boolean? = null,
    val ch: Int? = null,
    val us: Int? = null,
    val medUs: Int? = null,
    val radUs: Int? = null,
    val ulnUs: Int? = null,
    val currMa: Float? = null,
    val targetHv: Float? = null,
    val openLeadGuard: Boolean? = null,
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
                gyroMag = parts.getOrNull(18)?.toFloatOrNull() ?: 0f,
                bandPwr = parts.getOrNull(19)?.toFloatOrNull() ?: 0f,
                domAxis = parts.getOrNull(20)?.toIntOrNull() ?: 2,
                muxCh = parts.getOrNull(21)?.toIntOrNull() ?: 0,
                jitterOn = parts.getOrNull(22) == "1",
                adaptOn = parts.getOrNull(23) == "1",
                dacPresent = parts.getOrNull(24) == "1",
                adcPresent = parts.getOrNull(25) == "1",
                senseTapMv = parts.getOrNull(26)?.toIntOrNull() ?: 0,
                contactOk = parts.getOrNull(27)?.let { it == "1" } ?: true,
                adaptPct = (parts.getOrNull(28)?.toIntOrNull() ?: 100).coerceIn(20, 100),
                adaptSt = (parts.getOrNull(29)?.toIntOrNull() ?: 0).coerceIn(0, 5),
                hasAdaptLive = parts.size >= 30,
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
                phaseDeg = if (obj.has("phaseDeg")) obj.optInt("phaseDeg") else null,
                tpnsPat = if (obj.has("tpnsPat")) obj.optInt("tpnsPat") else null,
                neuroHz = if (obj.has("neuroHz")) obj.optInt("neuroHz") else null,
                intensityUs = if (obj.has("intensityUs") && obj.opt("intensityUs") is Number) obj.optInt("intensityUs") else null,
                emdMs = if (obj.has("emdMs") && obj.opt("emdMs") is Number) obj.optDouble("emdMs").toInt() else null,
                jitter = if (obj.has("jitter")) obj.optInt("jitter") == 1 else null,
                ramp = if (obj.has("ramp")) obj.optInt("ramp") == 1 else null,
                track = obj.optString("track", "").ifEmpty { null },
                prc = if (obj.has("prc")) {
                    val rawPrc = obj.opt("prc")
                    when (rawPrc) {
                        is Number -> if (rawPrc.toInt() == 1) "STARTED" else "ABORTED"
                        else -> rawPrc?.toString()
                    }
                } else null,
                adapt = if (obj.has("adapt")) obj.optInt("adapt") == 1 else null,
                adaptPct = if (obj.has("adaptPct")) obj.optInt("adaptPct").coerceIn(20, 100) else null,
                adaptSt = if (obj.has("adaptSt")) obj.optInt("adaptSt").coerceIn(0, 5) else null,
                adaptRef = if (obj.has("adaptRef")) obj.optDouble("adaptRef").toFloat() else null,
                adaptSec = if (obj.has("adaptSec")) obj.optInt("adaptSec").coerceIn(15, 600) else null,
                adaptMk = if (obj.has("adaptMk")) obj.optInt("adaptMk") == 1 else null,
                adaptOff = if (obj.has("adaptOff")) obj.optInt("adaptOff").coerceIn(2, 6) else null,
                adaptNw = if (obj.has("adaptNw")) obj.optInt("adaptNw") == 1 else null,
                nw = obj.optJSONArray("nw")?.let { arr ->
                    if (arr.length() >= 3) listOf(
                        arr.optInt(0, 100).coerceIn(70, 115),
                        arr.optInt(1, 100).coerceIn(70, 115),
                        arr.optInt(2, 100).coerceIn(70, 115)
                    ) else null
                },
                adaptHw = if (obj.has("adaptHw")) obj.optInt("adaptHw") == 1 else null,
                actMa = if (obj.has("actMa")) obj.optDouble("actMa").toFloat() else null,
                actHv = if (obj.has("actHv")) obj.optDouble("actHv").toFloat() else null,
                dac = if (obj.has("dac")) obj.optInt("dac") == 1 else null,
                adc = if (obj.has("adc")) obj.optInt("adc") == 1 else null,
                ch = if (obj.has("ch")) obj.optInt("ch") else null,
                us = if (obj.has("us")) obj.optInt("us") else null,
                medUs = if (obj.has("medUs")) obj.optInt("medUs") else null,
                radUs = if (obj.has("radUs")) obj.optInt("radUs") else null,
                ulnUs = if (obj.has("ulnUs")) obj.optInt("ulnUs") else null,
                currMa = if (obj.has("currMa")) obj.optDouble("currMa").toFloat() else null,
                targetHv = if (obj.has("targetHv")) obj.optDouble("targetHv").toFloat() else null,
                openLeadGuard = if (obj.has("openLeadGuard")) obj.optInt("openLeadGuard") == 1 else null,
                error = obj.optString("err", "").ifEmpty { null },
                ok = if (obj.has("ok")) obj.optInt("ok") == 1 else null
            )
        } catch (_: Exception) {
            null
        }
    }
}
