package com.listamia.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.listamia.app.data.AttachmentEntity
import com.listamia.app.data.DailyNoteEntity
import com.listamia.app.data.ListamiaDatabase
import com.listamia.app.data.SyncTaskPeer
import com.listamia.app.data.dayAttachmentOwner
import com.listamia.app.sync.DiaryConflictChoice
import com.listamia.app.sync.DiaryNoteSync
import com.listamia.app.sync.NoteChange
import com.listamia.app.sync.NoteEdit
import com.listamia.app.sync.NoteReply
import com.listamia.app.sync.NoteTransport
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DiaryNoteSyncTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(), ListamiaDatabase::class.java,
    ).build()
    private val transport = PcNotes()
    private val sync = DiaryNoteSync(database)
    private val day = 20_999L

    @After fun close() { database.close() }

    @Test fun offlineConflictKeepsBothVersionsAndRefusesAnOutdatedChoice() = runBlocking {
        database.syncJournalDao().savePeer(SyncTaskPeer(epoch = transport.epoch, cursor = 17, installation = "phone"))
        transport.put(day, "Исходная запись")
        sync.synchronize(transport) { false }
        assertEquals("Исходная запись", database.dailyNoteDao().find(day)?.content)
        assertEquals(17L, database.syncJournalDao().peer()?.cursor)
        database.dailyNoteDao().upsert(DailyNoteEntity(day, "Редакция телефона", 2))
        transport.put(day, "Редакция ПК")
        assertNull(sync.synchronize(transport) { true })
        assertEquals(1, sync.synchronize(transport) { false }?.conflicts)
        val first = sync.conflicts(Long.MAX_VALUE).single()
        assertEquals("Редакция телефона", first.android)
        assertEquals("Редакция ПК", first.windows)

        transport.put(day, "Более новая редакция ПК")
        assertFalse(sync.resolve(transport, first, DiaryConflictChoice.ANDROID))
        val latest = sync.conflicts(Long.MAX_VALUE).single()
        assertEquals("Более новая редакция ПК", latest.windows)
        assertTrue(sync.resolve(transport, latest, DiaryConflictChoice.ANDROID))
        assertEquals("Редакция телефона", transport.lookupNote(day).changes.single().content)
        assertEquals(0, sync.synchronize(transport) { false }?.conflicts)
    }

    @Test fun remoteDeletionLeavesLocalTextAndAttachmentUntilResolved() = runBlocking {
        database.syncJournalDao().savePeer(SyncTaskPeer(epoch = transport.epoch, cursor = 0, installation = "phone"))
        transport.put(day, "Запись")
        sync.synchronize(transport) { false }
        val owner = dayAttachmentOwner(day)
        database.attachmentDao().insert(AttachmentEntity("file", owner, "Фото.jpg", "image/jpeg", 12, 1))
        transport.put(day, null)
        assertEquals(1, sync.synchronize(transport) { false }?.conflicts)
        val conflict = sync.conflicts(Long.MAX_VALUE).single()
        val error = runCatching { sync.resolve(transport, conflict, DiaryConflictChoice.WINDOWS) }.exceptionOrNull()
        assertTrue(error is IOException)
        assertEquals("Запись", database.dailyNoteDao().find(day)?.content)
        assertEquals("file", database.attachmentDao().forOwner(owner).single().id)
        assertTrue(sync.resolve(transport, conflict, DiaryConflictChoice.ANDROID))
        assertEquals("Запись", transport.lookupNote(day).changes.single().content)
    }

    private class PcNotes : NoteTransport {
        val epoch = "pc-profile"
        private var sequence = 0L
        private val notes = mutableMapOf<Long, NoteChange>()
        fun put(day: Long, content: String?): NoteChange = NoteChange(day, ++sequence, content).also { notes[day] = it }
        override fun pullNotes(after: Long) =
            NoteReply(epoch, notes.values.filter { it.revision > after }.sortedBy { it.revision }.take(12))
        override fun lookupNote(day: Long) = NoteReply(epoch, listOf(notes[day] ?: NoteChange(day, 0, null)))
        override fun pushNote(epoch: String, edit: NoteEdit): NoteReply {
            if (epoch != this.epoch) return NoteReply(this.epoch)
            val before = lookupNote(edit.day).changes.single()
            return when {
                before.content == edit.content -> NoteReply(epoch, accepted = before)
                before.revision != edit.base -> NoteReply(epoch, conflict = before)
                else -> NoteReply(epoch, accepted = put(edit.day, edit.content))
            }
        }
    }
}
