package com.splitgrab.app.domain.parser

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MultiPageOcrMergerTest {

    private var seq = 0
    private val merger = MultiPageOcrMerger()
    private val parser = GrabFoodGroupOrderParser(
        idGenerator = { "id-${++seq}" },
        clock = { 1700000000000L }
    )

    private fun buildThreePageGroupOrder(): Triple<OcrPage, OcrPage, OcrPage> {
        val page1 = OcrPage(
            pageId = "page-1",
            originalIndex = 0,
            imageHeight = 2400,
            lines = listOf(
                OcrLine("16.07", 0.04f, 18f, 0.14f, 46f),
                OcrLine("51%", 0.88f, 18f, 0.96f, 46f),
                OcrLine("10 Des 2026, 10:49", 0.32f, 120f, 0.68f, 152f),
                OcrLine("No. Order (Pengemudi)", 0.04f, 210f, 0.40f, 240f),
                OcrLine("A-A6CH3DPGWXUBAV", 0.50f, 210f, 0.88f, 240f),
                OcrLine("Ciz n' Chic - Untar", 0.16f, 310f, 0.50f, 342f),
                OcrLine("GF-919 • Diantar", 0.16f, 348f, 0.44f, 376f),
                OcrLine("Kamu: 1 hidangan", 0.04f, 520f, 0.36f, 554f),
                OcrLine("1x", 0.04f, 600f, 0.09f, 630f),
                OcrLine("Chic Schnitzel", 0.14f, 600f, 0.40f, 630f),
                OcrLine("50.000", 0.84f, 600f, 0.96f, 630f),
                OcrLine("mushroom", 0.14f, 636f, 0.30f, 662f),
                OcrLine("rice", 0.14f, 668f, 0.22f, 694f),
                OcrLine("Ricky: 1 hidangan", 0.04f, 780f, 0.36f, 814f),
                OcrLine("1x", 0.04f, 860f, 0.09f, 890f),
                OcrLine("Chic Schnitzel", 0.14f, 860f, 0.40f, 890f),
                OcrLine("50.000", 0.84f, 860f, 0.96f, 890f),
                OcrLine("mayonaise", 0.14f, 896f, 0.31f, 922f),
                // Overlap zone with page 2 (Andreas header + first item)
                OcrLine("Andreas: 1 hidangan", 0.04f, 1020f, 0.40f, 1054f),
                OcrLine("1x", 0.04f, 1100f, 0.09f, 1130f),
                OcrLine("Chic Steak", 0.14f, 1100f, 0.36f, 1130f),
                OcrLine("51.500", 0.84f, 1100f, 0.96f, 1130f),
                OcrLine("blackpepper", 0.14f, 1136f, 0.33f, 1162f)
            )
        )

        val page2 = OcrPage(
            pageId = "page-2",
            originalIndex = 1,
            imageHeight = 2400,
            lines = listOf(
                // Repeated status bar + sticky date header (must be stripped)
                OcrLine("16.08", 0.04f, 18f, 0.14f, 46f),
                OcrLine("50%", 0.88f, 18f, 0.96f, 46f),
                OcrLine("10 Des 2026, 10:49", 0.32f, 120f, 0.68f, 152f),
                // Overlap with bottom of page 1
                OcrLine("Andreas: 1 hidangan", 0.04f, 220f, 0.40f, 254f),
                OcrLine("1x", 0.04f, 300f, 0.09f, 330f),
                OcrLine("Chic Steak", 0.14f, 300f, 0.36f, 330f),
                OcrLine("51.500", 0.84f, 300f, 0.96f, 330f),
                OcrLine("blackpepper", 0.14f, 336f, 0.33f, 362f),
                OcrLine("Charles Jonathan: 1 hidangan", 0.04f, 460f, 0.52f, 494f),
                OcrLine("1x", 0.04f, 540f, 0.09f, 570f),
                OcrLine("Chic Steak", 0.14f, 540f, 0.36f, 570f),
                OcrLine("51.500", 0.84f, 540f, 0.96f, 570f),
                OcrLine("Naufal Hanif: 1 hidangan", 0.04f, 660f, 0.46f, 694f),
                OcrLine("1x", 0.04f, 740f, 0.09f, 770f),
                OcrLine("Chic Schnitzel", 0.14f, 740f, 0.40f, 770f),
                OcrLine("53.000", 0.84f, 740f, 0.96f, 770f),
                // Overlap with top of page 3 (Sukron header + first item)
                OcrLine("Sukron Nurtad... (Ketua grup): 2 hidangan", 0.04f, 880f, 0.72f, 914f),
                OcrLine("1x", 0.04f, 960f, 0.09f, 990f),
                OcrLine("Chic Schnitzel", 0.14f, 960f, 0.40f, 990f),
                OcrLine("50.000", 0.84f, 960f, 0.96f, 990f),
                OcrLine("mushroom", 0.14f, 996f, 0.30f, 1022f)
            )
        )

        val page3 = OcrPage(
            pageId = "page-3",
            originalIndex = 2,
            imageHeight = 2400,
            lines = listOf(
                // Repeated status bar + sticky date header
                OcrLine("16.08", 0.04f, 18f, 0.14f, 46f),
                OcrLine("50%", 0.88f, 18f, 0.96f, 46f),
                OcrLine("10 Des 2026, 10:49", 0.32f, 120f, 0.68f, 152f),
                // Overlap with bottom of page 2
                OcrLine("Sukron Nurtad... (Ketua grup): 2 hidangan", 0.04f, 220f, 0.72f, 254f),
                OcrLine("1x", 0.04f, 300f, 0.09f, 330f),
                OcrLine("Chic Schnitzel", 0.14f, 300f, 0.40f, 330f),
                OcrLine("50.000", 0.84f, 300f, 0.96f, 330f),
                OcrLine("mushroom", 0.14f, 336f, 0.30f, 362f),
                // Sukron's 2nd item (only on page 3)
                OcrLine("1x", 0.04f, 420f, 0.09f, 450f),
                OcrLine("extra vege", 0.14f, 420f, 0.34f, 450f),
                OcrLine("6.000", 0.86f, 420f, 0.96f, 450f),
                // Summary section
                OcrLine("Kurangi detail", 0.04f, 540f, 0.30f, 570f),
                OcrLine("Subtotal", 0.04f, 620f, 0.22f, 652f),
                OcrLine("Rp312.000", 0.78f, 620f, 0.96f, 652f),
                OcrLine("Ongkos kirim i", 0.04f, 680f, 0.32f, 712f),
                OcrLine("12.000", 0.84f, 680f, 0.96f, 712f),
                OcrLine("Biaya platform i", 0.04f, 740f, 0.34f, 772f),
                OcrLine("2.000", 0.86f, 740f, 0.96f, 772f),
                OcrLine("Rp10.000 off delivery", 0.10f, 800f, 0.50f, 832f),
                OcrLine("-10.000", 0.82f, 800f, 0.96f, 832f),
                OcrLine("50% off", 0.10f, 860f, 0.30f, 892f),
                OcrLine("-156.000", 0.80f, 860f, 0.96f, 892f),
                OcrLine("Total Harga", 0.04f, 940f, 0.28f, 974f),
                OcrLine("ORp160.000", 0.74f, 940f, 0.96f, 974f),
                OcrLine("Hubungi Grab", 0.35f, 1100f, 0.65f, 1140f)
            )
        )

        return Triple(page1, page2, page3)
    }

    @Test
    fun `merges 3-page GrabFood Group Order with repeated chrome and reconciles 100 percent`() {
        val (page1, page2, page3) = buildThreePageGroupOrder()
        val result = merger.merge(listOf(page1, page2, page3))

        assertThat(result.gaps).isEmpty()
        assertThat(result.seams).hasSize(2)
        assertThat(result.orderedPages.map { it.pageId }).containsExactly("page-1", "page-2", "page-3").inOrder()

        val bill = parser.parse(result.mergedLines, selfDisplayName = "Ferdian")
        assertThat(bill.merchantName).isEqualTo("Ciz n' Chic - Untar")
        assertThat(bill.orderDateText).isEqualTo("10 Des 2026, 10:49")
        assertThat(bill.orderCode).isEqualTo("A-A6CH3DPGWXUBAV")
        assertThat(bill.participants.map { it.name }).containsExactly(
            "Ferdian",
            "Ricky",
            "Andreas",
            "Charles Jonathan",
            "Naufal Hanif",
            "Sukron Nurtad..."
        ).inOrder()
        assertThat(bill.items).hasSize(7)
        assertThat(bill.ocrSubtotal).isEqualTo(312_000L)
        assertThat(bill.ocrGrandTotal).isEqualTo(160_000L)

        val report = ReceiptReconciler.reconcile(bill, result.gaps)
        assertThat(report.isFullyMatched).isTrue()
    }

    @Test
    fun `auto-orders reverse-tapped and shuffled screenshots identically`() {
        val (p1, p2, p3) = buildThreePageGroupOrder()
        val reversed = merger.merge(
            listOf(
                p3.copy(originalIndex = 0),
                p2.copy(originalIndex = 1),
                p1.copy(originalIndex = 2)
            )
        )
        val shuffled = merger.merge(
            listOf(
                p3.copy(originalIndex = 0),
                p1.copy(originalIndex = 1),
                p2.copy(originalIndex = 2)
            )
        )

        assertThat(reversed.gaps).isEmpty()
        assertThat(reversed.orderedPages.map { it.pageId }).containsExactly("page-1", "page-2", "page-3").inOrder()
        assertThat(shuffled.gaps).isEmpty()
        assertThat(shuffled.orderedPages.map { it.pageId }).containsExactly("page-1", "page-2", "page-3").inOrder()

        val billRev = parser.parse(reversed.mergedLines)
        val billShuf = parser.parse(shuffled.mergedLines)
        assertThat(ReceiptReconciler.reconcile(billRev, reversed.gaps).isFullyMatched).isTrue()
        assertThat(ReceiptReconciler.reconcile(billShuf, shuffled.gaps).isFullyMatched).isTrue()
        assertThat(billRev.items.map { it.name to it.totalPrice })
            .isEqualTo(billShuf.items.map { it.name to it.totalPrice })
    }

    @Test
    fun `tolerates half-clipped edge row at page seam and keeps fuller text`() {
        val page1 = OcrPage(
            pageId = "p1",
            originalIndex = 0,
            imageHeight = 2000,
            lines = listOf(
                OcrLine("Ricky: 1 hidangan", 0.04f, 400f, 0.36f, 434f),
                OcrLine("1x", 0.04f, 480f, 0.09f, 510f),
                OcrLine("Chic Schnit", 0.14f, 480f, 0.34f, 510f),
                OcrLine("50.000", 0.84f, 480f, 0.96f, 510f),
                OcrLine("mayonais", 0.14f, 516f, 0.29f, 542f),
                // Half-clipped bottom artifact
                OcrLine("|||", 0.14f, 560f, 0.20f, 575f)
            )
        )
        val page2 = OcrPage(
            pageId = "p2",
            originalIndex = 1,
            imageHeight = 2000,
            lines = listOf(
                // Full versions of the overlap rows
                OcrLine("Ricky: 1 hidangan", 0.04f, 200f, 0.36f, 234f),
                OcrLine("1x", 0.04f, 280f, 0.09f, 310f),
                OcrLine("Chic Schnitzel", 0.14f, 280f, 0.40f, 310f),
                OcrLine("50.000", 0.84f, 280f, 0.96f, 310f),
                OcrLine("mayonaise", 0.14f, 316f, 0.31f, 342f),
                OcrLine("Subtotal", 0.04f, 420f, 0.22f, 452f),
                OcrLine("Rp50.000", 0.78f, 420f, 0.96f, 452f)
            )
        )

        val result = merger.merge(listOf(page1, page2))
        assertThat(result.gaps).isEmpty()
        assertThat(result.seams).hasSize(1)

        val bill = parser.parse(result.mergedLines)
        assertThat(bill.items).hasSize(1)
        assertThat(bill.items[0].name).isEqualTo("Chic Schnitzel")
        assertThat(bill.items[0].modifiers).containsExactly("mayonaise")
        assertThat(bill.ocrSubtotal).isEqualTo(50_000L)
    }

    @Test
    fun `does not falsely merge pages sharing only generic modifiers or different prices`() {
        val pageA = OcrPage(
            pageId = "a",
            originalIndex = 0,
            imageHeight = 2000,
            lines = listOf(
                OcrLine("Andreas: 1 hidangan", 0.04f, 200f, 0.40f, 234f),
                OcrLine("1x", 0.04f, 280f, 0.09f, 310f),
                OcrLine("Chic Steak", 0.14f, 280f, 0.36f, 310f),
                OcrLine("51.500", 0.84f, 280f, 0.96f, 310f),
                OcrLine("barbeque", 0.14f, 316f, 0.30f, 342f),
                OcrLine("fries", 0.14f, 348f, 0.24f, 374f)
            )
        )
        val pageB = OcrPage(
            pageId = "b",
            originalIndex = 1,
            imageHeight = 2000,
            lines = listOf(
                OcrLine("barbeque", 0.14f, 200f, 0.30f, 226f),
                OcrLine("fries", 0.14f, 232f, 0.24f, 258f),
                OcrLine("Charles: 1 hidangan", 0.04f, 320f, 0.40f, 354f),
                OcrLine("1x", 0.04f, 400f, 0.09f, 430f),
                OcrLine("Chic Steak", 0.14f, 400f, 0.36f, 430f),
                OcrLine("53.000", 0.84f, 400f, 0.96f, 430f)
            )
        )

        val result = merger.merge(listOf(pageA, pageB))
        assertThat(result.seams).isEmpty()
        assertThat(result.gaps).containsExactly(PageGap(1, 2))
    }

    @Test
    fun `reports ScreenshotGap warning on non-overlapping pages while keeping content usable`() {
        val (p1, _, p3) = buildThreePageGroupOrder()
        val result = merger.merge(listOf(p1, p3.copy(originalIndex = 1)))

        assertThat(result.gaps).containsExactly(PageGap(1, 2))
        assertThat(result.orderedPages.map { it.pageId }).containsExactly("page-1", "page-3").inOrder()

        val bill = parser.parse(result.mergedLines)
        assertThat(bill.items).isNotEmpty()
        val report = ReceiptReconciler.reconcile(bill, result.gaps)
        assertThat(report.warnings.filterIsInstance<ReconciliationWarning.ScreenshotGap>())
            .containsExactly(ReconciliationWarning.ScreenshotGap(1, 2))
    }

    @Test
    fun `collapses duplicate screenshot without reporting a gap`() {
        val (p1, p2, p3) = buildThreePageGroupOrder()
        val dupP2 = p2.copy(pageId = "page-2-dup", originalIndex = 2)
        val result = merger.merge(listOf(p1, p2, dupP2, p3.copy(originalIndex = 3)))

        assertThat(result.gaps).isEmpty()
        assertThat(result.orderedPages).hasSize(3)
        val bill = parser.parse(result.mergedLines)
        assertThat(ReceiptReconciler.reconcile(bill, result.gaps).isFullyMatched).isTrue()
    }

    @Test
    fun `single page passthrough preserves lines with empty gaps`() {
        val single = OcrPage(
            pageId = "solo",
            originalIndex = 0,
            imageHeight = 1500,
            lines = listOf(
                OcrLine("Chic Schnit", 0.14f, 400f, 0.36f, 430f),
                OcrLine("Chic Schnitzel", 0.14f, 403f, 0.40f, 433f),
                OcrLine("50.000", 0.84f, 402f, 0.96f, 432f)
            )
        )

        val result = merger.merge(listOf(single))
        assertThat(result.gaps).isEmpty()
        assertThat(result.seams).isEmpty()
        assertThat(result.mergedLines.map { it.text }).containsExactly("Chic Schnitzel", "50.000")
    }

    @Test
    fun `incremental append resolves both middle gap and missing summary warnings`() {
        val (p1, p2, p3) = buildThreePageGroupOrder()

        // Skenario A: [1, 3] lalu tambah [2] -> hilangkan ScreenshotGap
        val withGap = merger.merge(listOf(p1, p3.copy(originalIndex = 1)))
        assertThat(withGap.gaps).containsExactly(PageGap(1, 2))
        val filledMiddle = merger.merge(withGap.orderedPages + p2.copy(originalIndex = 2))
        assertThat(filledMiddle.gaps).isEmpty()
        assertThat(
            ReceiptReconciler.reconcile(parser.parse(filledMiddle.mergedLines), filledMiddle.gaps).isFullyMatched
        ).isTrue()

        // Skenario B: [1, 2] lalu tambah [3] -> hilangkan MissingSummary
        val withoutSummary = merger.merge(listOf(p1, p2))
        val billNoSummary = parser.parse(withoutSummary.mergedLines)
        val reportNoSummary = ReceiptReconciler.reconcile(billNoSummary, withoutSummary.gaps)
        assertThat(reportNoSummary.warnings).contains(ReconciliationWarning.MissingSummary)

        val completed = merger.merge(withoutSummary.orderedPages + p3)
        assertThat(completed.gaps).isEmpty()
        val finalReport = ReceiptReconciler.reconcile(parser.parse(completed.mergedLines), completed.gaps)
        assertThat(finalReport.isFullyMatched).isTrue()
    }
}
