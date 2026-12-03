package com.listamia.app.sync

import androidx.room.withTransaction
import com.listamia.app.backup.BackupEngine
import com.listamia.app.data.AttachmentEntity
import com.listamia.app.data.ListamiaDatabase
import com.listamia.app.data.SyncAttachmentState
import com.listamia.app.data.SyncTaskPeer
import java.io.File
import java.io.EOFException
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

internal data class AttachmentNameConflict(val id: String, val local: String, val remote: String)

internal sealed interface AttachmentDeletionReview {
    val id: String
    val name: String

    data class Phone(val file: AttachmentEntity) : AttachmentDeletionReview {
        override val id get() = file.id
        override val name get() = file.name
    }

    data class Pc(val file: SharedAttachment) : AttachmentDeletionReview {
        override val id get() = file.id
        override val name get() = file.name
    }
}

private const val CHECK_PHONE_REMOVAL = "phone"

internal enum class AttachmentNameMerge { AGREED, APPLY_PC, APPLY_PHONE, CONFLICT }

internal fun mergeAttachmentName(base: String?, local: String, remote: String): AttachmentNameMerge = when {
    local == remote -> AttachmentNameMerge.AGREED
    base == local -> AttachmentNameMerge.APPLY_PC
    base == remote -> AttachmentNameMerge.APPLY_PHONE
    else -> AttachmentNameMerge.CONFLICT
}

internal class DiaryAttachmentSync(private val database: ListamiaDatabase, private val directory: File) {
    private val peers = database.syncJournalDao()
    private val attachments = database.attachmentDao()
    private val journal = database.syncAttachmentJournal()
    private var cursor = ""
    private var deletionCursor = ""
    private var installation: String? = null

    suspend fun synchronize(connection: LanPairing, editorOpen: () -> Boolean): String? {
        val peer = peers.peer() ?: return null
        if (editorOpen()) return null
        if (installation != peer.installation) {
            installation = peer.installation
            cursor = ""
            deletionCursor = ""
        }
        val page = connection.listAttachments(peer.epoch, cursor)
        if (page.epoch != peer.epoch) return null
        if (page.entries.size > 32 || page.entries.map { it.id }.let { ids ->
                ids != ids.distinct().sorted() || ids.any { it <= cursor || !validAttachmentId(it) }
            }) throw IOException("Некорректный список вложений.")
        if (page.entries.isEmpty()) cursor = ""
        for (incoming in page.entries) {
            if (editorOpen()) break
            if (validSharedAttachment(incoming)) {
                if (receive(connection, peer, incoming, editorOpen)) {
                    cursor = incoming.id
                    break
                }
                if (!editorOpen()) reconcileName(connection, peer, incoming)
            }
            cursor = incoming.id
        }
        for (item in journal.pending()) {
            if (editorOpen()) break
            when (send(connection, peer, item)) {
                "stored", "known", "retired" -> break
                "conflict" -> return "Найдено вложение с разным содержимым. Обе копии сохранены."
            }
        }
        if (!editorOpen()) scanPcDeletions(connection, peer, editorOpen)
        return ""
    }

    suspend fun firstDeletionReview(): AttachmentDeletionReview? = database.withTransaction {
        val state = journal.firstDeletionReview() ?: return@withTransaction null
        deletionReview(state, attachments.find(state.id))
    }

