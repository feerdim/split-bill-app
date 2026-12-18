package com.splitgrab.app.domain.parser

import com.google.common.truth.Truth.assertThat
import com.splitgrab.app.domain.model.AdjustmentType
import com.splitgrab.app.domain.model.SplitStrategy
import org.junit.Test

class GrabFoodGroupOrderParserTest {

    private var seq = 0
    private val parser = GrabFoodGroupOrderParser(
        idGenerator = { "id-${++seq}" },
        clock = { 1700000000000L }
    )

    @Test
    fun `parses real GrabFood Group Order screenshot with stacked promos, sticky header duplicate, and detects stitch discrepancy`() {
        // Golden fixture dari long screenshot asli "Ciz n' Chic - Untar" (10 Des 2026, 10:49)
        val lines = listOf(
            // Status bar & top header
            OcrLine("16.07", 0.04f, 10f, 0.14f, 38f),
            OcrLine("51%", 0.88f, 10f, 0.96f, 38f),
            OcrLine("10 Des 2026, 10:49", 0.32f, 120f, 0.68f, 152f),
            OcrLine("No. Order (Pengemudi)", 0.04f, 210f, 0.40f, 240f),
            OcrLine("A-A6CH3DPGWXUBAV", 0.50f, 210f, 0.88f, 240f),
            OcrLine("Ciz n' Chic - Untar", 0.16f, 310f, 0.50f, 342f),
            OcrLine("GF-919 • Diantar", 0.16f, 348f, 0.44f, 376f),
            OcrLine("Jl. Letjen S. Parman No. 23, Tomang, Grogol Petam...", 0.12f, 440f, 0.94f, 470f),
            OcrLine("office", 0.12f, 500f, 0.25f, 530f),
            OcrLine("Catatan untuk pengemudi", 0.04f, 590f, 0.46f, 622f),
            OcrLine("tolong dititipkan di pos satpam", 0.04f, 630f, 0.48f, 658f),

            // Artefak sticky header duplikat di tengah long screenshot!
            OcrLine("10 Des 2026, 10:49", 0.32f, 710f, 0.68f, 742f),
            OcrLine("Kasih tahu ketua grup, agar semua anggota", 0.20f, 780f, 0.85f, 810f),
            OcrLine("mendapatkan apa yang mereka pesan.", 0.20f, 815f, 0.80f, 845f),

            // Kamu: 1 hidangan
            OcrLine("Kamu: 1 hidangan", 0.04f, 920f, 0.36f, 954f),
            OcrLine("1x", 0.04f, 1000f, 0.09f, 1030f),
            OcrLine("Chic Schnitzel", 0.14f, 1000f, 0.40f, 1030f),
            OcrLine("50.000", 0.84f, 1000f, 0.96f, 1030f),
            OcrLine("mushroom", 0.14f, 1036f, 0.30f, 1062f),
            OcrLine("blackpepper", 0.14f, 1068f, 0.33f, 1094f),
            OcrLine("rice", 0.14f, 1100f, 0.22f, 1126f),

            // Ricky: 1 hidangan
            OcrLine("Ricky: 1 hidangan", 0.04f, 1200f, 0.36f, 1234f),
            OcrLine("1x", 0.04f, 1280f, 0.09f, 1310f),
            OcrLine("Chic Schnitzel", 0.14f, 1280f, 0.40f, 1310f),
            OcrLine("50.000", 0.84f, 1280f, 0.96f, 1310f),
            OcrLine("mayonaise", 0.14f, 1316f, 0.31f, 1342f),
            OcrLine("rice", 0.14f, 1348f, 0.22f, 1374f),

            // Andreas: 1 hidangan (dengan 2 item akibat stitch glitch di screenshot asli)
            OcrLine("Andreas: 1 hidangan", 0.04f, 1450f, 0.40f, 1484f),
            OcrLine("1x", 0.04f, 1530f, 0.09f, 1560f),
            OcrLine("Chic Steak", 0.14f, 1530f, 0.36f, 1560f),
            OcrLine("51.500", 0.84f, 1530f, 0.96f, 1560f),
            OcrLine("blackpepper", 0.14f, 1566f, 0.33f, 1592f),
            OcrLine("barbeque", 0.14f, 1598f, 0.30f, 1624f),
            OcrLine("fries", 0.14f, 1630f, 0.24f, 1656f),
            OcrLine("1x", 0.04f, 1710f, 0.09f, 1740f),
            OcrLine("Chic Steak", 0.14f, 1710f, 0.36f, 1740f),
            OcrLine("51.500", 0.84f, 1710f, 0.96f, 1740f),
            OcrLine("barbeque", 0.14f, 1746f, 0.30f, 1772f),
            OcrLine("fries", 0.14f, 1778f, 0.24f, 1804f),

            // Charles Jonathan: 1 hidangan
            OcrLine("Charles Jonathan: 1 hidangan", 0.04f, 1880f, 0.52f, 1914f),
            OcrLine("1x", 0.04f, 1960f, 0.09f, 1990f),
            OcrLine("Chic Steak", 0.14f, 1960f, 0.36f, 1990f),
            OcrLine("51.500", 0.84f, 1960f, 0.96f, 1990f),
            OcrLine("barbeque", 0.14f, 1996f, 0.30f, 2022f),
            OcrLine("fries", 0.14f, 2028f, 0.24f, 2054f),

            // Naufal Hanif |: 1 hidangan
            OcrLine("Naufal Hanif |: 1 hidangan", 0.04f, 2130f, 0.48f, 2164f),
            OcrLine("1x", 0.04f, 2210f, 0.09f, 2240f),
            OcrLine("Chic Schnitzel", 0.14f, 2210f, 0.40f, 2240f),
            OcrLine("53.000", 0.84f, 2210f, 0.96f, 2240f),
            OcrLine("mushroom", 0.14f, 2246f, 0.30f, 2272f),
            OcrLine("fries", 0.14f, 2278f, 0.24f, 2304f),

            // Sukron Nurtad... (Ketua grup): 2 hidangan
            OcrLine("Sukron Nurtad... (Ketua grup): 2 hidangan", 0.04f, 2380f, 0.72f, 2414f),
            OcrLine("1x", 0.04f, 2460f, 0.09f, 2490f),
            OcrLine("Chic Schnitzel", 0.14f, 2460f, 0.40f, 2490f),
            OcrLine("50.000", 0.84f, 2460f, 0.96f, 2490f),
            OcrLine("mushroom", 0.14f, 2496f, 0.30f, 2522f),
            OcrLine("rice", 0.14f, 2528f, 0.22f, 2554f),
            OcrLine("1x", 0.04f, 2610f, 0.09f, 2640f),
            OcrLine("extra vege", 0.14f, 2610f, 0.34f, 2640f),
            OcrLine("6.000", 0.86f, 2610f, 0.96f, 2640f),

            // Summary section
            OcrLine("Kurangi detail", 0.04f, 2720f, 0.30f, 2750f),
            OcrLine("Subtotal", 0.04f, 2810f, 0.22f, 2842f),
            OcrLine("Rp416.500", 0.78f, 2810f, 0.96f, 2842f),
            OcrLine("Ongkos kirim i", 0.04f, 2860f, 0.32f, 2892f),
            OcrLine("12.000", 0.84f, 2860f, 0.96f, 2892f),
            OcrLine("Biaya platform i", 0.04f, 2910f, 0.34f, 2942f),
            OcrLine("2.000", 0.86f, 2910f, 0.96f, 2942f),
            OcrLine("Rp10.000 off delivery", 0.10f, 2960f, 0.50f, 2992f),
            OcrLine("-10.000", 0.82f, 2960f, 0.96f, 2992f),
            OcrLine("46% off (up to Rp200.000)", 0.10f, 3010f, 0.58f, 3042f),
            OcrLine("-191.590", 0.80f, 3010f, 0.96f, 3042f),
            OcrLine("Up to 10% off Group Orders", 0.10f, 3060f, 0.58f, 3092f),
            OcrLine("-41.650", 0.82f, 3060f, 0.96f, 3092f),

            // Total Harga dengan ikon OVO terbaca sebagai prefix "O"
            OcrLine("Total Harga", 0.04f, 3160f, 0.28f, 3194f),
            OcrLine("ORp187.260", 0.74f, 3160f, 0.96f, 3194f),

            // Footer setelah Total (harus diabaikan)
            OcrLine("Jenis pemisahan tagihan", 0.04f, 3220f, 0.44f, 3250f),
            OcrLine("Ketua grup membayar untuk semua orang", 0.45f, 3220f, 0.96f, 3250f),
            OcrLine("Hubungi Grab", 0.35f, 3480f, 0.65f, 3520f)
        )

        val bill = parser.parse(lines)

        assertThat(bill.merchantName).isEqualTo("Ciz n' Chic - Untar")
        assertThat(bill.orderDateText).isEqualTo("10 Des 2026, 10:49")
        assertThat(bill.orderCode).isEqualTo("A-A6CH3DPGWXUBAV")

        // 6 peserta terbaca sesuai urutan
        assertThat(bill.participants.map { it.name }).containsExactly(
            "Kamu",
            "Ricky",
            "Andreas",
            "Charles Jonathan",
            "Naufal Hanif |",
            "Sukron Nurtad..."
        ).inOrder()

        val host = bill.participants.single { it.isHost }
        assertThat(host.name).isEqualTo("Sukron Nurtad...")
        assertThat(host.declaredItemCount).isEqualTo(2)
        assertThat(host.isPaid).isTrue()

        // 8 item terbaca, termasuk modifier multiline
        assertThat(bill.items).hasSize(8)
        assertThat(bill.items.first().name).isEqualTo("Chic Schnitzel")
        assertThat(bill.items.first().modifiers).containsExactly("mushroom", "blackpepper", "rice").inOrder()
        assertThat(bill.items.last().name).isEqualTo("extra vege")
        assertThat(bill.items.last().totalPrice).isEqualTo(6000L)

        // 5 adjustments: 2 biaya + 1 diskon ongkir + 2 diskon makanan/grup
        assertThat(bill.adjustments).hasSize(5)
        val deliveryFee = bill.adjustments[0]
        assertThat(deliveryFee.label).isEqualTo("Ongkos kirim")
        assertThat(deliveryFee.amount).isEqualTo(12000L)
        assertThat(deliveryFee.type).isEqualTo(AdjustmentType.DELIVERY_FEE)
        assertThat(deliveryFee.splitStrategy).isEqualTo(SplitStrategy.PROPORTIONAL)

        val platformFee = bill.adjustments[1]
        assertThat(platformFee.label).isEqualTo("Biaya platform")
        assertThat(platformFee.amount).isEqualTo(2000L)
        assertThat(platformFee.type).isEqualTo(AdjustmentType.SERVICE_FEE)
        assertThat(platformFee.splitStrategy).isEqualTo(SplitStrategy.PROPORTIONAL)

        val deliveryDiscount = bill.adjustments[2]
        assertThat(deliveryDiscount.amount).isEqualTo(-10000L)
        assertThat(deliveryDiscount.type).isEqualTo(AdjustmentType.DELIVERY_DISCOUNT)
        assertThat(deliveryDiscount.splitStrategy).isEqualTo(SplitStrategy.PROPORTIONAL)

        val promo46 = bill.adjustments[3]
        assertThat(promo46.amount).isEqualTo(-191590L)
        assertThat(promo46.type).isEqualTo(AdjustmentType.ORDER_DISCOUNT)
        assertThat(promo46.splitStrategy).isEqualTo(SplitStrategy.PROPORTIONAL)

        val groupPromo = bill.adjustments[4]
        assertThat(groupPromo.amount).isEqualTo(-41650L)
        assertThat(groupPromo.type).isEqualTo(AdjustmentType.ORDER_DISCOUNT)
        assertThat(groupPromo.splitStrategy).isEqualTo(SplitStrategy.PROPORTIONAL)

        assertThat(bill.ocrSubtotal).isEqualTo(416500L)
        assertThat(bill.ocrGrandTotal).isEqualTo(187260L)

        // Reconciler harus menangkap selisih Rp53.000 & mismatch jumlah hidangan Andreas!
        val report = ReceiptReconciler.reconcile(bill)
        assertThat(report.isFullyMatched).isFalse()

        val subtotalWarning = report.warnings.filterIsInstance<ReconciliationWarning.SubtotalMismatch>().single()
        assertThat(subtotalWarning.itemsSum).isEqualTo(363500L)
        assertThat(subtotalWarning.delta).isEqualTo(53000L)

        val andreasWarning = report.warnings.filterIsInstance<ReconciliationWarning.ParticipantCountMismatch>().single()
        assertThat(andreasWarning.participantName).isEqualTo("Andreas")
        assertThat(andreasWarning.declaredCount).isEqualTo(1)
        assertThat(andreasWarning.detectedCount).isEqualTo(2)
    }

