package com.example.roadsignai

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DetectionEntity::class, DetectionFeedbackEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun detectionDao(): DetectionDao
    abstract fun feedbackDao(): DetectionFeedbackDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `detection_feedback` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `classId` INTEGER NOT NULL,
                        `score` REAL NOT NULL,
                        `isCorrect` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE `detection_feedback_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `classId` INTEGER NOT NULL,
                        `score` REAL NOT NULL,
                        `isCorrect` INTEGER NOT NULL,
                        `correctedClassId` INTEGER NOT NULL,
                        `imagePath` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `detection_feedback_new`
                        (`id`, `classId`, `score`, `isCorrect`, `correctedClassId`, `imagePath`, `timestamp`)
                    SELECT `id`, `classId`, `score`, `isCorrect`, `classId`, '', `timestamp`
                    FROM `detection_feedback`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `detection_feedback`")
                db.execSQL("ALTER TABLE `detection_feedback_new` RENAME TO `detection_feedback`")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "roadsign_database"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}