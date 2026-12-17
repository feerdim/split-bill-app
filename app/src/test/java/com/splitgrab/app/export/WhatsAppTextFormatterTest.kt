package com.splitgrab.app.export

import com.google.common.truth.Truth.assertThat
import com.splitgrab.app.domain.calculator.SplitBillCalculator
import com.splitgrab.app.domain.model.AdjustmentType
import com.splitgrab.app.domain.model.BillAdjustment
import com.splitgrab.app.domain.model.BillItem
import com.splitgrab.app.domain.model.ParsedBill
import com.splitgrab.app.domain.model.Participant
import com.splitgrab.app.domain.model.PaymentMethod
import com.splitgrab.app.domain.model.PaymentProfile
import com.splitgrab.app.domain.model.SplitStrategy
import org.junit.Test

class WhatsAppTextFormatterTest {

    @Test
    fun `formats detailed WhatsApp message with shared item tags and host payment methods`() {
        val bill = ParsedBill(
            id = "b1",
            merchantName = "Ciz n' Chic - Untar",
            orderDateText = "10 Des 2026, 10:49",
            orderCode = null,
            participants = listOf(
                Participant("p1", "Budi", isHost = true, isPaid = true),
                Participant("p2", "Ani", isHost = false, isPaid = false)
            ),
            items = listOf(
                BillItem("i1", "Chic Schnitzel", totalPrice = 50_000, assignedParticipantIds = listOf("p1")),
                BillItem("i2", "Extra Vege", totalPrice = 6_000, assignedParticipantIds = listOf("p1", "p2"))
            ),
            adjustments = listOf(
                BillAdjustment("a1", "Ongkos kirim", 10_000, AdjustmentType.DELIVERY_FEE, SplitStrategy.EQUAL)
            ),
            ocrSubtotal = 56_000,
            ocrGrandTotal = 66_000,
            roundUpFractions = false,
            createdAtEpochMs = 0L
        )
        val summary = SplitBillCalculator.calculate(bill)
        val profile = PaymentProfile(
            methods = listOf(PaymentMethod("m1", "BCA", "1234567890", "Budi")),
            qrisImagePath = "/tmp/qris.png"
        )

        val text = WhatsAppTextFormatter.format(summary, profile, detailed = true)

        assertThat(text).contains("*Split Bill — Ciz n' Chic - Untar*")
        assertThat(text).contains("1. Budi (Ketua grup): *Rp58.000*")
        assertThat(text).contains("2. Ani: *Rp8.000*")
        assertThat(text).contains("Extra Vege [bagi 2]: Rp3.000")
        assertThat(text).contains("Total Struk: *Rp66.000*")
        assertThat(text).contains("• BCA 1234567890 a.n. Budi")
        assertThat(text).contains("QRIS tersedia di kartu gambar")
    }

    @Test
    fun `hides Total Struk when roundUpFractions is enabled`() {
        val bill = ParsedBill(
            id = "b2",
            merchantName = "Ciz n' Chic - Untar",
            orderDateText = "10 Des 2026, 10:49",
            orderCode = null,
            participants = listOf(
                Participant("p1", "Kamu"),
                Participant("p2", "Ricky")
            ),
            items = listOf(
                BillItem("i1", "Chic Schnitzel", totalPrice = 50_000, assignedParticipantIds = listOf("p1")),
                BillItem("i2", "Chic Schnitzel", totalPrice = 50_000, assignedParticipantIds = listOf("p2"))
            ),
            adjustments = emptyList(),
            ocrSubtotal = 100_000,
            ocrGrandTotal = 100_000,
            roundUpFractions = true,
            createdAtEpochMs = 0L
        )
        val summary = SplitBillCalculator.calculate(bill)
        val text = WhatsAppTextFormatter.format(summary, PaymentProfile(), detailed = false)

        assertThat(text).doesNotContain("Total Struk")
        assertThat(text).contains("1. Kamu: *Rp50.000*")
        assertThat(text).contains("2. Ricky: *Rp50.000*")
    }
}
