package com.listamia.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.ColumnInfo
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "sync_journal_state")
data class SyncJournalState(@PrimaryKey val id: Int, val enabled: Boolean)

@Entity(tableName = "sync_task_changes", indices = [Index(value = ["taskId"], unique = true)])
data class SyncTaskChange(@PrimaryKey(autoGenerate = true) val sequence: Long, val taskId: String, val deleted: Boolean)

@Entity(tableName = "sync_task_peer")
data class SyncTaskPeer(
    @PrimaryKey val id: Int = 1,
    val epoch: String,
    val cursor: Long,
    val installation: String,
    @ColumnInfo(defaultValue = "0") val noteCursor: Long = 0,
    val catalogBase: String? = null,
)

@Entity(tableName = "sync_task_versions")
data class SyncTaskVersion(@PrimaryKey val taskId: String, val revision: Long)

@Entity(tableName = "sync_task_conflicts")
data class SyncTaskConflict(@PrimaryKey val taskId: String, val local: String?, val remote: String?, val revision: Long, val blocked: Boolean)

@Dao
interface SyncJournalDao {
    @Query("DELETE FROM sync_journal_state")
    suspend fun disable()

    @Query("DELETE FROM sync_task_changes")
    suspend fun clearTaskChanges()

    @Query("INSERT OR REPLACE INTO sync_journal_state VALUES(1,1)")
    suspend fun enable()

    @Query("INSERT INTO sync_task_changes(taskId,deleted) SELECT id,0 FROM tasks ORDER BY id")
    suspend fun seed()

    @Query("SELECT * FROM sync_task_peer WHERE id=1")
    suspend fun peer(): SyncTaskPeer?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePeer(peer: SyncTaskPeer)

    @Query("DELETE FROM sync_task_peer")
    suspend fun clearPeer()

    @Query("SELECT revision FROM sync_task_versions WHERE taskId=:id")
    suspend fun version(id: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveVersion(version: SyncTaskVersion)

    @Query("DELETE FROM sync_task_versions")
    suspend fun clearVersions()

    @Query("SELECT * FROM sync_task_changes WHERE taskId=:id")
    suspend fun pending(id: String): SyncTaskChange?

    @Query("SELECT * FROM sync_task_changes WHERE taskId NOT IN (SELECT taskId FROM sync_task_conflicts) ORDER BY sequence")
    suspend fun outbox(): List<SyncTaskChange>

    @Query("SELECT count(*) FROM sync_task_changes WHERE taskId NOT IN (SELECT taskId FROM sync_task_conflicts)")
    suspend fun pendingCount(): Int

    @Query("DELETE FROM sync_task_changes WHERE sequence=:sequence")
    suspend fun acknowledge(sequence: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveConflict(conflict: SyncTaskConflict)

    @Query("SELECT count(*) FROM sync_task_conflicts")
    suspend fun conflicts(): Int

    @Query("SELECT * FROM sync_task_conflicts WHERE taskId=:id")
    suspend fun conflict(id: String): SyncTaskConflict?

    @Query("""SELECT * FROM sync_task_conflicts
        WHERE revision < :revision OR (revision = :revision AND taskId > :taskId)
        ORDER BY revision DESC, taskId LIMIT 12""")
    suspend fun recentConflicts(revision: Long, taskId: String): List<SyncTaskConflict>

    @Query("DELETE FROM sync_task_conflicts WHERE taskId=:id")
    suspend fun clearConflict(id: String)

    @Query("DELETE FROM sync_task_conflicts")
    suspend fun clearConflicts()
}

internal fun installSyncTaskTriggers(database: SupportSQLiteDatabase) {
    for ((action, row, deleted) in listOf(Triple("INSERT", "NEW", 0), Triple("UPDATE", "NEW", 0), Triple("DELETE", "OLD", 1))) {
        database.execSQL("""CREATE TRIGGER IF NOT EXISTS sync_tasks_$action AFTER $action ON tasks
            WHEN EXISTS (SELECT 1 FROM sync_journal_state WHERE id=1 AND enabled=1)
            BEGIN
                DELETE FROM sync_task_changes WHERE taskId=$row.id;
                INSERT INTO sync_task_changes(taskId,deleted) VALUES($row.id,$deleted);
            END""")
    }
}
