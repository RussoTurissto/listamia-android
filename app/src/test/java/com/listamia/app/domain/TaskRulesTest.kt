package com.listamia.app.domain

import com.listamia.app.data.TaskCategory
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskRulesTest {
    private fun task(
        id: String,
        category: TaskCategory = TaskCategory.WORK,
        priority: Boolean = false,
        status: TaskStatus = TaskStatus.PLANNED,
        minute: Int? = null,
    ): TaskEntity = TaskEntity(
        id = id,
        dateEpochDay = 20_000,
        title = id,
        category = category,
        priority = priority,
        status = status,
        startMinute = minute,
        createdAtEpochMillis = 1,
        updatedAtEpochMillis = 1,
    )

    @Test
    fun priorityTaskDoesNotDuplicateInOriginalCategory() {
        val tasks = listOf(task("important", priority = true), task("ordinary"))
        assertEquals(listOf("important"), TaskRules.forSection(tasks, DaySection.PRIORITY).map { it.id })
        assertEquals(listOf("ordinary"), TaskRules.forSection(tasks, DaySection.WORK).map { it.id })
    }

    @Test
    fun workAndPersonalAreDistinct() {
        val tasks = listOf(task("work"), task("home", category = TaskCategory.PERSONAL))
        assertEquals(listOf("work"), TaskRules.forSection(tasks, DaySection.WORK).map { it.id })
        assertEquals(listOf("home"), TaskRules.forSection(tasks, DaySection.PERSONAL).map { it.id })
    }

    @Test
    fun statusThenTimeDetermineOrdering() {
        val tasks = listOf(
            task("done", status = TaskStatus.DONE, minute = 10),
            task("untimed"),
            task("late", minute = 1000),
            task("missed", status = TaskStatus.MISSED),
            task("early", minute = 540),
            task("not-done", status = TaskStatus.NOT_DONE, minute = 700),
        )
        assertEquals(
            listOf("early", "not-done", "late", "untimed", "missed", "done"),
            TaskRules.forSection(tasks, DaySection.WORK).map { it.id },
        )
    }
}
