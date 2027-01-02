package com.tremoresp32.phone.ble

import android.content.Context
import android.content.Intent
import com.tremoresp32.phone.data.PresetStore
import com.tremoresp32.phone.data.SessionHistoryStore
import com.tremoresp32.phone.data.SessionRecorder
import com.tremoresp32.phone.data.SessionSummaryEntry
import com.tremoresp32.phone.data.TremorPreset
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Shared repository bridging [TremorBleService], [SessionRecorder], and the Compose UI.
 */
object TremorRepository {
    private const val MAX_HISTORY_SAMPLES = 240 // ~12 seconds at 20 Hz

    private val _uiState = MutableStateFlow(TremorUiState())
    val uiState: StateFlow<TremorUiState> = _uiState.asStateFlow()

    @Volatile
    private var commandSender: ((String) -> Boolean)? = null

    @Volatile
    private var otaChunkSender: ((ByteArray) -> Boolean)? = null

    @Volatile
    private var otaBytes: ByteArray? = null

    @Volatile
    private var otaOffset: Int = 0

    @Volatile
    private var otaActive: Boolean = false

    private const val OTA_CHUNK_SIZE = 240

    private val _otaSupported = MutableStateFlow(false)
    val otaSupported: StateFlow<Boolean> = _otaSupported.asStateFlow()

    private val _otaProgress = MutableStateFlow<Int?>(null)
    val otaProgress: StateFlow<Int?> = _otaProgress.asStateFlow()

    fun registerOtaChunkSender(sender: ((ByteArray) -> Boolean)?) {
        otaChunkSender = sender
    }

    fun setOtaSupported(supported: Boolean) {
        _otaSupported.value = supported
    }

    fun startOtaUpdate(firmwareBytes: ByteArray): Boolean {
        if (firmwareBytes.isEmpty() || !_otaSupported.value) {
            setMessage("OTA not supported on current firmware")
            return false
        }
        val sha = MessageDigest.getInstance("SHA-256")
            .digest(firmwareBytes)
            .joinToString("") { "%02x".format(it) }
        otaBytes = firmwareBytes
        otaOffset = 0
        otaActive = true
        _otaProgress.value = 0
        setMessage("Starting OTA (${firmwareBytes.size / 1024} KB)...")
        return sendCommand("OTA_BEGIN,${firmwareBytes.size},$sha")
    }

    fun abortOtaUpdate() {
        if (otaActive) {
            otaActive = false
            otaBytes = null
            otaOffset = 0
            _otaProgress.value = null
            sendCommand("OTA_ABORT")
            setMessage("OTA aborted")
        }
    }

    fun onOtaEvent(status: String, rx: Int?, err: String?) {
        when (status) {
            "READY" -> sendNextOtaChunk()
            "ACK" -> {
                val total = otaBytes?.size ?: return
                val done = (rx ?: otaOffset).coerceAtMost(total)
                _otaProgress.value = (done * 100) / total
                if (done >= total) {
                    setMessage("Verifying SHA-256...")
                    sendCommand("OTA_END")
                } else {
                    sendNextOtaChunk()
                }
            }
            "OK" -> {
                otaActive = false
                otaBytes = null
                _otaProgress.value = 100
                setMessage("OTA verified — rebooting!")
            }
            "ABORTED" -> {
                otaActive = false
                otaBytes = null
                _otaProgress.value = null
            }
            "ERR" -> {
                if (otaActive) {
                    otaActive = false
                    otaBytes = null
                    _otaProgress.value = null
                    setMessage("OTA failed: ${err ?: "unknown"}")
                }
            }
        }
    }

    private fun sendNextOtaChunk() {
        if (!otaActive) return
        val buf = otaBytes ?: return
        if (otaOffset >= buf.size) return
        val end = (otaOffset + OTA_CHUNK_SIZE).coerceAtMost(buf.size)
        val chunk = buf.copyOfRange(otaOffset, end)
        otaOffset = end
        otaChunkSender?.invoke(chunk)
    }

    @Volatile
    private var recorder: SessionRecorder? = null

