package com.splitgrab.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface BillDao {

    @Transaction
    @Query("SELECT * FROM bills ORDER BY createdAtEpochMs DESC")
    fun observeAllBills(): Flow<List<BillWithDetails>>

    @Transaction
    @Query("SELECT * FROM bills WHERE id = :billId")
    fun observeBillById(billId: String): Flow<BillWithDetails?>

    @Transaction
    @Query("SELECT * FROM bills WHERE id = :billId")
    suspend fun getBillById(billId: String): BillWithDetails?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBill(bill: BillEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertParticipants(participants: List<ParticipantEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<BillItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssignments(assignments: List<ItemAssignmentCrossRef>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAdjustments(adjustments: List<AdjustmentEntity>)

    @Query("DELETE FROM participants WHERE billId = :billId")
    suspend fun deleteParticipantsByBillId(billId: String)

    @Query("DELETE FROM bill_items WHERE billId = :billId")
    suspend fun deleteItemsByBillId(billId: String)

    @Query("DELETE FROM adjustments WHERE billId = :billId")
    suspend fun deleteAdjustmentsByBillId(billId: String)

    @Query("DELETE FROM bills WHERE id = :billId")
    suspend fun deleteBillById(billId: String)

    @Query("UPDATE participants SET isPaid = :isPaid WHERE id = :participantId")
    suspend fun updateParticipantPaidStatus(participantId: String, isPaid: Boolean)

    @Query("UPDATE bills SET roundUpFractions = :enabled WHERE id = :billId")
    suspend fun updateRoundUpFractions(billId: String, enabled: Boolean)

    @Transaction
    suspend fun saveFullBill(
        bill: BillEntity,
        participants: List<ParticipantEntity>,
        items: List<BillItemEntity>,
        assignments: List<ItemAssignmentCrossRef>,
        adjustments: List<AdjustmentEntity>
    ) {
        upsertBill(bill)
        deleteItemsByBillId(bill.id)
        deleteParticipantsByBillId(bill.id)
        deleteAdjustmentsByBillId(bill.id)

        insertParticipants(participants)
        insertItems(items)
        insertAssignments(assignments)
        insertAdjustments(adjustments)
    }
}
