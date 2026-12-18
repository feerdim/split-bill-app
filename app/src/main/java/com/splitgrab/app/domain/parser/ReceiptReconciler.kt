package com.splitgrab.app.domain.parser

import com.splitgrab.app.domain.model.ParsedBill
import com.splitgrab.app.domain.model.RupiahFormatter
import kotlin.math.abs

sealed class ReconciliationWarning {
    abstract val title: String
    abstract val detail: String

    data class SubtotalMismatch(
        val itemsSum: Long,
        val ocrSubtotal: Long,
        val delta: Long
    ) : ReconciliationWarning() {
        override val title: String = "Subtotal item berbeda dari struk"
        override val detail: String =
            "Jumlah item terbaca ${RupiahFormatter.format(itemsSum)}, sedangkan Subtotal struk ${RupiahFormatter.format(ocrSubtotal)} " +
                "(selisih ${RupiahFormatter.format(abs(delta))}). Kemungkinan ada bagian terpotong di antara screenshot."
    }

    data class GrandTotalMismatch(
        val calculatedTotal: Long,
        val ocrGrandTotal: Long,
        val delta: Long
    ) : ReconciliationWarning() {
        override val title: String = "Total akhir berbeda dari struk"
        override val detail: String =
            "Hasil hitung ${RupiahFormatter.format(calculatedTotal)} vs Total Harga struk ${RupiahFormatter.format(ocrGrandTotal)} " +
                "(selisih ${RupiahFormatter.format(abs(delta))}). Cek kembali biaya/diskon."
    }

    data class ParticipantCountMismatch(
        val participantId: String,
        val participantName: String,
        val declaredCount: Int,
        val detectedCount: Int
    ) : ReconciliationWarning() {
        override val title: String = "Jumlah hidangan $participantName tidak cocok"
        override val detail: String =
            "Di struk tertulis $declaredCount hidangan, namun terdeteksi $detectedCount item di bawah $participantName. " +
                "Cek apakah ada item milik peserta lain."
    }

    data class ScreenshotGap(
        val leftPosition: Int,
        val rightPosition: Int
    ) : ReconciliationWarning() {
        override val title: String = "Ada jeda antara screenshot $leftPosition & $rightPosition"
        override val detail: String =
            "Tidak ditemukan bagian tumpang tindih antara screenshot $leftPosition dan $rightPosition. " +
                "Cek apakah ada menu yang terlewat atau tambahkan screenshot bagian tengahnya."
    }

    data object MissingSummary : ReconciliationWarning() {
        override val title: String = "Ringkasan & Total Harga belum terbaca"
        override val detail: String =
            "Subtotal dan Total Harga tidak ditemukan di screenshot. Tambahkan screenshot bagian bawah struk agar diskon & ongkir ikut terhitung."
    }

    data object EmptyItems : ReconciliationWarning() {
        override val title: String = "Belum ada item terbaca"
        override val detail: String =
            "Tidak ada baris menu yang terdeteksi dari gambar. Kamu tetap bisa menambahkan peserta & item secara manual."
    }
}

data class ReconciliationReport(
    val warnings: List<ReconciliationWarning>
) {
    val isFullyMatched: Boolean get() = warnings.isEmpty()
}

object ReceiptReconciler {

    fun reconcile(bill: ParsedBill, pageGaps: List<PageGap> = emptyList()): ReconciliationReport {
        val warnings = mutableListOf<ReconciliationWarning>()

        for (gap in pageGaps) {
            warnings.add(
                ReconciliationWarning.ScreenshotGap(
                    leftPosition = gap.leftPosition,
                    rightPosition = gap.rightPosition
                )
            )
        }

        if (bill.items.isEmpty()) {
            warnings.add(ReconciliationWarning.EmptyItems)
            return ReconciliationReport(warnings)
        }

        if (bill.ocrSubtotal == null && bill.ocrGrandTotal == null) {
            warnings.add(ReconciliationWarning.MissingSummary)
        }

        val itemsSum = bill.calculatedSubtotal
        if (bill.ocrSubtotal != null && itemsSum != bill.ocrSubtotal) {
            warnings.add(
                ReconciliationWarning.SubtotalMismatch(
                    itemsSum = itemsSum,
                    ocrSubtotal = bill.ocrSubtotal,
                    delta = bill.ocrSubtotal - itemsSum
                )
            )
        }

        val calculatedTotal = bill.calculatedGrandTotal
        if (bill.ocrGrandTotal != null && calculatedTotal != bill.ocrGrandTotal) {
            warnings.add(
                ReconciliationWarning.GrandTotalMismatch(
                    calculatedTotal = calculatedTotal,
                    ocrGrandTotal = bill.ocrGrandTotal,
                    delta = bill.ocrGrandTotal - calculatedTotal
                )
            )
        }

        for (participant in bill.participants) {
            val declared = participant.declaredItemCount ?: continue
            val detectedQty = bill.items
                .filter { it.assignedParticipantIds.size == 1 && it.assignedParticipantIds.first() == participant.id }
                .sumOf { it.quantity }
            val detectedRowCount = bill.items
                .count { it.assignedParticipantIds.size == 1 && it.assignedParticipantIds.first() == participant.id }

            // Di GrabFood, "2 hidangan" bisa berarti 2 baris item ATAU total qty = 2
            if (detectedQty != declared && detectedRowCount != declared) {
                warnings.add(
                    ReconciliationWarning.ParticipantCountMismatch(
                        participantId = participant.id,
                        participantName = participant.name,
                        declaredCount = declared,
                        detectedCount = detectedQty
                    )
                )
            }
        }

        return ReconciliationReport(warnings)
    }
}
