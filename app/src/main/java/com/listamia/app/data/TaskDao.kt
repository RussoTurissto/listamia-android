package com.listamia.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("DELETE FROM tasks")
    suspend fun deleteAll()

    @Query("SELECT * FROM tasks")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks")
    suspend fun all(): List<TaskEntity>

    @Query("DELETE FROM tasks WHERE seriesId = :id OR id = :id")
    suspend fun deleteSeries(id: String)

    @Query("SELECT * FROM tasks WHERE date_epoch_day <= :dateEpochDay AND date_epoch_day + durationDays >= :dateEpochDay AND repeatRule = 'NONE' AND cancelled = 0")
    fun observeByDay(dateEpochDay: Long): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): TaskEntity?

    @Query("SELECT * FROM tasks WHERE repeatRule = 'NONE' AND cancelled = 0 AND date_epoch_day + durationDays < :today AND status IN ('PLANNED', 'NOT_DONE') ORDER BY date_epoch_day DESC, priority DESC, startMinute ASC")
    fun observeOverdue(today: Long): Flow<List<TaskEntity>>

    @Query("UPDATE tasks SET status = 'NOT_DONE', updatedAtEpochMillis = :timestamp WHERE repeatRule = 'NONE' AND cancelled = 0 AND status = 'PLANNED' AND (date_epoch_day + durationDays < :today OR (date_epoch_day + durationDays = :today AND ((endMinute IS NOT NULL AND endMinute < :minuteOfDay) OR (durationDays = 0 AND endMinute IS NULL AND startMinute IS NOT NULL AND startMinute < :minuteOfDay))))")
    suspend fun markOverdue(today: Long, minuteOfDay: Int, timestamp: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: String)
}
