package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [SolveRecord::class],
    version = 2,
    exportSchema = false,
)
abstract class RubikDatabase : RoomDatabase() {
    abstract fun solveDao(): SolveDao

    companion object {
        @Volatile
        private var INSTANCE: RubikDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE solves ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE solves ADD COLUMN solveNumber INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): RubikDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RubikDatabase::class.java,
                    "rubik_timer_pro.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
