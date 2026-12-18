package com.splitgrab.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.splitgrab.app.domain.parser.OcrLine
import com.splitgrab.app.domain.parser.OcrLineMerger
import com.splitgrab.app.domain.parser.OcrPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.InputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class OcrExtractionResult(
    val lines: List<OcrLine>,
    val tilesProcessed: Int,
    val imageWidth: Int,
    val imageHeight: Int
)

/**
 * Mesin OCR 100% on-device & gratis menggunakan Google ML Kit Text Recognition (bundled).
 *
 * Dirancang khusus untuk long screenshot Android:
 * memotong gambar sangat tinggi menjadi vertical tiles dengan overlap menggunakan
 * [BitmapRegionDecoder] sehingga aman dari OutOfMemoryError dan menjaga ketajaman teks.
 */
class TiledOcrEngine(
    private val context: Context
) {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognizeMultipleFromUris(
        uris: List<Uri>,
        startIndex: Int = 0,
        onProgress: (currentImage: Int, totalImages: Int, currentTile: Int, totalTiles: Int) -> Unit = { _, _, _, _ -> }
    ): List<OcrPage> {
        val pages = mutableListOf<OcrPage>()
        val totalImages = uris.size
        for ((offset, uri) in uris.withIndex()) {
            val currentImage = offset + 1
            val result = recognizeFromUri(uri) { currentTile, totalTiles ->
                onProgress(currentImage, totalImages, currentTile, totalTiles)
            }
            pages.add(
                OcrPage(
                    pageId = uri.toString(),
                    originalIndex = startIndex + offset,
                    lines = result.lines,
                    imageHeight = result.imageHeight
                )
            )
        }
        return pages
    }

    suspend fun recognizeFromUri(
        uri: Uri,
        onProgress: (currentTile: Int, totalTiles: Int) -> Unit = { _, _ -> }
    ): OcrExtractionResult = withContext(Dispatchers.Default) {
        val orientation = readExifOrientation(uri)
        val bounds = readImageBounds(uri)
            ?: error("Gagal membaca dimensi gambar screenshot.")

        val rawWidth = bounds.first
        val rawHeight = bounds.second
        val isRotated = orientation != ExifInterface.ORIENTATION_NORMAL &&
            orientation != ExifInterface.ORIENTATION_UNDEFINED

        val allLines = mutableListOf<OcrLine>()
        var tilesProcessed = 0

        if (!isRotated) {
            val decoder = openRegionDecoder(uri)
            if (decoder != null) {
                try {
                    val sampleSize = computeSampleSize(rawWidth)
                    val tileHeight = TILE_HEIGHT_PX * sampleSize
                    val overlap = TILE_OVERLAP_PX * sampleSize
                    val step = (tileHeight - overlap).coerceAtLeast(sampleSize * 200)
                    val totalTiles = max(1, ceil((rawHeight - overlap).coerceAtLeast(1).toDouble() / step).toInt())

                    var y = 0
                    var tileIndex = 0
                    while (y < rawHeight) {
                        tileIndex++
                        onProgress(tileIndex, totalTiles)

                        val bottom = min(y + tileHeight, rawHeight)
                        val rect = Rect(0, y, rawWidth, bottom)
                        val options = BitmapFactory.Options().apply {
                            inSampleSize = sampleSize
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }

                        val tileBitmap = decoder.decodeRegion(rect, options)
                        if (tileBitmap != null) {
                            try {
                                val tileLines = recognizeBitmapTile(
                                    bitmap = tileBitmap,
                                    globalOffsetY = y.toFloat() / sampleSize,
                                    normalizedWidth = tileBitmap.width.toFloat()
                                )
                                allLines.addAll(tileLines)
                                tilesProcessed++
                            } finally {
                                tileBitmap.recycle()
                            }
                        }

                        if (bottom >= rawHeight) break
                        y += step
                    }

                    return@withContext OcrExtractionResult(
                        lines = OcrLineMerger.mergeAndDeduplicate(allLines),
                        tilesProcessed = tilesProcessed,
                        imageWidth = rawWidth / sampleSize,
                        imageHeight = rawHeight / sampleSize
                    )
                } finally {
                    decoder.recycle()
                }
            }
        }

        // Fallback untuk gambar dengan EXIF rotation atau format non-region-decodable (mis. HEIF)
        val fullBitmap = decodeFullBitmapWithExif(uri, orientation, rawWidth)
            ?: error("Gagal memuat gambar screenshot.")

        try {
            val totalHeight = fullBitmap.height
            val totalWidth = fullBitmap.width
            val step = (TILE_HEIGHT_PX - TILE_OVERLAP_PX).coerceAtLeast(200)
            val totalTiles = max(1, ceil((totalHeight - TILE_OVERLAP_PX).coerceAtLeast(1).toDouble() / step).toInt())

            var y = 0
            var tileIndex = 0
            while (y < totalHeight) {
                tileIndex++
                onProgress(tileIndex, totalTiles)

                val sliceHeight = min(TILE_HEIGHT_PX, totalHeight - y)
                val slice = Bitmap.createBitmap(fullBitmap, 0, y, totalWidth, sliceHeight)
                try {
                    val tileLines = recognizeBitmapTile(
                        bitmap = slice,
                        globalOffsetY = y.toFloat(),
                        normalizedWidth = totalWidth.toFloat()
                    )
                    allLines.addAll(tileLines)
                    tilesProcessed++
                } finally {
                    if (slice !== fullBitmap) slice.recycle()
                }

                if (y + sliceHeight >= totalHeight) break
                y += step
            }

            return@withContext OcrExtractionResult(
                lines = OcrLineMerger.mergeAndDeduplicate(allLines),
                tilesProcessed = tilesProcessed,
                imageWidth = totalWidth,
                imageHeight = totalHeight
            )
        } finally {
            fullBitmap.recycle()
        }
    }

    private suspend fun recognizeBitmapTile(
        bitmap: Bitmap,
        globalOffsetY: Float,
        normalizedWidth: Float
    ): List<OcrLine> {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val visionText = recognizer.process(inputImage).await()
        val widthDivisor = normalizedWidth.coerceAtLeast(1f)

        val lines = mutableListOf<OcrLine>()
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val box = line.boundingBox ?: continue
                if (line.text.isBlank()) continue
                lines.add(
                    OcrLine(
                        text = line.text.trim(),
                        left = (box.left.toFloat() / widthDivisor).coerceIn(0f, 1f),
                        top = globalOffsetY + box.top.toFloat(),
                        right = (box.right.toFloat() / widthDivisor).coerceIn(0f, 1f),
                        bottom = globalOffsetY + box.bottom.toFloat()
                    )
                )
            }
        }
        return lines
    }

    private fun readImageBounds(uri: Uri): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        return options.outWidth to options.outHeight
    }

    private fun readExifOrientation(uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun openRegionDecoder(uri: Uri): BitmapRegionDecoder? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                createRegionDecoder(stream)
            }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun createRegionDecoder(stream: InputStream): BitmapRegionDecoder? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BitmapRegionDecoder.newInstance(stream)
        } else {
            BitmapRegionDecoder.newInstance(stream, false)
        }
    }

    private fun decodeFullBitmapWithExif(uri: Uri, orientation: Int, rawWidth: Int): Bitmap? {
        val options = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(rawWidth)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        } ?: return null

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        bitmap.recycle()
        return rotated
    }

    private fun computeSampleSize(rawWidth: Int): Int {
        var sample = 1
        while (rawWidth / sample > MAX_TILE_WIDTH_PX) {
            sample *= 2
        }
        return sample
    }

    companion object {
        private const val MAX_TILE_WIDTH_PX = 1600
        private const val TILE_HEIGHT_PX = 2200
        private const val TILE_OVERLAP_PX = 240
    }
}