    @Volatile
    private var historyStore: SessionHistoryStore? = null

    @Volatile
    private var presetStore: PresetStore? = null

    private val recallExecutor = Executors.newSingleThreadScheduledExecutor()

    fun initStorage(context: Context) {
        if (recorder == null) {
            recorder = SessionRecorder(context.applicationContext)
        }
        if (historyStore == null) {
            historyStore = SessionHistoryStore(context.applicationContext)
        }
        if (presetStore == null) {
            presetStore = PresetStore(context.applicationContext)
        }
        refreshSavedRecordings()
        _uiState.update {
            it.copy(
                sessionHistory = historyStore?.loadAll().orEmpty(),
                presets = presetStore?.loadAll() ?: List(PresetStore.SLOT_COUNT) { null }
            )
        }
    }

    fun updateNerveMaxUs(channel: String, us: Int) {
        val clamped = us.coerceIn(20, 500)
        _uiState.update { cur ->
            when (channel.uppercase()) {
                "MED" -> cur.copy(medMaxUs = clamped)
                "RAD" -> cur.copy(radMaxUs = clamped)
                "ULN" -> cur.copy(ulnMaxUs = clamped)
                else -> cur
            }
        }
    }

    fun currentModeKey(state: TremorUiState = _uiState.value): String = when {
        !state.latest.neuromodMode -> "FES"
        state.tpnsPattern == 2 -> "TPNS2"
        state.tpnsPattern == 3 -> "TPNS3"
        state.tpnsPattern == 4 -> "TPNS_PHASE"
        else -> "NEURO"
    }

    fun captureCurrentPreset(slotIndex: Int, customName: String = ""): TremorPreset {
        val cur = _uiState.value
        val l = cur.latest
        val name = customName.trim().ifEmpty { "Preset ${slotIndex + 1}" }.take(40)
        return TremorPreset(
            name = name,
            savedAtMs = System.currentTimeMillis(),
            mode = currentModeKey(cur),
            intensityUs = l.intensityLimitUs.coerceIn(20, 500),
            emdMs = l.emdMs.coerceIn(10, 120),
            neuroFreqHz = cur.neuroFreqHz.coerceIn(5, 20),
            fesPhaseDeg = ((cur.fesPhaseDeg % 360) + 360) % 360,
            jitterOn = l.jitterOn,
            adaptOn = l.adaptOn,
            medUs = cur.medMaxUs.coerceIn(20, 500),
            radUs = cur.radMaxUs.coerceIn(20, 500),
            ulnUs = cur.ulnMaxUs.coerceIn(20, 500),
            hasRevE = l.dacPresent || l.adcPresent,
            targetCurrentMa = cur.targetCurrentMa.coerceIn(0.5f, 10.0f),
            targetHvVolts = cur.targetHvVolts.toInt().coerceIn(74, 80),
            openLeadGuard = cur.openLeadGuard
        )
    }

    fun savePreset(slotIndex: Int, customName: String) {
        val preset = captureCurrentPreset(slotIndex, customName)
        val updated = presetStore?.saveSlot(slotIndex, preset)
            ?: _uiState.value.presets.toMutableList().apply { this[slotIndex] = preset }
        _uiState.update {
            it.copy(
                presets = updated,
                lastMessage = "Saved \"${preset.name}\" to Slot ${slotIndex + 1}"
            )
        }
    }

    fun renamePreset(slotIndex: Int, newName: String) {
        val updated = presetStore?.renameSlot(slotIndex, newName) ?: return
        _uiState.update { it.copy(presets = updated) }
    }

    fun clearPreset(slotIndex: Int) {
        val updated = presetStore?.clearSlot(slotIndex)
            ?: _uiState.value.presets.toMutableList().apply { this[slotIndex] = null }
        _uiState.update {
            it.copy(
                presets = updated,
                lastMessage = "Cleared Slot ${slotIndex + 1}"
            )
        }
    }

