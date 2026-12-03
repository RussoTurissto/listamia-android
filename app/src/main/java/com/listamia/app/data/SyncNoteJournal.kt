package com.listamia.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(tableName = "sync_note_baselines")
data class SyncNoteBaseline(
    @PrimaryKey val day: Long,
    val revision: Long,
    val content: String?,
    val conflictRevision: Long? = null,
    val conflictContent: String? = null,
    val conflictHasAttachments: Boolean = false,
)

@Dao
interface SyncNoteJournal {
    @Query("SELECT * FROM sync_note_baselines WHERE day=:day")
    suspend fun baseline(day: Long): SyncNoteBaseline?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(baseline: SyncNoteBaseline)

    @Query("""SELECT d.day FROM
        (SELECT date_epoch_day AS day FROM daily_notes UNION SELECT day FROM sync_note_baselines) d
        LEFT JOIN daily_notes n ON n.date_epoch_day=d.day
        LEFT JOIN sync_note_baselines b ON b.day=d.day
        WHERE b.conflictRevision IS NULL AND NULLIF(n.content,'') IS NOT b.content
        AND d.day BETWEEN -719162 AND 2932896 AND length(COALESCE(n.content,''))<=100000
        ORDER BY d.day LIMIT 12""")
    suspend fun pendingDays(): List<Long>

    @Query("SELECT * FROM sync_note_baselines WHERE conflictRevision IS NOT NULL AND day<:before ORDER BY day DESC LIMIT 12")
    suspend fun conflicts(before: Long): List<SyncNoteBaseline>

    @Query("SELECT count(*) FROM sync_note_baselines WHERE conflictRevision IS NOT NULL")
    suspend fun conflictCount(): Int

    @Query("DELETE FROM sync_note_baselines")
    suspend fun clear()
}
