package com.listamia.app.sync

import androidx.room.withTransaction
import com.listamia.app.data.ListamiaDatabase
import com.listamia.app.data.SyncTaskConflict
import com.listamia.app.data.SyncTaskPeer
import com.listamia.app.data.SyncTaskVersion
import com.listamia.app.data.TaskEntity
import com.listamia.app.domain.TaskChecklist
import java.io.IOException
import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable internal data class DiarySyncChange(val id: String, val revision: Long, val task: TaskEntity?, val blocked: Boolean = false)
@Serializable internal data class DiarySyncEdit(val operation: String, val id: String, val base: Long, val task: TaskEntity?)
@Serializable internal data class DiarySyncResponse(
    val epoch: String, val changes: List<DiarySyncChange> = emptyList(), val revision: Long? = null,
    val conflict: DiarySyncChange? = null,
)

internal data class DiarySyncStatus(val conflicts: Int, val pending: Int)
internal enum class DiaryConflictChoice { WINDOWS, ANDROID }
internal data class DiaryConflictView(val entry: SyncTaskConflict, val android: TaskEntity?, val windows: TaskEntity?, val canResolve: Boolean)

internal class DiaryTaskSync(private val database: ListamiaDatabase, private val onTasksChanged: () -> Unit) {
    private val journal = database.syncJournalDao()
    private val tasks = database.taskDao()

    suspend fun enable(connection: LanPairing) {
        val server = connection.pullDiary(0)
        if (server.epoch.isBlank()) throw IOException("Включите обмен задачами в Листамии на ПК.")
        database.withTransaction {
            val known = journal.peer()
            if (known != null) {
                checkEpoch(known, server)
            } else {
                journal.clearTaskChanges()
                journal.seed()
                journal.enable()
                journal.savePeer(SyncTaskPeer(epoch = server.epoch, cursor = 0, installation = UUID.randomUUID().toString()))
            }
        }
    }

    suspend fun synchronize(connection: LanPairing, editorOpen: () -> Boolean): DiarySyncStatus? {
        val peer = journal.peer() ?: return null
        if (editorOpen()) return null
        var sent = 0
        for (row in journal.outbox()) {
            if (editorOpen() || sent >= 12) break
            val edit = database.withTransaction {
                if (!sameProfile(peer) || journal.pending(row.taskId)?.sequence != row.sequence) return@withTransaction null
                val task = if (row.deleted) null else tasks.findById(row.taskId) ?: return@withTransaction null
                if (protected(row.taskId, task, deleting = task == null)) return@withTransaction null
                DiarySyncEdit("${peer.installation}:${row.sequence}", row.taskId, journal.version(row.taskId) ?: 0, task)
            } ?: continue
            val result = connection.pushDiary(peer.epoch, edit)
            checkEpoch(peer, result)
            database.withTransaction {
                if (!sameProfile(peer)) return@withTransaction
                val conflict = result.conflict
                val revision = result.revision
                if (conflict != null) saveConflict(conflict)
                else if (revision != null) {
                    journal.saveVersion(SyncTaskVersion(row.taskId, revision))
                    journal.acknowledge(row.sequence)
                } else throw IOException("ПК не подтвердил сохранение задачи.")
            }
            sent++
        }

        if (!editorOpen()) {
            val page = connection.pullDiary(peer.cursor)
            checkEpoch(peer, page)
            val changed = database.withTransaction {
                if (!sameProfile(peer) || editorOpen()) return@withTransaction false
                journal.disable()
                try {
                    var appliedAny = false
                    for (change in page.changes) if (apply(change)) appliedAny = true
                    journal.savePeer(peer.copy(cursor = page.changes.lastOrNull()?.revision ?: peer.cursor))
                    appliedAny
                } finally {
                    journal.enable()
                }
            }
            if (changed) onTasksChanged()
        }
        return DiarySyncStatus(journal.conflicts(), journal.outbox().size)
    }

    suspend fun conflictViews(after: SyncTaskConflict? = null): List<DiaryConflictView> = database.withTransaction {
        journal.recentConflicts(after?.revision ?: Long.MAX_VALUE, after?.taskId.orEmpty()).map { entry ->
            val local = entry.local?.let { Json.decodeFromString<TaskEntity>(it) }
            val remote = entry.remote?.let { Json.decodeFromString<TaskEntity>(it) }
            val supported = !entry.blocked && (remote == null || (portable(remote, entry.taskId) && categoryAvailable(remote))) &&
                !protected(entry.taskId, tasks.findById(entry.taskId), deleting = remote == null)
            DiaryConflictView(entry, local, remote, supported)
        }
    }

