package com.tremoresp32.phone.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class TremorPreset(
    val name: String,
    val savedAtMs: Long = System.currentTimeMillis(),
    val mode: String = "FES", // FES | NEURO | TPNS2 | TPNS3 | TPNS_PHASE
    val intensityUs: Int = 100,
    val emdMs: Int = 45,
    val neuroFreqHz: Int = 10,
    val fesPhaseDeg: Int = 270,
    val jitterOn: Boolean = false,
    val adaptOn: Boolean = false,
    val medUs: Int = 100,
    val radUs: Int = 100,
    val ulnUs: Int = 100,
    val hasRevE: Boolean = false,
    val targetCurrentMa: Float = 8.0f,
    val targetHvVolts: Int = 80,
    val openLeadGuard: Boolean = true
) {
    fun modeLabel(): String = when (mode) {
        "TPNS2" -> "TPNS 2-Ch"
        "TPNS3" -> "TPNS 3-Ch"
        "TPNS_PHASE" -> "Phase Alt"
        "TPNS_CR" -> "CR 3-Ch"
        "TPNS_SR" -> "SR Noise"
        "TPNS_TAPS" -> "TAPS Alt"
        "NEURO" -> "1-Ch MED"
        else -> "FES"
    }

    /**
     * Builds ordered, semicolon-chained BLE command packets (each strictly < 120 bytes
     * to fit firmware's 128-byte `cmdBuf` and macOS/Android BLE MTUs).
     *
     * Packet 1 MUST run before Packet 2 because `MODE,NEURO/TPNS*` resets `max_pulse_us`
     * on transition inside firmware.
     */
    fun buildRecallPackets(dacPresent: Boolean, adcPresent: Boolean): List<String> {
        val safeMode = when (mode) {
            "FES", "NEURO", "TPNS2", "TPNS3", "TPNS_PHASE", "TPNS_CR", "TPNS_SR", "TPNS_TAPS" -> mode
            else -> "FES"
        }
        val maxInt = if (safeMode == "FES") 500 else 180
        val safeEmd = emdMs.coerceIn(10, 120)
        val safeFreq = neuroFreqHz.coerceIn(5, 20)
        val safePhase = ((fesPhaseDeg % 360) + 360) % 360
        val safeInt = intensityUs.coerceIn(20, maxInt)
        val safeMed = medUs.coerceIn(20, 180)
        val safeRad = radUs.coerceIn(20, 180)
        val safeUln = ulnUs.coerceIn(20, 180)

        val pkt1 = "MODE,$safeMode;EMD,$safeEmd;FREQ,$safeFreq;PHASE,$safePhase"
        val pkt2 = "INT,$safeInt;INT_CH,MED,$safeMed;INT_CH,RAD,$safeRad;INT_CH,ULN,$safeUln"
        val pkt3Parts = mutableListOf(
            "JITTER,${if (jitterOn) 1 else 0}",
            "ADAPT,${if (adaptOn) 1 else 0}"
        )
        if (hasRevE && dacPresent) {
            val safeMa = targetCurrentMa.coerceIn(0.5f, 10.0f)
            val safeHv = targetHvVolts.coerceIn(74, 80)
            pkt3Parts.add(String.format(Locale.US, "CURR,%.1f", safeMa))
            pkt3Parts.add("HV,$safeHv")
        }
        if (hasRevE && adcPresent) {
            pkt3Parts.add("OPENLEAD,${if (openLeadGuard) 1 else 0}")
        }
        return listOf(pkt1, pkt2, pkt3Parts.joinToString(";"), "GET")
    }
}

class PresetStore(private val appContext: Context) {

    private val lock = Any()
    private val file = File(appContext.filesDir, "presets.json")

    fun loadAll(): List<TremorPreset?> = synchronized(lock) {
        loadInternal()
    }

    fun saveSlot(slotIndex: Int, preset: TremorPreset): List<TremorPreset?> = synchronized(lock) {
        val list = loadInternal().toMutableList()
        if (slotIndex in 0 until SLOT_COUNT) {
            list[slotIndex] = preset
            saveInternal(list)
        }
        list
    }

