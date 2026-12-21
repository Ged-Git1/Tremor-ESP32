package com.tremoresp32.phone.ble

import android.content.Context
import android.content.Intent
import com.tremoresp32.phone.data.SessionRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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
    private var recorder: SessionRecorder? = null

    fun initStorage(context: Context) {
        if (recorder == null) {
            recorder = SessionRecorder(context.applicationContext)
        }
        refreshSavedRecordings()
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

    fun setConnectionState(state: ConnectionState, deviceName: String = _uiState.value.deviceName) {
        _uiState.update {
            it.copy(
                connectionState = state,
                deviceName = if (state == ConnectionState.DISCONNECTED) "" else deviceName
            )
        }
    }

    fun setMessage(msg: String?) {
        _uiState.update { it.copy(lastMessage = msg) }
    }

    fun startRecording(context: Context) {
        initStorage(context)
        val rec = recorder ?: return
        val fileName = rec.start()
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
                val reply = TremorTelemetryParser.parseJsonReply(line)
                if (reply != null) {
                    _uiState.update { current ->
                        current.copy(
                            firmwareVersion = reply.fw ?: current.firmwareVersion,
                            lastMessage = when {
                                reply.error != null -> "Error: ${reply.error}"
                                reply.state != null -> "State: ${reply.state}"
                                reply.mode != null -> "Mode: ${reply.mode}"
                                else -> current.lastMessage
                            }
                        )
                    }
                }
            } else if (line == "PONG") {
                setMessage("Link OK (PONG)")
            } else {
                val sample = TremorTelemetryParser.parseCsv(line)
                if (sample != null) {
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
