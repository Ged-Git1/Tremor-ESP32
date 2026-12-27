package com.tremoresp32.phone.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.tremoresp32.phone.ble.SavedRecording
import com.tremoresp32.phone.ble.TelemetrySample
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Streams 20 Hz diagnostic telemetry to a local CSV file in app storage
 * (`files/recordings/`) and copies completed sessions to public
 * `Documents/TremorESP32/` via MediaStore so they are visible in Android Files.
 */
class SessionRecorder(private val appContext: Context) {

    private val lock = Any()
    private var activeFile: File? = null
    private var writer: BufferedWriter? = null
    private var sampleCount: Int = 0

    private fun recordingsDir(): File =
        File(appContext.filesDir, "recordings").apply { mkdirs() }

    fun start(deviceId: String = ""): String {
        synchronized(lock) {
            stopInternal(exportToDocuments = false)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val cleanId = deviceId.replace(Regex("[^A-Za-z0-9]"), "")
            val fileName = if (cleanId.isNotEmpty()) {
                "tremor_${cleanId}_$stamp.csv"
            } else {
                "tremor_$stamp.csv"
            }
            val file = File(recordingsDir(), fileName)
            val bw = BufferedWriter(FileWriter(file, false))
            bw.write(TelemetrySample.CSV_HEADER)
            bw.newLine()
            bw.flush()
            activeFile = file
            writer = bw
            sampleCount = 0
            return fileName
        }
    }

    fun append(sample: TelemetrySample): Int {
        synchronized(lock) {
            val bw = writer ?: return sampleCount
            try {
                bw.write(sample.toCsvRow())
                bw.newLine()
                sampleCount++
                if (sampleCount % 20 == 0) {
                    bw.flush()
                }
            } catch (_: Exception) {
            }
            return sampleCount
        }
    }

    fun stop(): StopResult? {
        synchronized(lock) {
            return stopInternal(exportToDocuments = true)
        }
    }

    private fun stopInternal(exportToDocuments: Boolean): StopResult? {
        val file = activeFile ?: return null
        val count = sampleCount
        try {
            writer?.flush()
            writer?.close()
        } catch (_: Exception) {
        }
        writer = null
        activeFile = null
        sampleCount = 0

        val exportedToDocs = if (exportToDocuments && file.exists()) {
            exportToPublicDocuments(file)
        } else {
            false
        }
        return StopResult(
            fileName = file.name,
            sampleCount = count,
            exportedToDocuments = exportedToDocs
        )
    }

    private fun exportToPublicDocuments(sourceFile: File): Boolean {
        return try {
            val resolver = appContext.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOCUMENTS}/TremorESP32"
                )
            }
            val uri = resolver.insert(MediaStore.Files.getContentUri("external"), values)
                ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: return false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun listRecordings(): List<SavedRecording> {
        val files = recordingsDir().listFiles { f -> f.isFile && f.name.endsWith(".csv") }
            ?: return emptyList()
        return files
            .sortedByDescending { it.lastModified() }
            .map { f ->
                SavedRecording(
                    fileName = f.name,
                    absolutePath = f.absolutePath,
                    sizeBytes = f.length(),
                    lastModifiedMs = f.lastModified()
                )
            }
    }

    fun deleteRecording(fileName: String): Boolean {
        val target = File(recordingsDir(), fileName)
        return target.exists() && target.delete()
    }

    fun createShareIntent(fileName: String): Intent? {
        val file = File(recordingsDir(), fileName)
        if (!file.exists()) return null
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, "Tremor ESP32 Diagnostics — $fileName")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    data class StopResult(
        val fileName: String,
        val sampleCount: Int,
        val exportedToDocuments: Boolean
    )
}
