package com.listamia.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyNoteDao {
    @Query("SELECT * FROM daily_notes WHERE date_epoch_day=:day")
    suspend fun find(day: Long): DailyNoteEntity?

    @Query("SELECT * FROM daily_notes")
    suspend fun all(): List<DailyNoteEntity>
    @Query("DELETE FROM daily_notes")
    suspend fun deleteAll()

    @Query("SELECT * FROM daily_notes ORDER BY date_epoch_day DESC")
    fun observeAll(): Flow<List<DailyNoteEntity>>

    @Query("DELETE FROM daily_notes WHERE date_epoch_day = :dateEpochDay")
    suspend fun deleteByDay(dateEpochDay: Long)

    @Query("SELECT * FROM daily_notes WHERE date_epoch_day = :dateEpochDay LIMIT 1")
    fun observeByDay(dateEpochDay: Long): Flow<DailyNoteEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: DailyNoteEntity)
}
