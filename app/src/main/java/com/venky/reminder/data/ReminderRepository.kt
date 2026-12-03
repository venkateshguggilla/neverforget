package com.venky.reminder.data

import com.venky.reminder.model.ReminderType
import kotlinx.coroutines.flow.Flow
import java.time.ZonedDateTime

class ReminderRepository(private val dao: ReminderDao) {
    val reminders: Flow<List<ReminderEntity>> = dao.observeAll()

    suspend fun getById(id: Long): ReminderEntity? = dao.getById(id)

    suspend fun getAll(): List<ReminderEntity> = dao.getAll()

    suspend fun getScheduled(): List<ReminderEntity> = dao.getScheduled()

    /** Inserts [reminder] and returns it with its new id. */
    suspend fun add(reminder: ReminderEntity): ReminderEntity = reminder.copy(id = dao.insert(reminder))

    /** Saves a Simple-tab reminder. */
    suspend fun addOneTime(title: String, triggerAt: ZonedDateTime): ReminderEntity =
        add(
            ReminderEntity(
                title = title.trim(),
                type = ReminderType.ONE_TIME,
                triggerAt = triggerAt.toInstant().toEpochMilli(),
            )
        )

    suspend fun update(reminder: ReminderEntity) = dao.update(reminder)

    suspend fun delete(reminder: ReminderEntity) = dao.delete(reminder)
}
