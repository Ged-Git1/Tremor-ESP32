package com.tremoresp32.wear.ble

import android.content.Context
import com.tremoresp32.wear.data.PresetStore
import com.tremoresp32.wear.data.TremorPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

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

    @Volatile
    private var presetStore: PresetStore? = null

    private val recallExecutor = Executors.newSingleThreadScheduledExecutor()

    fun initStorage(context: Context) {
        if (presetStore == null) {
            presetStore = PresetStore(context.applicationContext)
        }
        _uiState.update {
            it.copy(presets = presetStore?.loadAll() ?: List(PresetStore.SLOT_COUNT) { null })
        }
    }

    fun savePreset(slotIndex: Int) {
        val cur = _uiState.value
        val l = cur.latest
        val modeKey = when {
            !l.neuromodMode -> "FES"
            cur.tpnsPattern == 2 -> "TPNS2"
            cur.tpnsPattern == 3 -> "TPNS3"
            cur.tpnsPattern == 4 -> "TPNS_PHASE"
            else -> "NEURO"
        }
        val preset = TremorPreset(
            name = "Preset ${slotIndex + 1}",
            savedAtMs = System.currentTimeMillis(),
            mode = modeKey,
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
        val updated = presetStore?.saveSlot(slotIndex, preset)
            ?: cur.presets.toMutableList().apply { this[slotIndex] = preset }
        _uiState.update {
            it.copy(presets = updated, lastMessage = "Saved Slot ${slotIndex + 1}")
        }
    }

    fun clearPreset(slotIndex: Int) {
        val updated = presetStore?.clearSlot(slotIndex)
            ?: _uiState.value.presets.toMutableList().apply { this[slotIndex] = null }
        _uiState.update {
            it.copy(presets = updated, lastMessage = "Cleared Slot ${slotIndex + 1}")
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
                lastMessage = "Recalled Slot ${slotIndex + 1}"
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

    fun cycleTopMode(): Boolean {
        val cur = _uiState.value
        return if (!cur.isTpnsCapable) {
            sendCommand("MODE,TOGGLE")
        } else when {
            !cur.latest.neuromodMode -> sendCommand("MODE,NEURO")
            cur.isNeuroMode -> selectTpnsMode()
            else -> sendCommand("MODE,FES")
        }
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

    fun onRawBlePayload(payload: String) {
        val lines = payload.split('\n')
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("{")) {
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
                    _uiState.update { current ->
                        val resolvedPct = when {
                            !rawSample.adaptOn -> 100
                            rawSample.hasAdaptLive -> rawSample.adaptPct
                            else -> current.adaptPct
                        }
                        val resolvedSt = when {
                            !rawSample.adaptOn -> 0
                            rawSample.hasAdaptLive -> rawSample.adaptSt
                            else -> current.adaptSt
                        }
                        val sample = rawSample.copy(
                            adaptPct = resolvedPct,
                            adaptSt = resolvedSt
                        )
                        val nextHistory = (current.history + sample).takeLast(MAX_HISTORY_SAMPLES)
                        current.copy(
                            latest = sample,
                            adaptPct = resolvedPct,
                            adaptSt = resolvedSt,
                            history = nextHistory
                        )
                    }
                }
            }
        }
    }
}
