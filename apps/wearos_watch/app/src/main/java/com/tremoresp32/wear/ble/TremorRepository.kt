package com.tremoresp32.wear.ble

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared in-process repository bridging [TremorBleService] (background foreground service)
 * and the Wear OS Compose UI.
 */
object TremorRepository {
    private const val MAX_HISTORY_SAMPLES = 120 // ~6 seconds at 20 Hz

    private val _uiState = MutableStateFlow(TremorUiState())
    val uiState: StateFlow<TremorUiState> = _uiState.asStateFlow()

    @Volatile
    private var commandSender: ((String) -> Boolean)? = null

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
                    _uiState.update { current ->
                        val nextHistory = (current.history + sample).takeLast(MAX_HISTORY_SAMPLES)
                        current.copy(
                            latest = sample,
                            history = nextHistory
                        )
                    }
                }
            }
        }
    }
}
