package dev.bplog.app.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Schema version 2. The schema JSON is exported to app/schemas/ and every version MUST ship
 * with a migration and a MigrationTest case (constitution Principle II).
 *
 * - v1: feature 001.
 * - v2: feature 002, `readings.systolic`/`diastolic` nullable and `readings.photoFileName`
 *   added. Room recreates the table and copies every row (research P5).
 */
@Database(
    entities = [ReadingEntity::class, ReminderEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class BpDatabase : RoomDatabase() {
    abstract fun readingDao(): ReadingDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        const val NAME = "bplog.db"

        fun build(context: Context): BpDatabase =
            Room.databaseBuilder(context.applicationContext, BpDatabase::class.java, NAME).build()
    }
}
