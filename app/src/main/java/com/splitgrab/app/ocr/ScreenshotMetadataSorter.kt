package com.splitgrab.app.ocr

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.util.Calendar
import java.util.Locale

/**
 * Mengurutkan URI screenshot dari yang paling lama ke paling baru sebagai petunjuk awal
 * sebelum pengurutan berbasis overlap teks oleh MultiPageOcrMerger.
 */
class ScreenshotMetadataSorter(
    private val context: Context
) {
    private data class IndexedEntry(
        val originalIndex: Int,
        val uri: Uri,
        val timestampMs: Long?
    )

    fun sortChronologically(uris: List<Uri>): List<Uri> {
        if (uris.size <= 1) return uris

        val entries = uris.mapIndexed { index, uri ->
            IndexedEntry(
                originalIndex = index,
                uri = uri,
                timestampMs = resolveTimestampMs(uri)
            )
        }

        val allHaveTimestamps = entries.all { it.timestampMs != null }
        if (!allHaveTimestamps) return uris

        val distinctTimestamps = entries.mapNotNull { it.timestampMs }.toSet()
        if (distinctTimestamps.size < 2) return uris

        return entries
            .sortedWith(compareBy<IndexedEntry> { it.timestampMs }.thenBy { it.originalIndex })
            .map { it.uri }
    }

    private fun resolveTimestampMs(uri: Uri): Long? {
        return try {
            val projection = arrayOf(
                OpenableColumns.DISPLAY_NAME,
                DATE_TAKEN_COLUMN,
                MediaStore.MediaColumns.DATE_MODIFIED
            )
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null

                val dateTakenIdx = cursor.getColumnIndex(DATE_TAKEN_COLUMN)
                if (dateTakenIdx >= 0 && !cursor.isNull(dateTakenIdx)) {
                    val dateTaken = cursor.getLong(dateTakenIdx)
                    if (dateTaken > 0L) return@use dateTaken
                }

                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                    val displayName = cursor.getString(nameIdx)
                    val fromName = parseTimestampFromFilename(displayName)
                    if (fromName != null) return@use fromName
                }

                val modifiedIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                if (modifiedIdx >= 0 && !cursor.isNull(modifiedIdx)) {
                    val modifiedSec = cursor.getLong(modifiedIdx)
                    if (modifiedSec > 0L) return@use modifiedSec * 1000L
                }

                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseTimestampFromFilename(name: String?): Long? {
        if (name.isNullOrBlank()) return null

        val match = DASHED_TIMESTAMP_REGEX.find(name) ?: COMPACT_TIMESTAMP_REGEX.find(name) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        val hour = match.groupValues[4].toIntOrNull() ?: return null
        val minute = match.groupValues[5].toIntOrNull() ?: return null
        val second = match.groupValues[6].toIntOrNull() ?: return null

        if (month !in 1..12 || day !in 1..31 || hour !in 0..23 || minute !in 0..59 || second !in 0..59) {
            return null
        }

        val cal = Calendar.getInstance(Locale.US).apply {
            clear()
            set(year, month - 1, day, hour, minute, second)
        }
        return cal.timeInMillis
    }

    companion object {
        // String literal agar aman di minSdk 26 tanpa warning InlinedApi / Deprecation
        private const val DATE_TAKEN_COLUMN = "datetaken"

        // Contoh: Screenshot_2026-12-10-16-08-11-08.jpg
        private val DASHED_TIMESTAMP_REGEX = Regex(
            "(20\\d{2})-(\\d{2})-(\\d{2})[-_ T](\\d{2})-(\\d{2})-(\\d{2})"
        )

        // Contoh: Screenshot_20261210_160811.jpg atau Screenshot_20261210-160811.png
        private val COMPACT_TIMESTAMP_REGEX = Regex(
            "(20\\d{2})(\\d{2})(\\d{2})[-_ T](\\d{2})(\\d{2})(\\d{2})"
        )
    }
}
