package com.splitgrab.app.domain.parser

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Representasi 1 baris teks hasil OCR yang independen dari Android/ML Kit.
 *
 * @property text Teks mentah hasil OCR.
 * @property left Posisi X kiri ternormalisasi terhadap lebar gambar (0f..1f).
 * @property top Posisi Y atas dalam koordinat piksel global gambar panjang.
 * @property right Posisi X kanan ternormalisasi terhadap lebar gambar (0f..1f).
 * @property bottom Posisi Y bawah dalam koordinat piksel global gambar panjang.
 */
data class OcrLine(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val centerY: Float get() = (top + bottom) / 2f
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
}

/**
 * Menggabungkan hasil OCR dari beberapa vertical tile yang saling overlap
 * dan membuang baris duplikat pada zona batas antar tile.
 */
object OcrLineMerger {

    fun mergeAndDeduplicate(lines: List<OcrLine>): List<OcrLine> {
        if (lines.isEmpty()) return emptyList()
        val sorted = lines
            .filter { it.text.isNotBlank() }
            .sortedWith(compareBy<OcrLine> { it.top }.thenBy { it.left })

        val result = mutableListOf<OcrLine>()
        for (candidate in sorted) {
            val duplicateIdx = result.indexOfLast { existing ->
                isSamePhysicalLine(existing, candidate)
            }
            if (duplicateIdx >= 0) {
                val existing = result[duplicateIdx]
                // Pertahankan versi teks yang lebih lengkap/panjang (biasanya bukan yang terpotong tepi tile)
                if (candidate.text.trim().length > existing.text.trim().length) {
                    result[duplicateIdx] = candidate
                }
            } else {
                result.add(candidate)
            }
        }
        return result
    }

    private fun isSamePhysicalLine(a: OcrLine, b: OcrLine): Boolean {
        val maxHeight = max(a.height, b.height)
        val yDiff = abs(a.centerY - b.centerY)
        if (yDiff > maxHeight * 0.65f) return false

        val horizontalOverlap = min(a.right, b.right) - max(a.left, b.left)
        val minWidth = min(a.right - a.left, b.right - b.left).coerceAtLeast(0.01f)
        if (horizontalOverlap / minWidth < 0.45f) return false

        return normalizeForComparison(a.text) == normalizeForComparison(b.text) ||
            similarity(normalizeForComparison(a.text), normalizeForComparison(b.text)) >= 0.78f
    }

    private fun normalizeForComparison(text: String): String =
        text.lowercase().replace(Regex("\\s+"), " ").trim()

    private fun similarity(a: String, b: String): Float {
        if (a == b) return 1f
        if (a.isEmpty() || b.isEmpty()) return 0f
        if (a.contains(b) || b.contains(a)) {
            return min(a.length, b.length).toFloat() / max(a.length, b.length).toFloat()
        }
        val dist = levenshtein(a, b)
        return 1f - dist.toFloat() / max(a.length, b.length).toFloat()
    }

    private fun levenshtein(a: String, b: String): Int {
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            System.arraycopy(curr, 0, prev, 0, curr.size)
        }
        return prev[b.length]
    }
}
