package com.splitgrab.app.domain.calculator

import com.google.common.truth.Truth.assertThat
import com.splitgrab.app.domain.model.AdjustmentType
import com.splitgrab.app.domain.model.BillAdjustment
import com.splitgrab.app.domain.model.BillItem
import com.splitgrab.app.domain.model.ParsedBill
import com.splitgrab.app.domain.model.Participant
import com.splitgrab.app.domain.model.RoundingMode
import com.splitgrab.app.domain.model.SplitStrategy
import org.junit.Test

class SplitBillCalculatorTest {

    @Test
    fun `splits real GrabFood Group Order with proportional food promos and equal net delivery fees to exact Rupiah`() {
        val participants = listOf(
            Participant("p1", "Kamu"),
            Participant("p2", "Ricky"),
            Participant("p3", "Andreas"),
            Participant("p4", "Charles"),
            Participant("p5", "Naufal"),
            Participant("p6", "Ferdian"),
            Participant("p7", "Sukron", isHost = true, isPaid = true)
        )
        // Subtotal tepat Rp416.500 (seperti struk asli Ciz n' Chic - Untar)
        val items = listOf(
            BillItem("i1", "Chic Schnitzel", quantity = 1, totalPrice = 50_000, assignedParticipantIds = listOf("p1")),
            BillItem("i2", "Chic Schnitzel", quantity = 1, totalPrice = 50_000, assignedParticipantIds = listOf("p2")),
            BillItem("i3", "Chic Steak", quantity = 1, totalPrice = 51_500, assignedParticipantIds = listOf("p3")),
            BillItem("i4", "Chic Steak", quantity = 1, totalPrice = 51_500, assignedParticipantIds = listOf("p3")),
            BillItem("i5", "Chic Steak", quantity = 1, totalPrice = 51_500, assignedParticipantIds = listOf("p4")),
            BillItem("i6", "Chic Schnitzel", quantity = 1, totalPrice = 53_000, assignedParticipantIds = listOf("p5")),
            BillItem("i7", "Chic Schnitzel", quantity = 1, totalPrice = 53_000, assignedParticipantIds = listOf("p6")),
            BillItem("i8", "Chic Schnitzel", quantity = 1, totalPrice = 50_000, assignedParticipantIds = listOf("p7")),
            BillItem("i9", "extra vege", quantity = 1, totalPrice = 6_000, assignedParticipantIds = listOf("p7"))
        )
        val adjustments = listOf(
            BillAdjustment("a1", "Ongkos kirim", 12_000, AdjustmentType.DELIVERY_FEE, SplitStrategy.EQUAL),
            BillAdjustment("a2", "Biaya platform", 2_000, AdjustmentType.SERVICE_FEE, SplitStrategy.EQUAL),
            BillAdjustment("a3", "Rp10.000 off delivery", -10_000, AdjustmentType.DELIVERY_DISCOUNT, SplitStrategy.EQUAL),
            BillAdjustment("a4", "46% off (up to Rp200.000)", -191_590, AdjustmentType.ORDER_DISCOUNT, SplitStrategy.PROPORTIONAL),
            BillAdjustment("a5", "Up to 10% off Group Orders", -41_650, AdjustmentType.ORDER_DISCOUNT, SplitStrategy.PROPORTIONAL)
        )

        val bill = ParsedBill(
            id = "b1",
            merchantName = "Ciz n' Chic - Untar",
            orderDateText = "10 Des 2026, 10:49",
            orderCode = "A-A6CH3DPGWXUBAV",
            participants = participants,
            items = items,
            adjustments = adjustments,
            ocrSubtotal = 416_500,
            ocrGrandTotal = 187_260,
            roundingMode = RoundingMode.EXACT,
            roundUpFractions = false,
            createdAtEpochMs = 0L
        )

        val summary = SplitBillCalculator.calculate(bill)

        assertThat(summary.calculatedSubtotal).isEqualTo(416_500L)
        assertThat(summary.calculatedGrandTotal).isEqualTo(187_260L)
        // Largest remainder menjamin total tagihan eksak sama dengan Rp187.260 tanpa selisih 1 Rupiah pun!
        assertThat(summary.totalBilled).isEqualTo(187_260L)
        assertThat(summary.roundingDelta).isEqualTo(0L)

        // Kamu: food 50.000, 46% off = -23.000, 10% off = -5.000, ongkir +1.715, platform +286, disc ongkir -1.429 = 22.572
        val kamu = summary.breakdowns.first { it.participant.id == "p1" }
        assertThat(kamu.foodSubtotal).isEqualTo(50_000L)
        assertThat(kamu.finalTotal).isEqualTo(22_572L)
    }

