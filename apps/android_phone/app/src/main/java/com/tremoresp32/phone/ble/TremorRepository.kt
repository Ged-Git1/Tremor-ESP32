package com.tremoresp32.phone.ble

import android.content.Context
import android.content.Intent
import com.tremoresp32.phone.data.SessionHistoryStore
import com.tremoresp32.phone.data.SessionRecorder
import com.tremoresp32.phone.data.SessionSummaryEntry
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

    fun initStorage(context: Context) {
        if (recorder == null) {
            recorder = SessionRecorder(context.applicationContext)
        }
        if (historyStore == null) {
            historyStore = SessionHistoryStore(context.applicationContext)
        }
        refreshSavedRecordings()
        _uiState.update { it.copy(sessionHistory = historyStore?.loadAll().orEmpty()) }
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

    fun sendCommand(command: String): Boolean {
        val sent = commandSender?.invoke(command) ?: false
        if (!sent) {
            setMessage("Not connected")
        }
        return sent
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
                tpnsPattern = if (state == ConnectionState.DISCONNECTED) 0 else it.tpnsPattern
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
                        current.copy(
                            firmwareVersion = reply.fw ?: current.firmwareVersion,
                            deviceId = reply.deviceId ?: current.deviceId,
                            fesPhaseDeg = reply.phaseDeg ?: current.fesPhaseDeg,
                            tpnsPattern = reply.tpnsPat ?: current.tpnsPattern,
                            targetCurrentMa = reply.currMa ?: current.targetCurrentMa,
                            targetHvVolts = reply.targetHv ?: current.targetHvVolts,
                            openLeadGuard = reply.openLeadGuard ?: current.openLeadGuard,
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
                    val sample = rawSample.copy(deviceId = _uiState.value.deviceId)
                    val count = if (_uiState.value.isRecording) {
                        recorder?.append(sample) ?: _uiState.value.recordedSamples
                    } else {
                        _uiState.value.recordedSamples
                    }
                    _uiState.update { current ->
                        val nextHistory = (current.history + sample).takeLast(MAX_HISTORY_SAMPLES)
                        current.copy(
                            latest = sample,
                            history = nextHistory,
                            recordedSamples = if (current.isRecording) count else current.recordedSamples
                        )
                    }
                }
            }
        }
    }
}
