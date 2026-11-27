package com.listamia.app.domain

import com.listamia.app.data.TaskCategory
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskDraftTest {
    @Test
    fun savingNewTaskCreatesStableIdentifierAndTimestamps() {
        val draft = TaskDraft(null, "  Список покупок  ", TaskCategory.PERSONAL, 20_000, false, null, null, "")
        val entity = draft.toEntity(null, 500L)
        assertTrue(entity.id.isNotBlank())
        assertEquals("Список покупок", entity.title)
        assertEquals(500L, entity.createdAtEpochMillis)
        assertEquals(500L, entity.updatedAtEpochMillis)
    }

    @Test
    fun editingPreservesStatusAndCreationTime() {
        val original = TaskEntity("id", 20_000, "Старое", TaskCategory.WORK,
            status = TaskStatus.DONE, createdAtEpochMillis = 10, updatedAtEpochMillis = 15)
        val changed = TaskDraft.from(original).copy(title = "Новое", priority = true)
            .toEntity(original, 100L)
        assertEquals(original.id, changed.id)
        assertEquals(TaskStatus.DONE, changed.status)
        assertEquals(10L, changed.createdAtEpochMillis)
        assertEquals(100L, changed.updatedAtEpochMillis)
        assertTrue(changed.priority)
        assertNotEquals(original.title, changed.title)
    }
}
