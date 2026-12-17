package com.splitgrab.app.data.repository

import com.splitgrab.app.data.local.AdjustmentEntity
import com.splitgrab.app.data.local.BillDao
import com.splitgrab.app.data.local.BillEntity
import com.splitgrab.app.data.local.BillItemEntity
import com.splitgrab.app.data.local.BillWithDetails
import com.splitgrab.app.data.local.ItemAssignmentCrossRef
import com.splitgrab.app.data.local.ParticipantEntity
import com.splitgrab.app.domain.model.AdjustmentType
import com.splitgrab.app.domain.model.BillAdjustment
import com.splitgrab.app.domain.model.BillItem
import com.splitgrab.app.domain.model.ParsedBill
import com.splitgrab.app.domain.model.Participant
import com.splitgrab.app.domain.model.RoundingMode
import com.splitgrab.app.domain.model.SplitStrategy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BillRepository(
    private val billDao: BillDao
) {
    fun observeAllBills(): Flow<List<ParsedBill>> =
        billDao.observeAllBills().map { list -> list.map { it.toDomain() } }

    fun observeBill(billId: String): Flow<ParsedBill?> =
        billDao.observeBillById(billId).map { it?.toDomain() }

    suspend fun getBill(billId: String): ParsedBill? =
        billDao.getBillById(billId)?.toDomain()

    suspend fun saveBill(bill: ParsedBill) {
        val billEntity = BillEntity(
            id = bill.id,
            merchantName = bill.merchantName,
            orderDateText = bill.orderDateText,
            orderCode = bill.orderCode,
            ocrSubtotal = bill.ocrSubtotal,
            ocrGrandTotal = bill.ocrGrandTotal,
            roundingMode = bill.roundingMode.name,
            roundUpFractions = bill.roundUpFractions,
            createdAtEpochMs = bill.createdAtEpochMs
        )

        val participantEntities = bill.participants.mapIndexed { idx, p ->
            ParticipantEntity(
                id = p.id,
                billId = bill.id,
                name = p.name,
                isHost = p.isHost,
                declaredItemCount = p.declaredItemCount,
                isPaid = p.isPaid,
                sortOrder = idx
            )
        }

        val validParticipantIds = bill.participants.map { it.id }.toSet()
        val itemEntities = bill.items.mapIndexed { idx, item ->
            BillItemEntity(
                id = item.id,
                billId = bill.id,
                name = item.name,
                modifiersSerialized = item.modifiers.joinToString(MODIFIER_SEP),
                quantity = item.quantity,
                totalPrice = item.totalPrice,
                sortOrder = idx
            )
        }

        val assignments = bill.items.flatMap { item ->
            item.assignedParticipantIds
                .filter { it in validParticipantIds }
                .distinct()
                .map { pid -> ItemAssignmentCrossRef(itemId = item.id, participantId = pid) }
        }

        val adjustmentEntities = bill.adjustments.mapIndexed { idx, adj ->
            AdjustmentEntity(
                id = adj.id,
                billId = bill.id,
                label = adj.label,
                amount = adj.amount,
                type = adj.type.name,
                splitStrategy = adj.splitStrategy.name,
                sortOrder = idx
            )
        }

        billDao.saveFullBill(
            bill = billEntity,
            participants = participantEntities,
            items = itemEntities,
            assignments = assignments,
            adjustments = adjustmentEntities
        )
    }

    suspend fun toggleParticipantPaid(participantId: String, isPaid: Boolean) {
        billDao.updateParticipantPaidStatus(participantId, isPaid)
    }

    suspend fun updateRoundUpFractions(billId: String, enabled: Boolean) {
        billDao.updateRoundUpFractions(billId, enabled)
    }

    suspend fun deleteBill(billId: String) {
        billDao.deleteBillById(billId)
    }

    private fun BillWithDetails.toDomain(): ParsedBill {
        val sortedParticipants = participants.sortedBy { it.sortOrder }.map { p ->
            Participant(
                id = p.id,
                name = p.name,
                isHost = p.isHost,
                declaredItemCount = p.declaredItemCount,
                isPaid = p.isPaid
            )
        }
        val sortedItems = items.sortedBy { it.item.sortOrder }.map { itemWithAssign ->
            val entity = itemWithAssign.item
            BillItem(
                id = entity.id,
                name = entity.name,
                modifiers = entity.modifiersSerialized
                    .split(MODIFIER_SEP)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() },
                quantity = entity.quantity,
                totalPrice = entity.totalPrice,
                assignedParticipantIds = itemWithAssign.assignments.map { it.participantId }
            )
        }
        val sortedAdjustments = adjustments.sortedBy { it.sortOrder }.map { adj ->
            val type = runCatching { AdjustmentType.valueOf(adj.type) }
                .getOrDefault(AdjustmentType.SERVICE_FEE)
            val strategy = runCatching { SplitStrategy.valueOf(adj.splitStrategy) }
                .getOrDefault(type.defaultSplitStrategy)
            BillAdjustment(
                id = adj.id,
                label = adj.label,
                amount = adj.amount,
                type = type,
                splitStrategy = strategy
            )
        }

        return ParsedBill(
            id = bill.id,
            merchantName = bill.merchantName,
            orderDateText = bill.orderDateText,
            orderCode = bill.orderCode,
            participants = sortedParticipants,
            items = sortedItems,
            adjustments = sortedAdjustments,
            ocrSubtotal = bill.ocrSubtotal,
            ocrGrandTotal = bill.ocrGrandTotal,
            roundingMode = runCatching { RoundingMode.valueOf(bill.roundingMode) }
                .getOrDefault(RoundingMode.EXACT),
            roundUpFractions = bill.roundUpFractions,
            createdAtEpochMs = bill.createdAtEpochMs
        )
    }

    companion object {
        private const val MODIFIER_SEP = "\u001F"
    }
}