    @Test
    fun `handles shared items across 3 participants with exact remainder distribution`() {
        val participants = listOf(
            Participant("p1", "A"),
            Participant("p2", "B"),
            Participant("p3", "C")
        )
        val items = listOf(
            BillItem("i1", "Kerupuk Bersama", totalPrice = 10_000, assignedParticipantIds = listOf("p1", "p2", "p3"))
        )
        val bill = ParsedBill(
            id = "b2",
            merchantName = "Warung",
            orderDateText = "",
            orderCode = null,
            participants = participants,
            items = items,
            adjustments = emptyList(),
            ocrSubtotal = 10_000,
            ocrGrandTotal = 10_000,
            roundUpFractions = false,
            createdAtEpochMs = 0L
        )

        val summary = SplitBillCalculator.calculate(bill)
        assertThat(summary.breakdowns.map { it.finalTotal }).containsExactly(3334L, 3333L, 3333L).inOrder()
        assertThat(summary.totalBilled).isEqualTo(10_000L)
    }

    @Test
    fun `roundUpFractions gives identical prices for identical orders on real 8-person GrabFood bill`() {
        val participants = listOf(
            Participant("p1", "Kamu"),
            Participant("p2", "Ricky"),
            Participant("p3", "Andreas"),
            Participant("p4", "Steven"),
            Participant("p5", "Alicia Laurence"),
            Participant("p6", "Charles Jonathan"),
            Participant("p7", "Naufal Hanif |"),
            Participant("p8", "Sukron Nurtad...", isHost = true, isPaid = true)
        )
        val items = listOf(
            BillItem("i1", "Chic Schnitzel", totalPrice = 50_000, assignedParticipantIds = listOf("p1")),
            BillItem("i2", "Chic Schnitzel", totalPrice = 50_000, assignedParticipantIds = listOf("p2")),
            BillItem("i3", "Chic Steak", totalPrice = 51_500, assignedParticipantIds = listOf("p3")),
            BillItem("i4", "Chic Schnitzel", totalPrice = 53_000, assignedParticipantIds = listOf("p4")),
            BillItem("i5", "Chic Steak", totalPrice = 51_500, assignedParticipantIds = listOf("p5")),
            BillItem("i6", "Chic Steak", totalPrice = 51_500, assignedParticipantIds = listOf("p6")),
            BillItem("i7", "Chic Schnitzel", totalPrice = 53_000, assignedParticipantIds = listOf("p7")),
            BillItem("i8", "Chic Schnitzel", totalPrice = 50_000, assignedParticipantIds = listOf("p8")),
            BillItem("i9", "extra vege", totalPrice = 6_000, assignedParticipantIds = listOf("p8"))
        )
        val adjustments = listOf(
            BillAdjustment("a1", "Ongkos kirim", 12_000, AdjustmentType.DELIVERY_FEE, SplitStrategy.PROPORTIONAL),
            BillAdjustment("a2", "Biaya platform", 2_000, AdjustmentType.SERVICE_FEE, SplitStrategy.PROPORTIONAL),
            BillAdjustment("a3", "Rp10.000 off delivery", -10_000, AdjustmentType.DELIVERY_DISCOUNT, SplitStrategy.PROPORTIONAL),
            BillAdjustment("a4", "46% off (up to Rp200.000)", -191_590, AdjustmentType.ORDER_DISCOUNT, SplitStrategy.PROPORTIONAL),
            BillAdjustment("a5", "Up to 10% off Group Orders", -41_650, AdjustmentType.ORDER_DISCOUNT, SplitStrategy.PROPORTIONAL)
        )
        val bill = ParsedBill(
            id = "b_real",
            merchantName = "Ciz n' Chic - Untar",
            orderDateText = "10 Des 2026, 10:49",
            orderCode = "A-A6CH3DPGWXUBAV",
            participants = participants,
            items = items,
            adjustments = adjustments,
            ocrSubtotal = 416_500,
            ocrGrandTotal = 187_260,
            roundUpFractions = true,
            createdAtEpochMs = 0L
        )

        val summary = SplitBillCalculator.calculate(bill)
        val byId = summary.breakdowns.associateBy { it.participant.id }

        // Kamu & Ricky (sama-sama 50.000) harus 100% identik
        assertThat(byId.getValue("p1").finalTotal).isEqualTo(22_481L)
        assertThat(byId.getValue("p2").finalTotal).isEqualTo(22_481L)
        assertThat(byId.getValue("p1").discountTotal).isEqualTo(-29_200L)
        assertThat(byId.getValue("p2").discountTotal).isEqualTo(-29_200L)
        assertThat(byId.getValue("p1").feeTotal).isEqualTo(1_681L)
        assertThat(byId.getValue("p2").feeTotal).isEqualTo(1_681L)

        // Andreas, Alicia, Charles (sama-sama 51.500) harus 100% identik
        assertThat(byId.getValue("p3").finalTotal).isEqualTo(23_156L)
        assertThat(byId.getValue("p5").finalTotal).isEqualTo(23_156L)
        assertThat(byId.getValue("p6").finalTotal).isEqualTo(23_156L)

        // Steven & Naufal (sama-sama 53.000) harus 100% identik
        assertThat(byId.getValue("p4").finalTotal).isEqualTo(23_830L)
        assertThat(byId.getValue("p7").finalTotal).isEqualTo(23_830L)

        // Konsistensi tampilan: Menu + Diskon + Biaya == exactTotal untuk semua peserta
        for (b in summary.breakdowns) {
            assertThat(b.foodSubtotal + b.discountTotal + b.feeTotal).isEqualTo(b.exactTotal)
        }
    }

