package com.splitgrab.app.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.splitgrab.app.domain.model.PaymentProfile
import com.splitgrab.app.domain.model.RupiahFormatter
import com.splitgrab.app.domain.model.SplitBillSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * Merender kartu ringkasan split bill beresolusi tinggi ke file PNG lokal
 * (termasuk info rekening & opsional gambar QRIS host) untuk langsung dibagikan ke WhatsApp/Telegram.
 */
class ReceiptImageExporter(
    private val context: Context
) {
    suspend fun exportToShareUri(
        summary: SplitBillSummary,
        paymentProfile: PaymentProfile,
        includeQris: Boolean = true
    ): Uri = withContext(Dispatchers.Default) {
        val width = 1080
        val pad = 56f
        val contentWidth = width - pad * 2

        val qrisBitmap = if (includeQris && !paymentProfile.qrisImagePath.isNullOrBlank()) {
            runCatching {
                decodeSampledBitmap(paymentProfile.qrisImagePath, reqWidth = 520, reqHeight = 560)
            }.getOrNull()
        } else {
            null
        }

        // Hitung tinggi dinamis sebelum membuat Canvas
        val showTotalBox = !summary.bill.roundUpFractions
        val headerHeight = 230f
        val rowHeight = 112f
        val listHeight = summary.breakdowns.size * rowHeight + 36f
        val totalBoxHeight = if (showTotalBox) {
            136f + if (summary.roundingDelta != 0L) 42f else 0f
        } else {
            0f
        }
        val methodsHeight = if (paymentProfile.methods.isNotEmpty()) {
            92f + paymentProfile.methods.size * 48f
        } else {
            0f
        }
        val qrisDrawHeight = if (qrisBitmap != null) {
            val targetW = min(480f, contentWidth)
            val aspect = qrisBitmap.height.toFloat() / qrisBitmap.width.coerceAtLeast(1).toFloat()
            (targetW * aspect).coerceAtMost(560f) + 96f
        } else {
            0f
        }
        val footerHeight = 96f

        val totalHeight = (headerHeight + listHeight + totalBoxHeight + methodsHeight + qrisDrawHeight + footerHeight)
            .toInt()
            .coerceAtLeast(600)

        val bitmap = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Latar kartu
        canvas.drawColor(Color.parseColor("#F5F7F6"))

        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(
            RectF(28f, 28f, width - 28f, totalHeight - 28f),
            36f,
            36f,
            cardBgPaint
        )

        // Header strip hijau
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00B14F") }
        canvas.drawRoundRect(
            RectF(28f, 28f, width - 28f, headerHeight),
            36f,
            36f,
            headerPaint
        )
        canvas.drawRect(28f, headerHeight - 36f, width - 28f, headerHeight, headerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6FFFFFF")
            textSize = 30f
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CCFFFFFF")
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        canvas.drawText("SPLIT BILL • GRABFOOD", pad + 12f, 94f, badgePaint)
        canvas.drawText(
            truncateText(summary.bill.merchantName, titlePaint, contentWidth - 24f),
            pad + 12f,
            154f,
            titlePaint
        )
        if (summary.bill.orderDateText.isNotBlank()) {
            canvas.drawText(summary.bill.orderDateText, pad + 12f, 198f, subtitlePaint)
        }

        var y = headerHeight + 48f

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18201C")
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5C6B63")
            textSize = 26f
        }
        val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#008F3F")
            textSize = 38f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E3EAE6")
            strokeWidth = 2f
        }

        for (breakdown in summary.breakdowns) {
            val label = buildString {
                append(breakdown.participant.name)
                if (breakdown.participant.isHost) append(" (Host)")
                if (breakdown.participant.isPaid && !breakdown.participant.isHost) append(" ✓")
            }
            val amountStr = RupiahFormatter.format(breakdown.finalTotal)
            val amountWidth = amountPaint.measureText(amountStr) + 28f

            canvas.drawText(
                truncateText(label, namePaint, contentWidth - amountWidth),
                pad + 12f,
                y,
                namePaint
            )
            canvas.drawText(amountStr, width - pad - 12f, y, amountPaint)

            val metaParts = mutableListOf("Menu ${RupiahFormatter.format(breakdown.foodSubtotal)}")
            if (breakdown.discountTotal < 0L) {
                metaParts.add("Diskon ${RupiahFormatter.format(breakdown.discountTotal)}")
            }
            if (breakdown.feeTotal > 0L) {
                metaParts.add("Biaya ${RupiahFormatter.format(breakdown.feeTotal, showPlusSign = true)}")
            }
            canvas.drawText(
                truncateText(metaParts.joinToString(" • "), detailPaint, contentWidth - 24f),
                pad + 12f,
                y + 38f,
                detailPaint
            )

            canvas.drawLine(pad + 12f, y + 66f, width - pad - 12f, y + 66f, dividerPaint)
            y += rowHeight
        }

        if (showTotalBox) {
            // Dashed separator
            val dashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C6D4CC")
                strokeWidth = 3f
                pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
            }
            canvas.drawLine(pad + 12f, y - 24f, width - pad - 12f, y - 24f, dashedPaint)

            // Box Total Struk
            val totalBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EEF8F2") }
            val totalBoxBottom = y + 92f + if (summary.roundingDelta != 0L) 38f else 0f
            canvas.drawRoundRect(
                RectF(pad + 6f, y, width - pad - 6f, totalBoxBottom),
                20f,
                20f,
                totalBoxPaint
            )

            val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#18201C")
                textSize = 34f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("Total Struk", pad + 30f, y + 58f, totalLabelPaint)
            canvas.drawText(
                RupiahFormatter.format(summary.calculatedGrandTotal),
                width - pad - 30f,
                y + 58f,
                amountPaint
            )

            if (summary.roundingDelta != 0L) {
                canvas.drawText(
                    "Total tagihan (pembulatan ${summary.bill.roundingMode.label}): ${RupiahFormatter.format(summary.totalBilled)}",
                    pad + 30f,
                    y + 104f,
                    detailPaint
                )
            }

            y = totalBoxBottom + 44f
        } else {
            y += 16f
        }

        // Info Rekening / E-Wallet
        if (paymentProfile.methods.isNotEmpty()) {
            val sectionHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#18201C")
                textSize = 32f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val methodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#33413A")
                textSize = 30f
            }
            canvas.drawText("Transfer ke:", pad + 12f, y, sectionHeaderPaint)
            y += 46f
            for (method in paymentProfile.methods) {
                canvas.drawText(
                    truncateText("• ${method.formattedLine()}", methodPaint, contentWidth - 24f),
                    pad + 12f,
                    y,
                    methodPaint
                )
                y += 46f
            }
            y += 16f
        }

        // QRIS Image
        if (qrisBitmap != null) {
            try {
                val qrisHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#18201C")
                    textSize = 30f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("Scan QRIS untuk bayar", width / 2f, y + 18f, qrisHeaderPaint)

                val targetW = min(460f, contentWidth)
                val aspect = qrisBitmap.height.toFloat() / qrisBitmap.width.coerceAtLeast(1).toFloat()
                val drawH = (targetW * aspect).coerceAtMost(520f)
                val drawW = drawH / aspect.coerceAtLeast(0.1f)
                val left = (width - drawW) / 2f
                val top = y + 36f
                val destRect = RectF(left, top, left + drawW, top + drawH)
                canvas.drawBitmap(qrisBitmap, Rect(0, 0, qrisBitmap.width, qrisBitmap.height), destRect, null)
                y = top + drawH + 32f
            } finally {
                qrisBitmap.recycle()
            }
        }

        // Footer watermark halus
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8A9991")
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Dibuat gratis & offline dengan SplitGrab", width / 2f, totalHeight - 54f, footerPaint)

        // Simpan ke cache/shared_receipts dan bersihkan file lama agar cache tetap kecil
        val shareDir = File(context.cacheDir, "shared_receipts").apply { mkdirs() }
        shareDir.listFiles()
            ?.sortedByDescending { it.lastModified() }
            ?.drop(2)
            ?.forEach { it.delete() }
        val outFile = File(shareDir, "splitgrab_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bitmap.recycle()

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    private fun decodeSampledBitmap(path: String, reqWidth: Int, reqHeight: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= reqWidth &&
            bounds.outHeight / (sampleSize * 2) >= reqHeight
        ) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(path, decodeOptions)
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
