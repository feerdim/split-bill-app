package com.splitgrab.app.domain.calculator

import com.splitgrab.app.domain.model.BillAdjustment
import com.splitgrab.app.domain.model.ParsedBill
import com.splitgrab.app.domain.model.ParticipantAdjustmentShare
import com.splitgrab.app.domain.model.ParticipantItemShare
import com.splitgrab.app.domain.model.ParticipantSplitBreakdown
import com.splitgrab.app.domain.model.RoundingMode
import com.splitgrab.app.domain.model.SplitBillSummary
import com.splitgrab.app.domain.model.SplitStrategy
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * Menghitung pembagian tagihan per peserta secara akurat hingga 1 Rupiah
 * menggunakan Largest Remainder Method (Hamilton apportionment),
 * mendukung shared item, toggle Bagi Rata/Proporsional per komponen, serta pembulatan.
 */
object SplitBillCalculator {

    fun calculate(bill: ParsedBill): SplitBillSummary {
        val participants = bill.participants
        if (participants.isEmpty()) {
            return SplitBillSummary(
                bill = bill,
                breakdowns = emptyList(),
                calculatedSubtotal = bill.calculatedSubtotal,
                calculatedGrandTotal = bill.calculatedGrandTotal,
                totalBilled = 0L,
                roundingDelta = 0L
            )
        }

        val itemSharesByParticipant = participants.associate { it.id to mutableListOf<ParticipantItemShare>() }

        // 1. Alokasikan setiap item (baik 1 orang maupun shared item ke beberapa orang)
        for (item in bill.items) {
            val validOwners = item.assignedParticipantIds.filter { it in itemSharesByParticipant }
            if (validOwners.isEmpty()) continue

            if (bill.roundUpFractions) {
                val perOwner = ceilSafe(item.totalPrice.toDouble() / validOwners.size)
                for (ownerId in validOwners) {
                    itemSharesByParticipant.getValue(ownerId).add(
                        ParticipantItemShare(
                            item = item,
                            shareAmount = perOwner,
                            sharedWithCount = validOwners.size
                        )
                    )
                }
            } else {
                val weights = validOwners.associateWith { 1.0 }
                val allocated = distributeExact(item.totalPrice, validOwners, weights)
                for (ownerId in validOwners) {
                    itemSharesByParticipant.getValue(ownerId).add(
                        ParticipantItemShare(
                            item = item,
                            shareAmount = allocated.getValue(ownerId),
                            sharedWithCount = validOwners.size
                        )
                    )
                }
            }
        }

        val foodSubtotals = participants.associate { p ->
            p.id to itemSharesByParticipant.getValue(p.id).sumOf { it.shareAmount }
        }

        // Peserta aktif = yang memiliki pesanan (> 0), fallback ke semua peserta jika belum ada item
        val activeParticipantIds = participants
            .filter { (foodSubtotals[it.id] ?: 0L) > 0L }
            .map { it.id }
            .ifEmpty { participants.map { it.id } }

        val adjustmentSharesByParticipant =
            participants.associate { it.id to mutableListOf<ParticipantAdjustmentShare>() }
        val exactFeeSums = participants.associate { it.id to 0.0 }.toMutableMap()
        val exactDiscountSums = participants.associate { it.id to 0.0 }.toMutableMap()

        // 2. Alokasikan setiap komponen biaya & diskon sesuai strateginya masing-masing
        for (adjustment in bill.adjustments) {
            val weights: Map<String, Double> = when (adjustment.splitStrategy) {
                SplitStrategy.EQUAL -> activeParticipantIds.associateWith { 1.0 }
                SplitStrategy.PROPORTIONAL -> {
                    val totalFood = activeParticipantIds.sumOf { foodSubtotals[it] ?: 0L }
                    if (totalFood > 0L) {
                        activeParticipantIds.associateWith { (foodSubtotals[it] ?: 0L).toDouble() }
                    } else {
                        activeParticipantIds.associateWith { 1.0 }
                    }
                }
            }

            if (bill.roundUpFractions) {
                val totalWeight = activeParticipantIds.sumOf { weights[it] ?: 0.0 }
                if (totalWeight > 0.0) {
                    for (pid in activeParticipantIds) {
                        val w = (weights[pid] ?: 0.0).coerceAtLeast(0.0)
                        val exactShare = adjustment.amount.toDouble() * (w / totalWeight)
                        if (adjustment.amount > 0L) {
                            exactFeeSums[pid] = exactFeeSums.getValue(pid) + exactShare
                        } else if (adjustment.amount < 0L) {
                            exactDiscountSums[pid] = exactDiscountSums.getValue(pid) + exactShare
                        }
                        val roundedShare = ceilSafe(exactShare)
                        if (roundedShare != 0L) {
                            adjustmentSharesByParticipant.getValue(pid).add(
                                ParticipantAdjustmentShare(
                                    adjustment = adjustment,
                                    shareAmount = roundedShare
                                )
                            )
                        }
                    }
                }
            } else {
                val allocated = distributeExact(adjustment.amount, activeParticipantIds, weights)
                for (participant in participants) {
                    val share = allocated[participant.id] ?: 0L
                    if (share != 0L) {
                        adjustmentSharesByParticipant.getValue(participant.id).add(
                            ParticipantAdjustmentShare(
                                adjustment = adjustment,
                                shareAmount = share
                            )
                        )
                    }
                }
            }
        }

        // 3. Susun rincian tiap peserta dan terapkan pembulatan
        val breakdowns = participants.map { participant ->
            val itemShares = itemSharesByParticipant.getValue(participant.id)
            val adjShares = adjustmentSharesByParticipant.getValue(participant.id)
            val foodSubtotal = foodSubtotals.getValue(participant.id)
            val discountTotal = if (bill.roundUpFractions) {
                ceilSafe(exactDiscountSums.getValue(participant.id))
            } else {
                adjShares.filter { it.shareAmount < 0L }.sumOf { it.shareAmount }
            }
            val feeTotal = if (bill.roundUpFractions) {
                ceilSafe(exactFeeSums.getValue(participant.id))
            } else {
                adjShares.filter { it.shareAmount > 0L }.sumOf { it.shareAmount }
            }
            val exactTotal = (foodSubtotal + discountTotal + feeTotal).coerceAtLeast(0L)
            val finalTotal = applyRounding(exactTotal, bill.roundingMode)

            ParticipantSplitBreakdown(
                participant = participant,
                itemShares = itemShares,
                foodSubtotal = foodSubtotal,
                discountTotal = discountTotal,
                feeTotal = feeTotal,
                adjustmentShares = adjShares,
                exactTotal = exactTotal,
                finalTotal = finalTotal
            )
        }

        val calculatedSubtotal = bill.calculatedSubtotal
        val calculatedGrandTotal = bill.calculatedGrandTotal
        val totalBilled = breakdowns.sumOf { it.finalTotal }

        return SplitBillSummary(
            bill = bill,
            breakdowns = breakdowns,
            calculatedSubtotal = calculatedSubtotal,
            calculatedGrandTotal = calculatedGrandTotal,
            totalBilled = totalBilled,
            roundingDelta = totalBilled - calculatedGrandTotal
        )
    }