    suspend fun reviewDeletion(connection: LanPairing, shown: AttachmentDeletionReview, keep: Boolean): Boolean =
        BackupEngine.storageLock.withLock {
            val peer = peers.peer() ?: return@withLock false
            val state = journal.state(shown.id) ?: return@withLock false
            if (deletionReview(state, attachments.find(shown.id)) != shown) return@withLock false
            if (keep) {
                journal.save(state.copy(deletionReview = null, deletionReviewed = true))
                return@withLock true
            }
            when (shown) {
                is AttachmentDeletionReview.Pc -> {
                    if (connection.deleteReviewedAttachment(peer.epoch, shown.file).status != "deleted" || !samePeer(peer)) {
                        return@withLock false
                    }
                    journal.save(state.copy(deletionReview = null, deletionReviewed = true))
                }
                is AttachmentDeletionReview.Phone -> {
                    val removed = connection.attachmentDeletions(peer.epoch, listOf(shown.id))
                    if (removed.epoch != peer.epoch || removed.retired != listOf(shown.id) || !samePeer(peer)) {
                        return@withLock false
                    }
                    withContext(NonCancellable) {
                        database.withTransaction {
                            attachments.delete(shown.id)
                            journal.save(state.copy(retired = true, remoteName = null, deletionReview = null, deletionReviewed = true))
                        }
                        File(directory, shown.id).delete()
                    }
                }
            }
            true
        }

    private fun deletionReview(state: SyncAttachmentState, local: AttachmentEntity?): AttachmentDeletionReview? {
        val review = state.deletionReview ?: return null
        if (state.deletionReviewed) return null
        if (review == CHECK_PHONE_REMOVAL) return local?.let { AttachmentDeletionReview.Phone(it) }
        return if (local == null && state.retired) AttachmentDeletionReview.Pc(Json.decodeFromString<SharedAttachment>(review)) else null
    }

    private suspend fun scanPcDeletions(connection: LanPairing, peer: SyncTaskPeer, editorOpen: () -> Boolean) {
        val ids = journal.copiesToCheck(deletionCursor).filter(::validAttachmentId)
        if (ids.isEmpty()) {
            deletionCursor = ""
            return
        }
        // An older PC can keep exchanging file contents and names.
        val removed = try { connection.attachmentDeletions(peer.epoch, ids) } catch (_: EOFException) { return }
        if (removed.epoch != peer.epoch || removed.retired.any { it !in ids }) return
        BackupEngine.storageLock.withLock {
            if (editorOpen() || !samePeer(peer)) return
            database.withTransaction {
                for (id in removed.retired) {
                    val state = journal.state(id) ?: continue
                    if (!state.retired && !state.deletionReviewed && attachments.find(id) != null) {
                        journal.save(state.copy(remoteName = null, deletionReview = CHECK_PHONE_REMOVAL))
                    }
                }
            }
            deletionCursor = ids.last()
        }
    }

    suspend fun firstRenameConflict(): AttachmentNameConflict? = database.withTransaction {
        val conflict = journal.firstRenameConflict() ?: return@withTransaction null
        val local = attachments.find(conflict.id)?.name ?: return@withTransaction null
        val remote = conflict.remoteName ?: return@withTransaction null
        AttachmentNameConflict(conflict.id, local, remote)
    }

    suspend fun resolveName(connection: LanPairing, shown: AttachmentNameConflict, keepPhone: Boolean): Boolean =
        BackupEngine.storageLock.withLock {
            val peer = peers.peer() ?: return@withLock false
            val state = journal.state(shown.id) ?: return@withLock false
            if (state.retired || state.remoteName != shown.remote || attachments.find(shown.id)?.name != shown.local) {
                return@withLock false
            }
            val chosen = if (keepPhone) shown.local else shown.remote
            val result = connection.renameAttachment(peer.epoch, AttachmentRename(shown.id, shown.remote, chosen))
            if (result.status !in listOf("known", "renamed") || !samePeer(peer)) return@withLock false
            database.withTransaction {
                if (!keepPhone) attachments.rename(shown.id, chosen)
                journal.save(state.copy(syncedName = chosen, remoteName = null))
            }
            true
        }

