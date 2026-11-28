package dev.bplog.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Schema version 1. The schema JSON is exported to app/schemas/ and every future version
 * MUST ship with a migration and a MigrationTest case (constitution Principle II).
 */
@Database(
    entities = [ReadingEntity::class, ReminderEntity::class],
    version = 1,
    exportSchema = true,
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