    fun recallPreset(slotIndex: Int): Boolean {
        val cur = _uiState.value
        val preset = cur.presets.getOrNull(slotIndex) ?: return false
        if (cur.connectionState != ConnectionState.CONNECTED) {
            setMessage("Not connected")
            return false
        }
        val packets = preset.buildRecallPackets(
            dacPresent = cur.latest.dacPresent,
            adcPresent = cur.latest.adcPresent
        )
        _uiState.update { s ->
            val nextPat = when (preset.mode) {
                "TPNS2" -> 2
                "TPNS3" -> 3
                "TPNS_PHASE" -> 4
                else -> 0
            }
            s.copy(
                tpnsPattern = nextPat,
                lastTpnsPattern = if (nextPat in 2..4) nextPat else s.lastTpnsPattern,
                neuroFreqHz = preset.neuroFreqHz,
                fesPhaseDeg = preset.fesPhaseDeg,
                medMaxUs = preset.medUs,
                radMaxUs = preset.radUs,
                ulnMaxUs = preset.ulnUs,
                targetCurrentMa = if (preset.hasRevE && s.latest.dacPresent) preset.targetCurrentMa else s.targetCurrentMa,
                targetHvVolts = if (preset.hasRevE && s.latest.dacPresent) preset.targetHvVolts.toFloat() else s.targetHvVolts,
                openLeadGuard = if (preset.hasRevE && s.latest.adcPresent) preset.openLeadGuard else s.openLeadGuard,
                lastMessage = "Recalling \"${preset.name}\" (Slot ${slotIndex + 1})..."
            )
        }
        packets.forEachIndexed { idx, pkt ->
            val delayMs = idx * 90L
            if (delayMs == 0L) {
                sendCommand(pkt)
            } else {
                recallExecutor.schedule({
                    if (_uiState.value.connectionState == ConnectionState.CONNECTED) {
                        sendCommand(pkt)
                    }
                }, delayMs, TimeUnit.MILLISECONDS)
            }
        }
        return true
    }

    fun openComfortPrompt() {
        _uiState.update { it.copy(showComfortPrompt = true) }
    }

    fun dismissComfortPrompt() {
        _uiState.update { it.copy(showComfortPrompt = false) }
    }

    fun submitComfortRating(rating: Int) {
        val clamped = rating.coerceIn(1, 5)
        val cur = _uiState.value
        val updated = historyStore?.updateLatestRating(
            rating = clamped,
            fallbackDeviceId = cur.deviceId,
            fallbackLevel = tremorLevelFromPower(cur.latest.bandPwr)
        ) ?: cur.sessionHistory
        _uiState.update {
            it.copy(
                sessionHistory = updated,
                showComfortPrompt = false,
                lastMessage = "Saved session comfort rating: $clamped/5"
            )
        }
    }

    private fun tremorLevelFromPower(pwr: Float): Int = when {
        pwr < 0.25f -> 0
        pwr < 0.65f -> 1
        pwr < 1.25f -> 2
        pwr < 2.20f -> 3
        else -> 4
    }

    fun registerCommandSender(sender: ((String) -> Boolean)?) {
        commandSender = sender
    }

    fun selectTpnsMode(): Boolean {
        val pat = _uiState.value.lastTpnsPattern.let { if (it in 2..4) it else 2 }
        val cmd = when (pat) {
            3 -> "MODE,TPNS3"
            4 -> "MODE,TPNS_PHASE"
            else -> "MODE,TPNS2"
        }
        return sendCommand(cmd)
    }

    fun sendCommand(command: String): Boolean {
        val sent = commandSender?.invoke(command) ?: false
        if (!sent) {
            setMessage("Not connected")
        } else {
            val modePat = parseOptimisticTpnsPattern(command)
            if (modePat != null) {
                _uiState.update {
                    it.copy(
                        tpnsPattern = modePat,
                        lastTpnsPattern = if (modePat in 2..4) modePat else it.lastTpnsPattern
                    )
                }
            }
        }
        return sent
    }