    @Test
    fun `parses English GrabFood Group Order receipt cleanly`() {
        val lines = listOf(
            OcrLine("10 Dec 2026, 12:30", 0.30f, 100f, 0.70f, 130f),
            OcrLine("Nasi Padang Sederhana", 0.16f, 220f, 0.60f, 250f),
            OcrLine("GF-102 • Delivered", 0.16f, 256f, 0.48f, 282f),
            OcrLine("Alice (Host): 1 item", 0.04f, 400f, 0.45f, 430f),
            OcrLine("1x", 0.04f, 460f, 0.09f, 490f),
            OcrLine("Nasi Rendang", 0.14f, 460f, 0.44f, 490f),
            OcrLine("40.000", 0.84f, 460f, 0.96f, 490f),
            OcrLine("Bob: 2 items", 0.04f, 540f, 0.32f, 570f),
            OcrLine("2x", 0.04f, 600f, 0.09f, 630f),
            OcrLine("Es Teh Manis", 0.14f, 600f, 0.42f, 630f),
            OcrLine("20.000", 0.84f, 600f, 0.96f, 630f),
            OcrLine("Less details", 0.04f, 700f, 0.30f, 730f),
            OcrLine("Subtotal", 0.04f, 760f, 0.25f, 790f),
            OcrLine("Rp60.000", 0.78f, 760f, 0.96f, 790f),
            OcrLine("Delivery fee", 0.04f, 810f, 0.30f, 840f),
            OcrLine("10.000", 0.84f, 810f, 0.96f, 840f),
            OcrLine("Total", 0.04f, 880f, 0.20f, 910f),
            OcrLine("Rp70.000", 0.78f, 880f, 0.96f, 910f)
        )

        val bill = parser.parse(lines)
        assertThat(bill.merchantName).isEqualTo("Nasi Padang Sederhana")
        assertThat(bill.participants).hasSize(2)
        assertThat(bill.participants[0].isHost).isTrue()
        assertThat(bill.items[1].quantity).isEqualTo(2)
        assertThat(ReceiptReconciler.reconcile(bill).isFullyMatched).isTrue()
    }

