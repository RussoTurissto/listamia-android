package com.listamia.app.sync

import androidx.room.withTransaction
import com.listamia.app.data.DailyNoteEntity
import com.listamia.app.data.ListamiaDatabase
import com.listamia.app.data.SyncNoteBaseline
import com.listamia.app.data.SyncTaskPeer
import com.listamia.app.data.dayAttachmentOwner
import java.io.IOException

internal data class NoteConflict(val baseline: SyncNoteBaseline, val android: String?, val androidHasAttachments: Boolean) {
    val day get() = baseline.day
    val windows get() = baseline.conflictContent
}

internal data class NoteSyncStatus(val conflicts: Int, val pending: Boolean)

internal class DiaryNoteSync(private val database: ListamiaDatabase) {
    private val peers = database.syncJournalDao()
    private val journal = database.syncNoteJournal()
    private val notes = database.dailyNoteDao()

    suspend fun synchronize(connection: NoteTransport, editorOpen: () -> Boolean): NoteSyncStatus? {
        val peer = peers.peer() ?: return null
        if (editorOpen()) return null
        val page = connection.pullNotes(peer.noteCursor)
        validate(peer, page)
        database.withTransaction {
            val current = currentPeer(peer) ?: return@withTransaction
            if (editorOpen()) return@withTransaction
            val revisions = page.changes.map { it.revision }
            if (revisions.zipWithNext().any { (first, second) -> first >= second } ||
                revisions.any { it <= current.noteCursor }) throw IOException("Некорректный порядок версий заметок.")
            page.changes.filter { it.day in -719162L..2932896L }.forEach { receive(it) }
            peers.savePeer(current.copy(noteCursor = revisions.lastOrNull() ?: current.noteCursor))
        }

        for (day in journal.pendingDays()) {
            if (editorOpen()) break
            val edit = database.withTransaction {
                if (editorOpen() || currentPeer(peer) == null) return@withTransaction null
                val baseline = journal.baseline(day)
                val text = content(day)
                if (baseline?.conflictRevision != null || text == baseline?.content || (text != null && text.length > 100_000)) null
                else NoteEdit(day, baseline?.revision ?: 0L, text)
            } ?: continue
            val reply = connection.pushNote(peer.epoch, edit)
            validate(peer, reply)
            if (reply.busy) break
            database.withTransaction {
                if (currentPeer(peer) != null) recordReply(edit, reply)
            }
        }
        return NoteSyncStatus(journal.conflictCount(), page.changes.size >= 12 || journal.pendingDays().isNotEmpty())
    }

    suspend fun conflicts(before: Long): List<NoteConflict> = database.withTransaction {
        journal.conflicts(before).map { conflict(it) }
    }

    suspend fun resolve(connection: NoteTransport, shown: NoteConflict, keep: DiaryConflictChoice): Boolean {
        val peer = peers.peer() ?: return false
        val lookup = connection.lookupNote(shown.day)
        validate(peer, lookup)
        val remote = lookup.changes.singleOrNull()?.takeIf { it.day == shown.day }
            ?: throw IOException("ПК не вернул текущую заметку.")
        val edit = database.withTransaction {
            if (currentPeer(peer) == null) return@withTransaction Resolution.Stale
            val baseline = journal.baseline(shown.day) ?: return@withTransaction Resolution.Stale
            if (conflict(baseline) != shown) return@withTransaction Resolution.Stale
            if (remote.revision != baseline.conflictRevision || remote.content != baseline.conflictContent ||
                remote.hasAttachments != baseline.conflictHasAttachments) {
                rememberConflict(baseline, remote)
                return@withTransaction Resolution.Stale
            }
            if (keep == DiaryConflictChoice.WINDOWS) {
                if (remote.content == null && shown.androidHasAttachments) {
                    throw IOException("Сначала перенесите или удалите вложения заметки на телефоне.")
                }
                writeLocal(remote)
                journal.save(remote.baseline())
                return@withTransaction Resolution.Local
            }
            if (shown.android == null && remote.hasAttachments) {
                throw IOException("Сначала перенесите или удалите вложения заметки на ПК.")
            }
            if (shown.android != null && shown.android.length > 100_000) {
                throw IOException("Заметка слишком длинная для обмена.")
            }
            Resolution.Remote(NoteEdit(shown.day, remote.revision, shown.android))
        }
        return when (edit) {
            Resolution.Stale -> false
            Resolution.Local -> true
            is Resolution.Remote -> {
                val reply = connection.pushNote(peer.epoch, edit.edit)
                validate(peer, reply)
                if (reply.busy) throw IOException("Завершите редактирование заметки на ПК.")
                database.withTransaction {
                    if (currentPeer(peer) == null) return@withTransaction false
                    recordReply(edit.edit, reply)
                    reply.accepted != null
                }
            }
        }
    }

