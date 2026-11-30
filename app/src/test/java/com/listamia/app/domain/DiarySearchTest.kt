package com.listamia.app.domain

import com.listamia.app.data.*
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class DiarySearchTest {
    private val today = LocalDate.parse("2026-11-27")
    private val now = today.atTime(12, 0)
    private fun task(id: String, title: String, day: LocalDate = today, rule: String = "NONE",
        category: TaskCategory = TaskCategory.WORK, priority: Boolean = false) =
        TaskEntity(id, day.toEpochDay(), title, category, priority = priority,
            description = "Документы", createdAtEpochMillis = 1, updatedAtEpochMillis = 1, repeatRule = rule)

    @Test fun textAndNotesSearchIsCaseInsensitive() {
        val rows = listOf(task("1", "Покупки"), task("2", "Дело"))
        val notes = listOf(DailyNoteEntity(today.toEpochDay(), "Новые документы", 1))
        assertEquals(3, DiarySearch.find(rows, notes, now, DiaryFilter("ДОКУМЕНТЫ")).hits.size)
        assertEquals(1, DiarySearch.find(rows, notes, now, DiaryFilter("покупки")).hits.size)
        assertEquals(2, DiarySearch.find(rows, notes, now, DiaryFilter("документы", category = TaskCategory.WORK)).hits.size)
    }

    @Test fun wordsMayMatchDifferentFieldsAndInAnyOrder() {
        val rows=listOf(task("1","Покупки"),task("2","Дело"))
        val notes=listOf(DailyNoteEntity(today.toEpochDay(),"Новые документы",1))
        assertEquals(1,DiarySearch.find(rows,notes,now,DiaryFilter("ДОКУМЕНТЫ   покупки")).hits.size)
        assertEquals(1,DiarySearch.find(rows,notes,now,DiaryFilter("документы новые")).hits.size)
        assertTrue(DiarySearch.find(rows,notes,now,DiaryFilter("покупки отсутствует")).hits.isEmpty())
    }
    @Test fun datePriorityAndStatusFilters() {
        val rows = listOf(task("1", "А", priority = true), task("2", "Б", today.minusDays(1)).copy(status = TaskStatus.DONE))
        assertEquals(1, DiarySearch.find(rows, emptyList(), now, DiaryFilter(priority = true, from = today, to = today)).hits.size)
        assertEquals(1, DiarySearch.find(rows, emptyList(), now, DiaryFilter(status = TaskStatus.DONE)).hits.size)
        assertTrue(DiarySearch.find(rows, emptyList(), now, DiaryFilter(from = today.plusDays(1), to = today)).hits.isEmpty())
    }

    @Test fun recurringSearchRespectsExceptionsAndDateRange() {
        val series = task("s", "Повтор", today.minusDays(3), "DAILY")
        val removed = Recurrence.instance(series, today.toEpochDay()).copy(cancelled = true)
        val moved = Recurrence.instance(series, today.minusDays(1).toEpochDay()).copy(dateEpochDay = today.plusDays(2).toEpochDay())
        val result = DiarySearch.find(listOf(series, removed, moved), emptyList(), now,
            DiaryFilter("повтор", today.minusDays(1), today.plusDays(1)))
        assertEquals(listOf(today.plusDays(1).toEpochDay()), result.hits.map { it.day })
        val all = DiarySearch.find(listOf(series), emptyList(), now, DiaryFilter("повтор"))
        assertEquals(2, all.hits.size)
    }

    @Test fun monthlyEndOfMonthSearch() {
        val series = task("s", "Повтор", LocalDate.parse("2024-01-31"), "MONTHLY")
        val result = DiarySearch.find(listOf(series), emptyList(), now,
            DiaryFilter(from = LocalDate.parse("2024-02-01"), to = LocalDate.parse("2024-03-31")))
        assertEquals(listOf(LocalDate.parse("2024-03-31").toEpochDay(), LocalDate.parse("2024-02-29").toEpochDay()), result.hits.map { it.day })
    }
}