    private suspend fun reconcileName(connection: LanPairing, peer: SyncTaskPeer, incoming: SharedAttachment) =
        BackupEngine.storageLock.withLock {
            val state = journal.state(incoming.id) ?: return@withLock
            if (!samePeer(peer)) return@withLock
            if (state.retired) {
                if (!state.deletionReviewed && attachments.find(incoming.id) == null) {
                    val review = Json.encodeToString(incoming)
                    if (review != state.deletionReview) journal.save(state.copy(deletionReview = review))
                }
                return@withLock
            }
            val local = attachments.find(incoming.id) ?: return@withLock
            if (local.owner != incoming.owner || local.bytes != incoming.bytes) return@withLock
            val merge = mergeAttachmentName(state.syncedName, local.name, incoming.name)
            when (merge) {
                AttachmentNameMerge.AGREED -> if (state.syncedName != local.name || state.remoteName != null) {
                    journal.save(state.copy(syncedName = local.name, remoteName = null))
                }
                AttachmentNameMerge.APPLY_PC -> database.withTransaction {
                    attachments.rename(incoming.id, incoming.name)
                    journal.save(state.copy(syncedName = incoming.name, remoteName = null))
                }
                AttachmentNameMerge.APPLY_PHONE -> {
                    val result = connection.renameAttachment(peer.epoch, AttachmentRename(incoming.id, incoming.name, local.name))
                    if (result.status in listOf("known", "renamed") && samePeer(peer)) {
                        journal.save(state.copy(syncedName = local.name, remoteName = null))
                    }
                }
                AttachmentNameMerge.CONFLICT -> if (state.remoteName != incoming.name) {
                    journal.save(state.copy(remoteName = incoming.name))
                }
            }
        }

    private suspend fun receive(
        connection: LanPairing, peer: SyncTaskPeer, advertised: SharedAttachment, editorOpen: () -> Boolean,
    ): Boolean = BackupEngine.storageLock.withLock {
        if (editorOpen() || !samePeer(peer) || journal.state(advertised.id)?.retired == true ||
            attachments.find(advertised.id) != null || !ownerAvailable(advertised.owner)) return@withLock false
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Не удалось открыть хранилище вложений.")
        val target = File(directory, advertised.id)
        if (target.exists()) return@withLock false
        val temporary = File.createTempFile(".listamia-sync-", ".part", directory)
        var moved = false
        var committed = false
        try {
            val packet = connection.retrieveAttachment(peer.epoch, advertised.id, temporary) ?: return@withLock false
            val file = packet.metadata
            if (file != advertised || editorOpen()) return@withLock false
            withContext(NonCancellable) {
                committed = database.withTransaction {
                    if (!samePeer(peer) || journal.state(file.id)?.retired == true ||
                        attachments.find(file.id) != null || !ownerAvailable(file.owner)) return@withTransaction false
                    Files.move(temporary.toPath(), target.toPath())
                    moved = true
                    attachments.insert(AttachmentEntity(file.id, file.owner, file.name, file.mime, file.bytes, file.addedAt))
                    journal.acknowledge(SyncAttachmentState(file.id, retired = false, syncedName = file.name))
                    true
                }
            }
            committed
        } finally {
            temporary.delete()
            if (moved && !committed) target.delete()
        }
    }

    private suspend fun send(connection: LanPairing, peer: SyncTaskPeer, item: AttachmentEntity): String =
        BackupEngine.storageLock.withLock {
            val shared = SharedAttachment(item.id, item.owner, item.name, item.mime, item.bytes, item.addedAt)
            if (!validSharedAttachment(shared) || !samePeer(peer) || attachments.find(item.id) != item ||
                journal.state(item.id) != null) return@withLock "skip"
            val file = File(directory, item.id)
            if (!file.isFile || file.length() != item.bytes) return@withLock "skip"
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val reply = connection.offerAttachment(peer.epoch, AttachmentPacket(shared, digest.digest().shaHex()), file).status
            if (reply in listOf("stored", "known", "retired") && samePeer(peer)) {
                journal.acknowledge(SyncAttachmentState(item.id, retired = reply == "retired",
                    syncedName = item.name.takeIf { reply == "stored" }))
            }
            reply
        }

    private suspend fun samePeer(peer: SyncTaskPeer): Boolean =
        peers.peer()?.let { it.installation == peer.installation && it.epoch == peer.epoch } == true

    private suspend fun ownerAvailable(owner: String): Boolean =
        !owner.startsWith("task:") || database.taskDao().findById(owner.removePrefix("task:")) != null
}
