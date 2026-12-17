package com.splitgrab.app.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "bills")
data class BillEntity(
    @PrimaryKey val id: String,
    val merchantName: String,
    val orderDateText: String,
    val orderCode: String?,
    val ocrSubtotal: Long?,
    val ocrGrandTotal: Long?,
    val roundingMode: String,
    val roundUpFractions: Boolean = true,
    val createdAtEpochMs: Long
)

@Entity(
    tableName = "participants",
    foreignKeys = [
        ForeignKey(
            entity = BillEntity::class,
            parentColumns = ["id"],
            childColumns = ["billId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("billId")]
)
data class ParticipantEntity(
    @PrimaryKey val id: String,
    val billId: String,
    val name: String,
    val isHost: Boolean,
    val declaredItemCount: Int?,
    val isPaid: Boolean,
    val sortOrder: Int
)

@Entity(
    tableName = "bill_items",
    foreignKeys = [
        ForeignKey(
            entity = BillEntity::class,
            parentColumns = ["id"],
            childColumns = ["billId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("billId")]
)
data class BillItemEntity(
    @PrimaryKey val id: String,
    val billId: String,
    val name: String,
    val modifiersSerialized: String,
    val quantity: Int,
    val totalPrice: Long,
    val sortOrder: Int
)

@Entity(
    tableName = "item_assignments",
    primaryKeys = ["itemId", "participantId"],
    foreignKeys = [
        ForeignKey(
            entity = BillItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ParticipantEntity::class,
            parentColumns = ["id"],
            childColumns = ["participantId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("itemId"), Index("participantId")]
)
data class ItemAssignmentCrossRef(
    val itemId: String,
    val participantId: String
)

@Entity(
    tableName = "adjustments",
    foreignKeys = [
        ForeignKey(
            entity = BillEntity::class,
            parentColumns = ["id"],
            childColumns = ["billId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("billId")]
)
data class AdjustmentEntity(
    @PrimaryKey val id: String,
    val billId: String,
    val label: String,
    val amount: Long,
    val type: String,
    val splitStrategy: String,
    val sortOrder: Int
)

data class BillItemWithAssignments(
    @Embedded val item: BillItemEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "itemId"
    )
    val assignments: List<ItemAssignmentCrossRef>
)

data class BillWithDetails(
    @Embedded val bill: BillEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "billId"
    )
    val participants: List<ParticipantEntity>,
    @Relation(
        entity = BillItemEntity::class,
        parentColumn = "id",
        entityColumn = "billId"
    )
    val items: List<BillItemWithAssignments>,
    @Relation(
        parentColumn = "id",
        entityColumn = "billId"
    )
    val adjustments: List<AdjustmentEntity>
)
