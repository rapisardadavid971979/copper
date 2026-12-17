package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        IdentityEntity::class,
        BlockEntity::class,
        PendingRecordEntity::class,
        PeerEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class CopperDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        @Volatile
        private var instance: CopperDatabase? = null

        fun getInstance(context: Context): CopperDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    CopperDatabase::class.java,
                    "copper_chain.db",
                ).build().also { instance = it }
            }
        }
    }
}
