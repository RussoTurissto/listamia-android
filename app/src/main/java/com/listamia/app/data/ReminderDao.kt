package com.listamia.app.data

import androidx.room.*

@Entity(tableName="reminder_records")
data class ReminderRecord(@PrimaryKey val key: String, val triggerAt: Long, val delivered: Boolean)

@Entity(tableName="snoozed_reminders")
data class SnoozedReminder(@PrimaryKey val taskId: String, val day: Long, val triggerAt: Long, val signature: String)

@Dao
interface ReminderDao {
    @Query("DELETE FROM reminder_records")
    suspend fun clearAllRecords()
    @Query("DELETE FROM snoozed_reminders")
    suspend fun clearAllSnoozes()

    @Query("SELECT * FROM reminder_records")
    suspend fun records(): List<ReminderRecord>
    @Insert(onConflict=OnConflictStrategy.REPLACE)
    suspend fun save(records: List<ReminderRecord>)
    @Query("DELETE FROM reminder_records WHERE delivered = 0")
    suspend fun clearPending()
    @Query("DELETE FROM reminder_records WHERE delivered = 1 AND triggerAt < :before")
    suspend fun purge(before: Long)
    @Query("SELECT * FROM snoozed_reminders")
    suspend fun snoozes(): List<SnoozedReminder>
    @Insert(onConflict=OnConflictStrategy.REPLACE)
    suspend fun snooze(item: SnoozedReminder)
    @Query("DELETE FROM snoozed_reminders WHERE taskId = :id")
    suspend fun cancelSnooze(id: String)
}
