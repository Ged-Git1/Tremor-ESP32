package com.tremoresp32.phone.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SessionSummaryEntry(
    val timestampMs: Long,
    val deviceId: String,
    val activeSec: Int,
    val avgPwr: Float,
    val peakPwr: Float,
    val pauses: Int,
    val tremorLevel: Int,          // 0..4
    val calHz: Float,
    val comfortRating: Int? = null // 1..5 or null
)

class SessionHistoryStore(private val appContext: Context) {

    private val lock = Any()
    private val file = File(appContext.filesDir, "session_history.json")

    fun loadAll(): List<SessionSummaryEntry> = synchronized(lock) {
        loadInternal()
    }

    fun addOrUpdate(entry: SessionSummaryEntry): List<SessionSummaryEntry> = synchronized(lock) {
        val list = loadInternal().toMutableList()
        val idx = list.indexOfLast {
            kotlin.math.abs(it.timestampMs - entry.timestampMs) < 60_000L && it.deviceId == entry.deviceId
        }
        if (idx >= 0) {
            val existingRating = list[idx].comfortRating
            list[idx] = entry.copy(comfortRating = entry.comfortRating ?: existingRating)
        } else {
            list.add(entry)
        }
        val trimmed = list.sortedBy { it.timestampMs }.takeLast(MAX_ENTRIES)
        saveInternal(trimmed)
        trimmed
    }

    fun updateLatestRating(
        rating: Int,
        fallbackDeviceId: String = "",
        fallbackLevel: Int = 0
    ): List<SessionSummaryEntry> = synchronized(lock) {
        val clamped = rating.coerceIn(1, 5)
        val list = loadInternal().toMutableList()
        val idx = list.indices.maxByOrNull { list[it].timestampMs }
        if (idx != null) {
            list[idx] = list[idx].copy(comfortRating = clamped)
        } else {
            list.add(
                SessionSummaryEntry(
                    timestampMs = System.currentTimeMillis(),
                    deviceId = fallbackDeviceId,
                    activeSec = 0,
                    avgPwr = 0f,
                    peakPwr = 0f,
                    pauses = 0,
                    tremorLevel = fallbackLevel.coerceIn(0, 4),
                    calHz = 0f,
                    comfortRating = clamped
                )
            )
        }
        val trimmed = list.sortedBy { it.timestampMs }.takeLast(MAX_ENTRIES)
        saveInternal(trimmed)
        trimmed
    }

    private fun loadInternal(): List<SessionSummaryEntry> = runCatching {
        if (!file.exists()) return emptyList()
        val arr = JSONArray(file.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SessionSummaryEntry(
                timestampMs = o.optLong("ts"),
                deviceId = o.optString("dev"),
                activeSec = o.optInt("act"),
                avgPwr = o.optDouble("avg", 0.0).toFloat(),
                peakPwr = o.optDouble("peak", 0.0).toFloat(),
                pauses = o.optInt("pauses"),
                tremorLevel = o.optInt("lvl").coerceIn(0, 4),
                calHz = o.optDouble("cal", 0.0).toFloat(),
                comfortRating = if (o.isNull("comfort")) null
                else o.optInt("comfort").takeIf { it in 1..5 }
            )
        }
    }.getOrDefault(emptyList())

    private fun saveInternal(list: List<SessionSummaryEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("ts", e.timestampMs)
                put("dev", e.deviceId)
                put("act", e.activeSec)
                put("avg", e.avgPwr.toDouble())
                put("peak", e.peakPwr.toDouble())
                put("pauses", e.pauses)
                put("lvl", e.tremorLevel)
                put("cal", e.calHz.toDouble())
                put("comfort", e.comfortRating ?: JSONObject.NULL)
            })
        }
        runCatching { file.writeText(arr.toString()) }
    }

    companion object {
        private const val MAX_ENTRIES = 90
    }
}
