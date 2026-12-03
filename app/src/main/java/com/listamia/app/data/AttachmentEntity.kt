package com.listamia.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "attachments", indices = [Index(value = ["owner"])])
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val owner: String,
    val name: String,
    val mime: String,
    val bytes: Long,
    val addedAt: Long,
)

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments WHERE id=:id")
    suspend fun find(id: String): AttachmentEntity?

    @Query("SELECT * FROM attachments")
    suspend fun all(): List<AttachmentEntity>
    @Query("SELECT * FROM attachments WHERE owner NOT LIKE 'draft:%'")
    suspend fun forBackup(): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE owner LIKE 'draft:%' AND owner != :active AND addedAt < :cutoff")
    suspend fun abandoned(active: String, cutoff: Long): List<AttachmentEntity>

    @Query("DELETE FROM attachments")
    suspend fun deleteAll()

    @Query("SELECT * FROM attachments ORDER BY addedAt, id")
    fun observeAll(): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE owner = :owner")
    suspend fun forOwner(owner: String): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE owner = :owner OR substr(owner, 1, length(:owner) + 1) = :owner || ':'")
    suspend fun forSeries(owner: String): List<AttachmentEntity>

    @Query("UPDATE attachments SET owner = :destination WHERE owner = :source")
    suspend fun moveOwner(source: String, destination: String)

    @Insert
    suspend fun insert(item: AttachmentEntity)

    @Query("UPDATE attachments SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("DELETE FROM attachments WHERE id = :id")
    suspend fun delete(id: String)
}

fun taskAttachmentOwner(id: String) = "task:" + id
fun dayAttachmentOwner(day: Long) = "day:" + day
