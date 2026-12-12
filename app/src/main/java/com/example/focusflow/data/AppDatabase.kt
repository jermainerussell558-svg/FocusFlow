package com.example.focusflow.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// version 6: tasks.archived (the Archive)
@Database(
    entities = [Task::class, FocusSession::class, TaskLabel::class],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun labelDao(): LabelDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN completedAt INTEGER")
            }
        }

        // Your existing tasks are KEPT. Old priorities become labels:
        // High -> "Urgent", Low -> "Low", Medium -> no label.
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN labels TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tasks ADD COLUMN cloudId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tasks ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tasks ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE tasks SET cloudId = lower(hex(randomblob(16))), updatedAt = createdAt")
                db.execSQL("UPDATE tasks SET labels = CASE priority WHEN 2 THEN 'Urgent' WHEN 0 THEN 'Low' ELSE '' END")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS labels (name TEXT NOT NULL, color INTEGER NOT NULL, " +
                    "weight INTEGER NOT NULL, updatedAt INTEGER NOT NULL, deleted INTEGER NOT NULL, " +
                    "PRIMARY KEY(name))"
                )
                seedLabels(db)
            }
        }

        // Adds the column that holds a task's steps. Existing tasks simply have no steps.
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN subtasks TEXT NOT NULL DEFAULT ''")
            }
        }

        // Adds the Archive flag. Existing tasks are simply not archived.
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
            }
        }

        // The labels every user starts with. They can add or delete their own.
        private fun seedLabels(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()
            listOf(
                Triple("Urgent", 0xFFD93025, 3),
                Triple("Important", 0xFFE8710A, 2),
                Triple("Study", 0xFF1A73E8, 1),
                Triple("Personal", 0xFF188038, 1),
                Triple("Low", 0xFF5F6368, 0)
            ).forEach { (name, color, weight) ->
                db.execSQL(
                    "INSERT OR IGNORE INTO labels (name, color, weight, updatedAt, deleted) " +
                    "VALUES ('$name', $color, $weight, $now, 0)"
                )
            }
        }

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "focusflow.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) { seedLabels(db) }
                    })
                    .fallbackToDestructiveMigration()   // safety net for very old versions only
                    .build().also { instance = it }
            }
    }
}