    private fun parseOptimisticTpnsPattern(command: String): Int? {
        var result: Int? = null
        for (rawTok in command.split(';')) {
            val tok = rawTok.trim()
            if (tok.startsWith("MODE,", ignoreCase = true)) {
                val arg = tok.substring(5).trim().uppercase()
                result = when (arg) {
                    "FES", "0", "NEURO", "1", "TPNS1", "TOGGLE" -> 0
                    "TPNS2", "2" -> 2
                    "TPNS3", "3" -> 3
                    "TPNS_PHASE", "4" -> 4
                    else -> result
                }
            }
        }
        return result
    }

    fun setServiceRunning(running: Boolean) {
        _uiState.update { it.copy(serviceRunning = running) }
    }

    private fun extractDeviceIdFromName(name: String): String {
        val m = Regex("-([0-9A-Fa-f]{4})$").find(name.trim())
        return m?.groupValues?.get(1)?.uppercase() ?: ""
    }

    fun setConnectionState(state: ConnectionState, deviceName: String = _uiState.value.deviceName) {
        _uiState.update {
            val nextName = if (state == ConnectionState.DISCONNECTED) "" else deviceName
            val nextId = when {
                state == ConnectionState.DISCONNECTED -> ""
                it.deviceId.isNotEmpty() && state == ConnectionState.CONNECTED && nextName == it.deviceName -> it.deviceId
                else -> extractDeviceIdFromName(nextName).ifEmpty { it.deviceId }
            }
            it.copy(
                connectionState = state,
                deviceName = nextName,
                deviceId = nextId,
                tpnsPattern = if (state == ConnectionState.DISCONNECTED) 0 else it.tpnsPattern,
                adaptPct = if (state == ConnectionState.DISCONNECTED) 100 else it.adaptPct,
                adaptSt = if (state == ConnectionState.DISCONNECTED) 0 else it.adaptSt,
                adaptOffSec = if (state == ConnectionState.DISCONNECTED) 2 else it.adaptOffSec,
                nerveWeights = if (state == ConnectionState.DISCONNECTED) listOf(100, 100, 100) else it.nerveWeights
            )
        }
    }

    fun setMessage(msg: String?) {
        _uiState.update { it.copy(lastMessage = msg) }
    }

    fun startRecording(context: Context) {
        initStorage(context)
        val rec = recorder ?: return
        val fileName = rec.start(_uiState.value.deviceId)
        _uiState.update {
            it.copy(
                isRecording = true,
                recordedSamples = 0,
                recordingStartedAtMs = System.currentTimeMillis(),
                activeRecordingName = fileName,
                lastMessage = "Recording to $fileName"
            )
        }
    }

    fun stopRecording() {
        val result = recorder?.stop()
        refreshSavedRecordings()
        _uiState.update {
            it.copy(
                isRecording = false,
                activeRecordingName = null,
                showComfortPrompt = (result != null && result.sampleCount > 0) || it.showComfortPrompt,
                lastMessage = if (result != null) {
                    val where = if (result.exportedToDocuments) {
                        "Documents/TremorESP32/${result.fileName}"
                    } else {
                        result.fileName
                    }
                    "Saved ${result.sampleCount} samples → $where"
                } else {
                    it.lastMessage
                }
            )
        }
    }

    fun refreshSavedRecordings() {
        val list = recorder?.listRecordings().orEmpty()
        _uiState.update { it.copy(savedRecordings = list) }
    }

    fun deleteRecording(fileName: String) {
        recorder?.deleteRecording(fileName)
        refreshSavedRecordings()
        setMessage("Deleted $fileName")
    }

    fun createShareIntent(fileName: String): Intent? = recorder?.createShareIntent(fileName)