    /**
     * Membagi bilangan bulat (positif atau negatif) ke daftar ID berdasarkan bobot
     * sehingga jumlah seluruh bagian selalu 100% sama dengan [totalAmount].
     */
    internal fun distributeExact(
        totalAmount: Long,
        orderedIds: List<String>,
        weights: Map<String, Double>
    ): Map<String, Long> {
        if (orderedIds.isEmpty()) return emptyMap()
        if (totalAmount == 0L) return orderedIds.associateWith { 0L }

        val sign = if (totalAmount < 0L) -1L else 1L
        val absTotal = abs(totalAmount)
        val totalWeight = orderedIds.sumOf { weights[it] ?: 0.0 }

        if (totalWeight <= 0.0) {
            return orderedIds.associateWith { 0L }
        }

        data class Quota(val id: String, val index: Int, val base: Long, val remainder: Double)

        val quotas = orderedIds.mapIndexed { idx, id ->
            val w = (weights[id] ?: 0.0).coerceAtLeast(0.0)
            val exact = absTotal.toDouble() * (w / totalWeight)
            val base = floor(exact).toLong()
            Quota(id = id, index = idx, base = base, remainder = exact - base)
        }

        val baseSum = quotas.sumOf { it.base }
        val leftover = (absTotal - baseSum).toInt().coerceAtLeast(0)

        val bonusIds = quotas
            .sortedWith(compareByDescending<Quota> { it.remainder }.thenBy { it.index })
            .take(leftover)
            .map { it.id }
            .toSet()

        return quotas.associate { q ->
            val absShare = q.base + if (q.id in bonusIds) 1L else 0L
            q.id to (absShare * sign)
        }
    }

    internal fun ceilSafe(value: Double): Long {
        val nearest = value.roundToLong()
        return if (abs(value - nearest.toDouble()) < 1e-6) {
            nearest
        } else {
            ceil(value).toLong()
        }
    }

    internal fun applyRounding(amount: Long, mode: RoundingMode): Long {
        if (mode == RoundingMode.EXACT || amount <= 0L) return amount
        val step = mode.step.toDouble()
        return ((amount / step).roundToLong() * mode.step).coerceAtLeast(0L)
    }
}
