package com.splitgrab.app.domain.model

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

enum class AdjustmentType(
    val displayLabel: String,
    val defaultSplitStrategy: SplitStrategy,
    val isDiscount: Boolean
) {
    DELIVERY_FEE("Ongkos Kirim", SplitStrategy.PROPORTIONAL, false),
    SERVICE_FEE("Biaya Platform / Layanan", SplitStrategy.PROPORTIONAL, false),
    DELIVERY_DISCOUNT("Diskon Ongkir", SplitStrategy.PROPORTIONAL, true),
    ORDER_DISCOUNT("Diskon Pesanan / Promo", SplitStrategy.PROPORTIONAL, true),
    TIP("Tip Pengemudi", SplitStrategy.PROPORTIONAL, false)
}

enum class SplitStrategy(val label: String) {
    EQUAL("Bagi Rata"),
    PROPORTIONAL("Proporsional")
}

enum class RoundingMode(val step: Long, val label: String) {
    EXACT(1L, "Eksak"),
    NEAREST_100(100L, "Rp100"),
    NEAREST_500(500L, "Rp500"),
    NEAREST_1000(1000L, "Rp1.000")
}

data class Participant(
    val id: String,
    val name: String,
    val isHost: Boolean = false,
    val declaredItemCount: Int? = null,
    val isPaid: Boolean = false
)

data class BillItem(
    val id: String,
    val name: String,
    val modifiers: List<String> = emptyList(),
    val quantity: Int = 1,
    val totalPrice: Long,
    val assignedParticipantIds: List<String>
) {
    val isShared: Boolean
        get() = assignedParticipantIds.size > 1
}

data class BillAdjustment(
    val id: String,
    val label: String,
    val amount: Long,
    val type: AdjustmentType,
    val splitStrategy: SplitStrategy = type.defaultSplitStrategy
)

data class ParsedBill(
    val id: String,
    val merchantName: String,
    val orderDateText: String,
    val orderCode: String?,
    val participants: List<Participant>,
    val items: List<BillItem>,
    val adjustments: List<BillAdjustment>,
    val ocrSubtotal: Long?,
    val ocrGrandTotal: Long?,
    val roundingMode: RoundingMode = RoundingMode.EXACT,
    val roundUpFractions: Boolean = true,
    val createdAtEpochMs: Long
) {
    val calculatedSubtotal: Long
        get() = items.sumOf { it.totalPrice }

    val calculatedAdjustmentsTotal: Long
        get() = adjustments.sumOf { it.amount }

    val calculatedGrandTotal: Long
        get() = (calculatedSubtotal + calculatedAdjustmentsTotal).coerceAtLeast(0L)
}

data class ParticipantItemShare(
    val item: BillItem,
    val shareAmount: Long,
    val sharedWithCount: Int
)

data class ParticipantAdjustmentShare(
    val adjustment: BillAdjustment,
    val shareAmount: Long
)

data class ParticipantSplitBreakdown(
    val participant: Participant,
    val itemShares: List<ParticipantItemShare>,
    val foodSubtotal: Long,
    val discountTotal: Long,
    val feeTotal: Long,
    val adjustmentShares: List<ParticipantAdjustmentShare>,
    val exactTotal: Long,
    val finalTotal: Long
)

data class SplitBillSummary(
    val bill: ParsedBill,
    val breakdowns: List<ParticipantSplitBreakdown>,
    val calculatedSubtotal: Long,
    val calculatedGrandTotal: Long,
    val totalBilled: Long,
    val roundingDelta: Long
)

data class PaymentMethod(
    val id: String,
    val label: String,
    val accountNumber: String,
    val accountHolder: String
) {
    fun formattedLine(): String = buildString {
        append(label.trim())
        if (accountNumber.isNotBlank()) {
            append(" ")
            append(accountNumber.trim())
        }
        if (accountHolder.isNotBlank()) {
            append(" a.n. ")
            append(accountHolder.trim())
        }
    }
}

data class PaymentProfile(
    val userDisplayName: String = "",
    val methods: List<PaymentMethod> = emptyList(),
    val qrisImagePath: String? = null,
    val defaultRoundingMode: RoundingMode = RoundingMode.EXACT,
    val defaultRoundUpFractions: Boolean = true,
    val defaultDetailedShare: Boolean = false
)

object RupiahFormatter {
    private val symbols = DecimalFormatSymbols(Locale("in", "ID")).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }

    fun format(amount: Long, showPlusSign: Boolean = false): String {
        val formatter = DecimalFormat("#,###", symbols)
        val formattedAbs = formatter.format(abs(amount))
        return when {
            amount < 0 -> "-Rp$formattedAbs"
            amount > 0 && showPlusSign -> "+Rp$formattedAbs"
            else -> "Rp$formattedAbs"
        }
    }

    fun formatPlain(amount: Long): String {
        val formatter = DecimalFormat("#,###", symbols)
        return if (amount < 0) "-${formatter.format(abs(amount))}" else formatter.format(amount)
    }
}