    private sealed interface Resolution {
        data object Stale : Resolution
        data object Local : Resolution
        data class Remote(val edit: NoteEdit) : Resolution
    }

    private suspend fun receive(remote: NoteChange) {
        val baseline = journal.baseline(remote.day) ?: SyncNoteBaseline(remote.day, 0, null)
        if (remote.revision <= maxOf(baseline.revision, baseline.conflictRevision ?: 0)) return

        val local = content(remote.day)
        if (local == remote.content || (baseline.conflictRevision == null && baseline.content == remote.content)) {
            journal.save(remote.baseline())
        } else if (baseline.conflictRevision != null || local != baseline.content ||
            (remote.content == null && hasAttachments(remote.day))) {
            rememberConflict(baseline, remote)
        } else {
            writeLocal(remote)
            journal.save(remote.baseline())
        }
    }

    private suspend fun recordReply(edit: NoteEdit, reply: NoteReply) {
        val accepted = reply.accepted
        if (accepted != null && accepted.day == edit.day && accepted.content == edit.content) {
            journal.save(accepted.baseline())
            return
        }
        val remote = reply.conflict?.takeIf { it.day == edit.day }
            ?: throw IOException("ПК не подтвердил изменение заметки.")
        val baseline = journal.baseline(edit.day) ?: SyncNoteBaseline(edit.day, 0, null)
        if (content(edit.day) == remote.content ||
            (baseline.conflictRevision == null && remote.content == baseline.content &&
                !(remote.hasAttachments && edit.content == null))) {
            journal.save(remote.baseline())
        } else rememberConflict(baseline, remote)
    }

    private suspend fun rememberConflict(baseline: SyncNoteBaseline, remote: NoteChange) {
        journal.save(baseline.copy(conflictRevision = remote.revision, conflictContent = remote.content,
            conflictHasAttachments = remote.hasAttachments))
    }

    private suspend fun writeLocal(remote: NoteChange) {
        val text = remote.content
        if (text == null) notes.deleteByDay(remote.day)
        else notes.upsert(DailyNoteEntity(remote.day, text, System.currentTimeMillis()))
    }

    private fun NoteChange.baseline() = SyncNoteBaseline(day, revision, content)

    private suspend fun conflict(baseline: SyncNoteBaseline) =
        NoteConflict(baseline, content(baseline.day), hasAttachments(baseline.day))

    private suspend fun content(day: Long) = notes.find(day)?.content?.takeUnless(String::isEmpty)

    private suspend fun hasAttachments(day: Long) = database.attachmentDao().forOwner(dayAttachmentOwner(day)).isNotEmpty()

    private suspend fun currentPeer(peer: SyncTaskPeer): SyncTaskPeer? =
        peers.peer()?.takeIf { it.installation == peer.installation && it.epoch == peer.epoch }

    private fun validate(peer: SyncTaskPeer, reply: NoteReply) {
        if (reply.epoch != peer.epoch) throw IOException("Профиль на ПК изменился. Обмен заметками приостановлен.")
    }
}
