package com.listamia.app.domain

import com.listamia.app.data.*
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class DiaryStatisticsTest {
    private val day = LocalDate.of(2026, 11, 28)
    private val now = day.atTime(12, 0)
    private fun task(id: String, date: LocalDate = day, category: TaskCategory = TaskCategory.WORK,
        status: TaskStatus = TaskStatus.PLANNED, rule: String = "NONE") = TaskEntity(
        id = id, dateEpochDay = date.toEpochDay(), title = id, category = category, status = status,
        createdAtEpochMillis = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        updatedAtEpochMillis = 1, repeatRule = rule
    )

    @Test fun countsByCategoryAndStatusWithoutPriorityDuplication() {
        val rows = listOf(task("done", status = TaskStatus.DONE).copy(priority = true),
            task("missed", category = TaskCategory.PERSONAL, status = TaskStatus.MISSED),
            task("planned"), task("late", status = TaskStatus.NOT_DONE))
        val s = DiaryStatistics.calculate(rows, now, day, StatisticsPeriod.DAY, ZoneOffset.UTC)
        assertEquals(StatusCounts(4, 1, 1, 1, 1), s.total)
        assertEquals(25, s.total.percent)
        assertEquals(3, s.work.total)
        assertEquals(1, s.personal.total)
        assertEquals(4, s.created)
    }

    @Test fun recurrenceCountsEachOccurrenceOnceAndSkipsCancelled() {
        val series = task("series", day.minusDays(2), rule = "DAILY")
        val done = Recurrence.instance(series, day.minusDays(1).toEpochDay()).copy(status = TaskStatus.DONE)
        val cancelled = Recurrence.instance(series, day.toEpochDay()).copy(cancelled = true)
        val s = DiaryStatistics.calculate(listOf(series, done, cancelled), now, day, StatisticsPeriod.WEEK, ZoneOffset.UTC)
        assertEquals(3, s.total.total) // Thu, Fri, Sun
        assertEquals(1, s.total.done)
        assertEquals(1, s.total.notDone)
        assertEquals(1, s.total.planned)
        assertEquals(1, s.created)
    }

    @Test fun calendarPeriodsAndEmptyResults() {
        assertEquals(LocalDate.of(2026, 11, 23) to LocalDate.of(2026, 11, 29), StatisticsPeriod.WEEK.range(day))
        assertEquals(LocalDate.of(2026, 11, 1) to LocalDate.of(2026, 11, 30), StatisticsPeriod.MONTH.range(day))
        assertEquals(0, DiaryStatistics.calculate(emptyList(), now, day, StatisticsPeriod.MONTH).total.percent)
    }
}
