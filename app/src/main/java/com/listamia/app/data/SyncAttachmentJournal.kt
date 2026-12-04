package com.listamia.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.ColumnInfo
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "sync_attachment_state")
data class SyncAttachmentState(
    @PrimaryKey val id: String,
    val retired: Boolean,
    val syncedName: String? = null,
    val remoteName: String? = null,
    val deletionReview: String? = null,
    @ColumnInfo(defaultValue = "0") val deletionReviewed: Boolean = false,
)

@Dao
interface SyncAttachmentJournal {
    @Query("SELECT * FROM sync_attachment_state WHERE id=:id")
    suspend fun state(id: String): SyncAttachmentState?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun acknowledge(state: SyncAttachmentState)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(state: SyncAttachmentState)

    @Query("SELECT * FROM sync_attachment_state WHERE retired=0 AND remoteName IS NOT NULL ORDER BY id LIMIT 1")
    suspend fun firstRenameConflict(): SyncAttachmentState?

    @Query("SELECT * FROM sync_attachment_state WHERE deletionReview IS NOT NULL AND deletionReviewed=0 ORDER BY id LIMIT 1")
    suspend fun firstDeletionReview(): SyncAttachmentState?

    @Query("""SELECT s.id FROM sync_attachment_state s INNER JOIN attachments a ON s.id=a.id
        WHERE s.id>:after AND s.retired=0 AND s.deletionReviewed=0 AND s.deletionReview IS NULL
        ORDER BY s.id LIMIT 32""")
    suspend fun copiesToCheck(after: String): List<String>

    @Query("""SELECT a.* FROM attachments a LEFT JOIN sync_attachment_state s ON s.id=a.id
        WHERE s.id IS NULL AND (a.owner LIKE 'day:%' OR EXISTS (
            SELECT 1 FROM tasks t WHERE 'task:'||t.id=a.owner AND t.repeatRule='NONE'
                AND t.seriesId IS NULL AND t.cancelled=0
        )) ORDER BY a.id LIMIT 12""")
    suspend fun pending(): List<AttachmentEntity>

    @Query("DELETE FROM sync_attachment_state")
    suspend fun clear()
}

internal fun installSyncAttachmentTrigger(db: SupportSQLiteDatabase) {
    db.execSQL("""CREATE TRIGGER IF NOT EXISTS sync_attachment_deleted AFTER DELETE ON attachments
        WHEN EXISTS (SELECT 1 FROM sync_journal_state WHERE id=1 AND enabled=1)
        BEGIN
            DELETE FROM sync_attachment_state WHERE id=OLD.id;
            INSERT INTO sync_attachment_state(id,retired) VALUES(OLD.id,1);
        END""")
}