    @Test
    fun `roundUpFractions gives identical share for shared items`() {
        val participants = listOf(
            Participant("p1", "A"),
            Participant("p2", "B"),
            Participant("p3", "C")
        )
        val items = listOf(
            BillItem("i1", "Kerupuk Bersama", totalPrice = 10_000, assignedParticipantIds = listOf("p1", "p2", "p3"))
        )
        val bill = ParsedBill(
            id = "b_shared_ceil",
            merchantName = "Warung",
            orderDateText = "",
            orderCode = null,
            participants = participants,
            items = items,
            adjustments = emptyList(),
            ocrSubtotal = 10_000,
            ocrGrandTotal = 10_000,
            roundUpFractions = true,
            createdAtEpochMs = 0L
        )

        val summary = SplitBillCalculator.calculate(bill)
        assertThat(summary.breakdowns.map { it.finalTotal }).containsExactly(3334L, 3334L, 3334L)
    }

    @Test
    fun `applies NEAREST_500 rounding and reports transparent rounding delta`() {
        val participants = listOf(
            Participant("p1", "A"),
            Participant("p2", "B"),
            Participant("p3", "C")
        )
        val items = listOf(
            BillItem("i1", "Ayam", totalPrice = 10_000, assignedParticipantIds = listOf("p1", "p2", "p3"))
        )
        val bill = ParsedBill(
            id = "b3",
            merchantName = "Warung",
            orderDateText = "",
            orderCode = null,
            participants = participants,
            items = items,
            adjustments = emptyList(),
            ocrSubtotal = 10_000,
            ocrGrandTotal = 10_000,
            roundingMode = RoundingMode.NEAREST_500,
            roundUpFractions = false,
            createdAtEpochMs = 0L
        )

        val summary = SplitBillCalculator.calculate(bill)
        // 3334 -> 3500, 3333 -> 3500, 3333 -> 3500 => total 10.500 (+500)
        assertThat(summary.breakdowns.map { it.finalTotal }).containsExactly(3500L, 3500L, 3500L)
        assertThat(summary.totalBilled).isEqualTo(10_500L)
        assertThat(summary.roundingDelta).isEqualTo(500L)
    }
}
