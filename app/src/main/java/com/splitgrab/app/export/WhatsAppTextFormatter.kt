package com.splitgrab.app.export

import com.splitgrab.app.domain.model.PaymentProfile
import com.splitgrab.app.domain.model.RupiahFormatter
import com.splitgrab.app.domain.model.SplitBillSummary

/**
 * Menghasilkan teks tagihan rapi siap copy/share ke WhatsApp (format bold *...*).
 * Pure Kotlin sehingga mudah diuji lewat unit test.
 */
object WhatsAppTextFormatter {

    fun format(
        summary: SplitBillSummary,
        paymentProfile: PaymentProfile,
        detailed: Boolean
    ): String = buildString {
        val bill = summary.bill
        appendLine("*Split Bill — ${bill.merchantName}*")
        if (bill.orderDateText.isNotBlank()) {
            appendLine(bill.orderDateText)
        }
        appendLine()

        summary.breakdowns.forEachIndexed { idx, b ->
            val hostTag = if (b.participant.isHost) " (Ketua grup)" else ""
            val paidTag = if (b.participant.isPaid && !b.participant.isHost) " ✅" else ""
            val baseLine = "${idx + 1}. ${b.participant.name}$hostTag: *${RupiahFormatter.format(b.finalTotal)}*$paidTag"

            if (!detailed) {
                val parts = mutableListOf<String>()
                parts.add("Menu ${RupiahFormatter.format(b.foodSubtotal)}")
                if (b.discountTotal < 0L) {
                    parts.add("Diskon ${RupiahFormatter.format(b.discountTotal)}")
                }
                if (b.feeTotal > 0L) {
                    parts.add("Biaya ${RupiahFormatter.format(b.feeTotal, showPlusSign = true)}")
                }
                appendLine("$baseLine (${parts.joinToString(", ")})")
            } else {
                appendLine(baseLine)
                for (itemShare in b.itemShares) {
                    val sharedTag = if (itemShare.sharedWithCount > 1) " [bagi ${itemShare.sharedWithCount}]" else ""
                    val qtyPrefix = if (itemShare.item.quantity > 1) "${itemShare.item.quantity}x " else ""
                    appendLine("   • $qtyPrefix${itemShare.item.name}$sharedTag: ${RupiahFormatter.format(itemShare.shareAmount)}")
                }
                if (b.discountTotal < 0L) {
                    appendLine("   • Diskon/Promo: ${RupiahFormatter.format(b.discountTotal)}")
                }
                if (b.feeTotal > 0L) {
                    appendLine("   • Ongkir & Biaya: ${RupiahFormatter.format(b.feeTotal, showPlusSign = true)}")
                }
            }
        }

        if (!bill.roundUpFractions) {
            appendLine()
            appendLine("Total Struk: *${RupiahFormatter.format(summary.calculatedGrandTotal)}*")
            if (summary.roundingDelta != 0L) {
                appendLine(
                    "Total Tagihan (pembulatan ${bill.roundingMode.label}): ${RupiahFormatter.format(summary.totalBilled)} " +
                        "(${RupiahFormatter.format(summary.roundingDelta, showPlusSign = true)})"
                )
            }
        }

        if (paymentProfile.methods.isNotEmpty()) {
            appendLine()
            appendLine("*Transfer ke:*")
            for (method in paymentProfile.methods) {
                appendLine("• ${method.formattedLine()}")
            }
        }
        if (!paymentProfile.qrisImagePath.isNullOrBlank()) {
            if (paymentProfile.methods.isEmpty()) appendLine()
            appendLine("_(QRIS tersedia di kartu gambar)_")
        }
    }.trimEnd()
}
