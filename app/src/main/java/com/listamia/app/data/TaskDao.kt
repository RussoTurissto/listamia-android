package com.listamia.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE date_epoch_day = :dateEpochDay")
    fun observeByDay(dateEpochDay: Long): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): TaskEntity?

    @Query("SELECT * FROM tasks WHERE date_epoch_day < :today AND status IN ('PLANNED', 'NOT_DONE') ORDER BY date_epoch_day DESC, priority DESC, startMinute ASC")
    fun observeOverdue(today: Long): Flow<List<TaskEntity>>

    @Query("UPDATE tasks SET status = 'NOT_DONE', updatedAtEpochMillis = :timestamp WHERE status = 'PLANNED' AND (date_epoch_day < :today OR (date_epoch_day = :today AND ((endMinute IS NOT NULL AND endMinute < :minuteOfDay) OR (endMinute IS NULL AND startMinute IS NOT NULL AND startMinute < :minuteOfDay))))")
    suspend fun markOverdue(today: Long, minuteOfDay: Int, timestamp: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: String)
}