    fun renameSlot(slotIndex: Int, newName: String): List<TremorPreset?> = synchronized(lock) {
        val list = loadInternal().toMutableList()
        if (slotIndex in 0 until SLOT_COUNT) {
            val existing = list[slotIndex]
            if (existing != null) {
                val cleaned = newName.trim().ifEmpty { "Preset ${slotIndex + 1}" }.take(40)
                list[slotIndex] = existing.copy(name = cleaned)
                saveInternal(list)
            }
        }
        list
    }

    fun clearSlot(slotIndex: Int): List<TremorPreset?> = synchronized(lock) {
        val list = loadInternal().toMutableList()
        if (slotIndex in 0 until SLOT_COUNT) {
            list[slotIndex] = null
            saveInternal(list)
        }
        list
    }

    private fun loadInternal(): List<TremorPreset?> {
        val out = MutableList<TremorPreset?>(SLOT_COUNT) { null }
        runCatching {
            if (!file.exists()) return out
            val arr = JSONArray(file.readText())
            for (i in 0 until minOf(SLOT_COUNT, arr.length())) {
                if (arr.isNull(i)) continue
                val o = arr.getJSONObject(i)
                out[i] = TremorPreset(
                    name = o.optString("name", "Preset ${i + 1}").take(40),
                    savedAtMs = o.optLong("savedAtMs", System.currentTimeMillis()),
                    mode = o.optString("mode", "FES"),
                    intensityUs = o.optInt("intensityUs", 100).coerceIn(20, 500),
                    emdMs = o.optInt("emdMs", 45).coerceIn(10, 120),
                    neuroFreqHz = o.optInt("neuroFreqHz", 10).coerceIn(5, 20),
                    fesPhaseDeg = ((o.optInt("fesPhaseDeg", 270) % 360) + 360) % 360,
                    jitterOn = o.optBoolean("jitterOn", false),
                    adaptOn = o.optBoolean("adaptOn", false),
                    medUs = o.optInt("medUs", 100).coerceIn(20, 180),
                    radUs = o.optInt("radUs", 100).coerceIn(20, 180),
                    ulnUs = o.optInt("ulnUs", 100).coerceIn(20, 180),
                    hasRevE = o.optBoolean("hasRevE", false),
                    targetCurrentMa = o.optDouble("targetCurrentMa", 8.0).toFloat().coerceIn(0.5f, 10.0f),
                    targetHvVolts = o.optInt("targetHvVolts", 80).coerceIn(74, 80),
                    openLeadGuard = o.optBoolean("openLeadGuard", true)
                )
            }
        }
        return out
    }

    private fun saveInternal(list: List<TremorPreset?>) {
        val arr = JSONArray()
        for (i in 0 until SLOT_COUNT) {
            val p = list.getOrNull(i)
            if (p == null) {
                arr.put(JSONObject.NULL)
            } else {
                arr.put(JSONObject().apply {
                    put("name", p.name)
                    put("savedAtMs", p.savedAtMs)
                    put("mode", p.mode)
                    put("intensityUs", p.intensityUs)
                    put("emdMs", p.emdMs)
                    put("neuroFreqHz", p.neuroFreqHz)
                    put("fesPhaseDeg", p.fesPhaseDeg)
                    put("jitterOn", p.jitterOn)
                    put("adaptOn", p.adaptOn)
                    put("medUs", p.medUs)
                    put("radUs", p.radUs)
                    put("ulnUs", p.ulnUs)
                    put("hasRevE", p.hasRevE)
                    put("targetCurrentMa", p.targetCurrentMa.toDouble())
                    put("targetHvVolts", p.targetHvVolts)
                    put("openLeadGuard", p.openLeadGuard)
                })
            }
        }
        runCatching { file.writeText(arr.toString()) }
    }

    companion object {
        const val SLOT_COUNT = 5
    }
}