    fun onRawBlePayload(payload: String) {
        val lines = payload.split('\n')
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("{")) {
                try {
                    val obj = JSONObject(line)
                    if (obj.has("ota")) {
                        val st = obj.optString("ota", "")
                        val rx = if (obj.has("rx")) obj.optInt("rx") else null
                        val er = if (obj.has("err")) obj.optString("err") else null
                        onOtaEvent(st, rx, er)
                        continue
                    }
                    if (obj.optString("event") == "CAL_DONE") {
                        setMessage("Calibrated: ${"%.2f".format(obj.optDouble("peakHz", 0.0))} Hz (neuro=${obj.optInt("neuroHz", 10)} Hz)")
                        continue
                    }
                    if (obj.optString("event") == "SESSION_TIMEOUT") {
                        _uiState.update {
                            it.copy(
                                showComfortPrompt = true,
                                lastMessage = "15-min session complete — paused. Rate comfort (1–5)."
                            )
                        }
                        sendCommand("GET_SUM")
                        continue
                    }
                    if (obj.optString("event") == "OPEN_LEAD") {
                        val mv = obj.optInt("senseMv", 0)
                        setMessage("Open-lead detected ($mv mV) — check electrode pads & tap Resume")
                        continue
                    }
                    if (obj.optString("event") == "PRC_DONE") {
                        val best = obj.optInt("bestDeg", 270)
                        val bestPwr = obj.optDouble("bestPwr", 0.0)
                        val redPct = obj.optDouble("reductionPct", 0.0).toInt()
                        _uiState.update {
                            it.copy(
                                prcActive = false,
                                fesPhaseDeg = best,
                                lastMessage = "Auto Phase: best ${best}° (pwr ${"%.2f".format(bestPwr)}, −${redPct}%)"
                            )
                        }
                        continue
                    }
                    if (obj.optInt("sum", 0) == 1) {
                        val entry = SessionSummaryEntry(
                            timestampMs = System.currentTimeMillis(),
                            deviceId = obj.optString("deviceId", _uiState.value.deviceId),
                            activeSec = obj.optInt("activeSec", 0),
                            avgPwr = obj.optDouble("avgPwr", 0.0).toFloat(),
                            peakPwr = obj.optDouble("peakPwr", 0.0).toFloat(),
                            pauses = obj.optInt("pauses", 0),
                            tremorLevel = obj.optInt("level", 0).coerceIn(0, 4),
                            calHz = obj.optDouble("calHz", 0.0).toFloat()
                        )
                        val updated = historyStore?.addOrUpdate(entry) ?: (_uiState.value.sessionHistory + entry)
                        _uiState.update {
                            it.copy(
                                sessionHistory = updated,
                                lastMessage = "Summary saved: Lv ${entry.tremorLevel}/4 • ${entry.activeSec}s • avg ${"%.2f".format(entry.avgPwr)}"
                            )
                        }
                        continue
                    }
                } catch (_: Exception) {
                }
                val reply = TremorTelemetryParser.parseJsonReply(line)
                if (reply != null) {
                    _uiState.update { current ->
                        val nextAdaptOn = reply.adapt ?: current.latest.adaptOn
                        val nextAdaptPct = if (!nextAdaptOn) 100 else (reply.adaptPct ?: current.adaptPct)
                        val nextAdaptSt = if (!nextAdaptOn) 0 else (reply.adaptSt ?: current.adaptSt)
                        val nextLatest = current.latest.copy(
                            neuromodMode = when (reply.mode) {
                                "NEURO" -> true
                                "FES" -> false
                                else -> current.latest.neuromodMode
                            },
                            intensityLimitUs = reply.intensityUs ?: current.latest.intensityLimitUs,
                            emdMs = reply.emdMs ?: current.latest.emdMs,
                            jitterOn = reply.jitter ?: current.latest.jitterOn,
                            adaptOn = nextAdaptOn,
                            adaptPct = nextAdaptPct,
                            adaptSt = nextAdaptSt,
                            dacPresent = reply.dac ?: current.latest.dacPresent,
                            adcPresent = reply.adc ?: current.latest.adcPresent
                        )
                        current.copy(
                            firmwareVersion = reply.fw ?: current.firmwareVersion,
                            deviceId = reply.deviceId ?: current.deviceId,
                            fesPhaseDeg = reply.phaseDeg ?: current.fesPhaseDeg,
                            tpnsPattern = reply.tpnsPat ?: current.tpnsPattern,
                            lastTpnsPattern = if (reply.tpnsPat != null && reply.tpnsPat in 2..7) reply.tpnsPat else current.lastTpnsPattern,
                            neuroFreqHz = reply.neuroHz ?: current.neuroFreqHz,
                            rampOn = reply.ramp ?: current.rampOn,
                            trackerMode = reply.track?.uppercase() ?: current.trackerMode,
                            prcActive = when (reply.prc?.uppercase()) {
                                "STARTED" -> true
                                "ABORTED" -> false
                                else -> current.prcActive
                            },
                            medMaxUs = reply.medUs ?: if (reply.ch == 1 && reply.us != null) reply.us else current.medMaxUs,
                            radMaxUs = reply.radUs ?: if (reply.ch == 2 && reply.us != null) reply.us else current.radMaxUs,
                            ulnMaxUs = reply.ulnUs ?: if (reply.ch == 3 && reply.us != null) reply.us else current.ulnMaxUs,
                            targetCurrentMa = reply.currMa ?: current.targetCurrentMa,
                            targetHvVolts = reply.targetHv ?: current.targetHvVolts,
                            openLeadGuard = reply.openLeadGuard ?: current.openLeadGuard,
                            adaptPct = nextAdaptPct,
                            adaptSt = nextAdaptSt,
                            adaptRef = reply.adaptRef ?: current.adaptRef,
                            adaptIntervalSec = reply.adaptSec ?: current.adaptIntervalSec,
                            adaptMultiKnob = reply.adaptMk ?: current.adaptMultiKnob,
                            adaptOffSec = reply.adaptOff ?: current.adaptOffSec,
                            adaptNerveWeight = reply.adaptNw ?: current.adaptNerveWeight,
                            nerveWeights = if (!nextAdaptOn) listOf(100, 100, 100) else (reply.nw ?: current.nerveWeights),
                            adaptHwMode = reply.adaptHw ?: current.adaptHwMode,
                            activeCurrentMa = reply.actMa ?: current.activeCurrentMa,
                            activeHvVolts = reply.actHv ?: current.activeHvVolts,
                            latest = nextLatest,
                            lastMessage = when {
                                reply.error != null -> "Error: ${reply.error}"
                                reply.state != null -> "State: ${reply.state}"
                                reply.mode != null -> "Mode: ${reply.mode}"
                                reply.phaseDeg != null -> "Phase offset: ${reply.phaseDeg}°"
                                reply.currMa != null -> "Current limit: ${"%.1f".format(reply.currMa)} mA"
                                reply.targetHv != null -> "Target HV rail: ${"%.1f".format(reply.targetHv)} V"
                                reply.openLeadGuard != null -> "Open-lead guard: ${if (reply.openLeadGuard) "ON" else "OFF"}"
                                else -> current.lastMessage
                            }
                        )
                    }
                }
            } else if (line == "PONG") {
                setMessage("Link OK (PONG)")
            } else {
                val rawSample = TremorTelemetryParser.parseCsv(line)
                if (rawSample != null) {
                    val snap = _uiState.value
                    val resolvedPct = when {
                        !rawSample.adaptOn -> 100
                        rawSample.hasAdaptLive -> rawSample.adaptPct
                        else -> snap.adaptPct
                    }
                    val resolvedSt = when {
                        !rawSample.adaptOn -> 0
                        rawSample.hasAdaptLive -> rawSample.adaptSt
                        else -> snap.adaptSt
                    }
                    val sample = rawSample.copy(
                        deviceId = snap.deviceId,
                        adaptPct = resolvedPct,
                        adaptSt = resolvedSt
                    )
                    val count = if (snap.isRecording) {
                        recorder?.append(sample) ?: snap.recordedSamples
                    } else {
                        snap.recordedSamples
                    }
                    _uiState.update { current ->
                        val nextHistory = (current.history + sample).takeLast(MAX_HISTORY_SAMPLES)
                        current.copy(
                            latest = sample,
                            adaptPct = resolvedPct,
                            adaptSt = resolvedSt,
                            history = nextHistory,
                            recordedSamples = if (current.isRecording) count else current.recordedSamples
                        )
                    }
                }
            }
        }
    }
}