    suspend fun resolve(connection: LanPairing, shown: DiaryConflictView, choice: DiaryConflictChoice): Boolean {
        if (!shown.canResolve) throw IOException("В задаче есть данные, обмен которых ещё не подключён.")
        val entry = shown.entry
        val peer = journal.peer() ?: throw IOException("Сначала подключите обмен с ПК.")
        val local = database.withTransaction {
            val current = tasks.findById(entry.taskId)
            if (!sameProfile(peer) || journal.conflict(entry.taskId) != entry) return@withTransaction null
            if (protected(entry.taskId, current, deleting = choice == DiaryConflictChoice.WINDOWS && shown.windows == null) || entry.blocked) {
                throw IOException("В задаче есть данные, обмен которых ещё не подключён.")
            }
            if (current != shown.android) {
                journal.saveConflict(entry.copy(local = current?.let { Json.encodeToString(it) }))
                return@withTransaction null
            }
            LocalConflictChoice(current, journal.pending(entry.taskId)?.sequence)
        } ?: return false

        val chosen = if (choice == DiaryConflictChoice.ANDROID) {
            val edit = DiarySyncEdit(conflictOperation(peer.installation, entry), entry.taskId, entry.revision, local.task)
            val response = connection.pushDiary(peer.epoch, edit)
            checkEpoch(peer, response)
            if (response.conflict != null) {
                refreshConflict(peer, entry, response.conflict)
                return false
            }
            val revision = response.revision ?: throw IOException("ПК не подтвердил выбор версии.")
            DiarySyncChange(entry.taskId, revision, local.task)
        } else {
            val response = connection.lookupDiary(entry.taskId)
            checkEpoch(peer, response)
            val current = response.changes.singleOrNull()?.takeIf { it.id == entry.taskId }
                ?: throw IOException("ПК не прислал версию задачи.")
            if (current.revision != entry.revision || current.task != shown.windows || current.blocked) {
                refreshConflict(peer, entry, current)
                return false
            }
            current
        }

        var changed = false
        val resolved = database.withTransaction {
            if (!sameProfile(peer) || journal.conflict(entry.taskId) != entry) return@withTransaction false
            val latest = tasks.findById(entry.taskId)
            if (latest != local.task || journal.pending(entry.taskId)?.sequence != local.sequence ||
                protected(entry.taskId, latest, deleting = chosen.task == null)) {
                saveConflict(chosen)
                return@withTransaction false
            }
            changed = chosen.task != latest
            if (changed) {
                journal.disable()
                try {
                    if (chosen.task == null) tasks.deleteById(entry.taskId) else tasks.upsert(chosen.task)
                } finally {
                    journal.enable()
                }
            }
            journal.saveVersion(SyncTaskVersion(entry.taskId, chosen.revision))
            local.sequence?.let { journal.acknowledge(it) }
            journal.clearConflict(entry.taskId)
            true
        }
        if (changed) onTasksChanged()
        return resolved
    }

    private data class LocalConflictChoice(val task: TaskEntity?, val sequence: Long?)

    private suspend fun refreshConflict(peer: SyncTaskPeer, expected: SyncTaskConflict, current: DiarySyncChange) {
        database.withTransaction {
            if (sameProfile(peer) && journal.conflict(expected.taskId) == expected) saveConflict(current)
        }
    }

    private suspend fun apply(change: DiarySyncChange): Boolean {
        if (change.revision <= (journal.version(change.id) ?: 0L)) return false
        val local = tasks.findById(change.id)
        val pending = journal.pending(change.id)
        val alreadyConflicted = journal.conflict(change.id) != null
        if (change.blocked && local == null && pending == null) return false
        if (alreadyConflicted && !change.blocked && local == change.task && !protected(change.id, local)) {
            journal.saveVersion(SyncTaskVersion(change.id, change.revision))
            pending?.let { journal.acknowledge(it.sequence) }
            journal.clearConflict(change.id)
            return false
        }
        if (change.blocked || pending != null || alreadyConflicted || protected(change.id, local, deleting = change.task == null) ||
            (change.task != null && (!portable(change.task, change.id) || !categoryAvailable(change.task)))) {
            saveConflict(change)
            return false
        }
        val changed = change.task != local
        if (changed) {
            if (change.task == null) tasks.deleteById(change.id) else tasks.upsert(change.task)
        }
        journal.saveVersion(SyncTaskVersion(change.id, change.revision))
        return changed
    }

    private suspend fun saveConflict(change: DiarySyncChange) {
        journal.saveConflict(SyncTaskConflict(change.id, tasks.findById(change.id)?.let { Json.encodeToString(it) },
            change.task?.let { Json.encodeToString(it) }, change.revision, change.blocked))
    }

    private suspend fun protected(id: String, task: TaskEntity?, deleting: Boolean = false): Boolean =
        (task != null && (!portable(task, id) || !categoryAvailable(task))) ||
            (deleting && database.attachmentDao().forOwner("task:$id").isNotEmpty())

    private suspend fun categoryAvailable(task: TaskEntity): Boolean =
        task.customCategoryId?.let { id -> database.categoryDao().all().any { it.id == id } } ?: true

    private suspend fun sameProfile(expected: SyncTaskPeer): Boolean = journal.peer()?.installation == expected.installation

    private fun checkEpoch(peer: SyncTaskPeer, response: DiarySyncResponse) {
        if (response.epoch != peer.epoch) throw IOException("Профиль на ПК изменился. Обмен задачами приостановлен до сверки данных.")
    }

    private fun portable(task: TaskEntity, id: String): Boolean = task.id == id && id.length in 1..100 &&
        task.title.isNotBlank() && task.title.length <= 500 && task.description.length <= 100_000 &&
        task.durationDays in 0..366 && task.seriesId == null && task.occurrenceDay == null &&
        task.repeatRule == "NONE" && !task.cancelled &&
        TaskChecklist.valid(task.checklistData) && runCatching {
            LocalDate.ofEpochDay(task.dateEpochDay).year in 1..9999 && LocalDate.ofEpochDay(task.endDay()).year in 1..9999
        }.getOrDefault(false)
}