    @Test
    fun `merges overlapping OCR lines from adjacent vertical tiles keeping fuller text`() {
        val tile1Line = OcrLine("Chic Schnit", 0.14f, 2050f, 0.36f, 2080f)
        val tile2Line = OcrLine("Chic Schnitzel", 0.14f, 2054f, 0.40f, 2084f)
        val priceLine = OcrLine("50.000", 0.84f, 2052f, 0.96f, 2082f)

        val merged = OcrLineMerger.mergeAndDeduplicate(listOf(tile1Line, tile2Line, priceLine))
        assertThat(merged).hasSize(2)
        assertThat(merged.map { it.text }).containsExactly("Chic Schnitzel", "50.000")
    }

    @Test
    fun `replaces Kamu and You with configured selfDisplayName`() {
        val idLines = listOf(
            OcrLine("Kamu: 1 hidangan", 0.04f, 100f, 0.40f, 130f),
            OcrLine("1x", 0.04f, 160f, 0.09f, 190f),
            OcrLine("Chic Schnitzel", 0.14f, 160f, 0.42f, 190f),
            OcrLine("50.000", 0.84f, 160f, 0.96f, 190f),
            OcrLine("Ricky: 1 hidangan", 0.04f, 240f, 0.40f, 270f),
            OcrLine("1x", 0.04f, 300f, 0.09f, 330f),
            OcrLine("Chic Steak", 0.14f, 300f, 0.38f, 330f),
            OcrLine("51.500", 0.84f, 300f, 0.96f, 330f)
        )

        val replacedId = parser.parse(idLines, selfDisplayName = "Ferdian")
        assertThat(replacedId.participants.map { it.name }).containsExactly("Ferdian", "Ricky").inOrder()

        val defaultId = parser.parse(idLines, selfDisplayName = "")
        assertThat(defaultId.participants.map { it.name }).containsExactly("Kamu", "Ricky").inOrder()

        val enLines = listOf(
            OcrLine("You (Host): 1 item", 0.04f, 100f, 0.45f, 130f),
            OcrLine("1x", 0.04f, 160f, 0.09f, 190f),
            OcrLine("Nasi Rendang", 0.14f, 160f, 0.42f, 190f),
            OcrLine("40.000", 0.84f, 160f, 0.96f, 190f)
        )

        val replacedEn = parser.parse(enLines, selfDisplayName = "Ferdian")
        assertThat(replacedEn.participants.single().name).isEqualTo("Ferdian")
        assertThat(replacedEn.participants.single().isHost).isTrue()
    }

    @Test
    fun `emits MissingSummary warning when both subtotal and grand total are absent`() {
        val linesWithoutSummary = listOf(
            OcrLine("10 Dec 2026, 12:30", 0.30f, 100f, 0.70f, 130f),
            OcrLine("Nasi Padang Sederhana", 0.16f, 220f, 0.60f, 250f),
            OcrLine("GF-102 • Delivered", 0.16f, 256f, 0.48f, 282f),
            OcrLine("Alice (Host): 1 item", 0.04f, 400f, 0.45f, 430f),
            OcrLine("1x", 0.04f, 460f, 0.09f, 490f),
            OcrLine("Nasi Rendang", 0.14f, 460f, 0.44f, 490f),
            OcrLine("40.000", 0.84f, 460f, 0.96f, 490f)
        )

        val bill = parser.parse(linesWithoutSummary)
        assertThat(bill.ocrSubtotal).isNull()
        assertThat(bill.ocrGrandTotal).isNull()

        val report = ReceiptReconciler.reconcile(bill)
        assertThat(report.isFullyMatched).isFalse()
        assertThat(report.warnings).contains(ReconciliationWarning.MissingSummary)
    }
}
