package com.venky.reminder.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
    /** Upcoming first; reminders with nothing left to fire go last. */
    @Query("SELECT * FROM reminders ORDER BY trigger_at IS NULL, trigger_at")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getById(id: Long): ReminderEntity?

    /** Reminders with an alarm that should be pending: a next occurrence or a snooze. */
    @Query("SELECT * FROM reminders WHERE enabled = 1 AND (trigger_at IS NOT NULL OR snooze_until IS NOT NULL)")
    suspend fun getScheduled(): List<ReminderEntity>

    @Query("SELECT * FROM reminders ORDER BY created_at")
    suspend fun getAll(): List<ReminderEntity>

    @Insert
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Delete
    suspend fun delete(reminder: ReminderEntity)
}
