package com.splitgrab.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BillEntity::class,
        ParticipantEntity::class,
        BillItemEntity::class,
        ItemAssignmentCrossRef::class,
        AdjustmentEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class SplitGrabDatabase : RoomDatabase() {
    abstract fun billDao(): BillDao

    companion object {
        @Volatile
        private var INSTANCE: SplitGrabDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bills ADD COLUMN roundUpFractions INTEGER NOT NULL DEFAULT 1")
            }
        }

        fun getInstance(context: Context): SplitGrabDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SplitGrabDatabase::class.java,
                    "splitgrab.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
