package dev.bplog.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReadingDao {

    /** Inserts a new reading (id 0) and returns its generated id. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(reading: ReadingEntity): Long

    /** Inserts many readings in one transaction (debug sample data, performance tests). */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(readings: List<ReadingEntity>)

    /** Re-inserts a reading with its original id (undo after delete, research R11). */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWithId(reading: ReadingEntity)

    @Update
    suspend fun update(reading: ReadingEntity): Int

    @Delete
    suspend fun delete(reading: ReadingEntity): Int

    @Query("SELECT * FROM readings WHERE id = :id")
    suspend fun getById(id: Long): ReadingEntity?

    /** Newest first; ties broken by id so later entries come first (data-model "Ordering"). */
    @Query("SELECT * FROM readings ORDER BY measuredAt DESC, id DESC")
    fun observeAll(): Flow<List<ReadingEntity>>

    @Query("SELECT * FROM readings WHERE measuredAt >= :fromMillis ORDER BY measuredAt DESC, id DESC")
    fun observeSince(fromMillis: Long): Flow<List<ReadingEntity>>

    /** Oldest first, both ends inclusive. */
    @Query(
        "SELECT * FROM readings WHERE measuredAt BETWEEN :fromMillis AND :toMillis " +
            "ORDER BY measuredAt ASC, id ASC",
    )
    suspend fun getBetween(fromMillis: Long, toMillis: Long): List<ReadingEntity>

    /** File names of every stored photo (orphan sweep, 002 research P9). */
    @Query("SELECT photoFileName FROM readings WHERE photoFileName IS NOT NULL")
    suspend fun photoFileNames(): List<String>

    /** Every reading, oldest first (backup snapshot, 003 research B4). */
    @Query("SELECT * FROM readings ORDER BY measuredAt ASC, id ASC")
    suspend fun getAll(): List<ReadingEntity>

    @Query("SELECT COUNT(*) FROM readings")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM readings WHERE photoFileName IS NOT NULL")
    suspend fun countWithPhoto(): Int

    @Query("DELETE FROM readings")
    suspend fun deleteAll()
}
