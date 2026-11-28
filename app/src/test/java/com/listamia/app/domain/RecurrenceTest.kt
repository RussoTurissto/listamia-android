package com.listamia.app.domain

import com.listamia.app.data.TaskCategory
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class RecurrenceTest {
    private fun series(date: String, rule: String, interval: Int = 1, days: Int = 0) =
        TaskEntity("series", LocalDate.parse(date).toEpochDay(), "Задача", TaskCategory.WORK,
            createdAtEpochMillis = 1, updatedAtEpochMillis = 1,
            repeatRule = rule, repeatInterval = interval, repeatDays = days)

    @Test fun shortMonthAndLeapYear() {
        val monthly = series("2024-01-31", "MONTHLY")
        assertTrue(Recurrence.matches(monthly, LocalDate.parse("2024-02-29")))
        assertTrue(Recurrence.matches(monthly, LocalDate.parse("2024-03-31")))
        assertFalse(Recurrence.matches(monthly, LocalDate.parse("2024-03-29")))
        val yearly = series("2024-02-29", "YEARLY")
        assertTrue(Recurrence.matches(yearly, LocalDate.parse("2025-02-28")))
        assertTrue(Recurrence.matches(yearly, LocalDate.parse("2028-02-29")))
    }

    @Test fun intervalAndWeekdays() {
        val weekly = series("2026-11-25", "WEEKLY", 2, 1 or 4)
        assertFalse(Recurrence.matches(weekly, LocalDate.parse("2026-11-23")))
        assertTrue(Recurrence.matches(weekly, LocalDate.parse("2026-11-25")))
        assertFalse(Recurrence.matches(weekly, LocalDate.parse("2026-12-02")))
        assertTrue(Recurrence.matches(weekly, LocalDate.parse("2026-12-07")))
        val daily = series("2026-11-25", "DAILY", 2)
        assertTrue(Recurrence.matches(daily, LocalDate.parse("2026-11-27")))
        assertFalse(Recurrence.matches(daily, LocalDate.parse("2026-11-26")))
    }

    @Test fun endDateInclusiveAndCountAcrossIntervals() {
        val day = LocalDate.parse("2026-11-25")
        val daily = series("2026-11-25", "DAILY", 2).copy(repeatUntilDay = day.plusDays(4).toEpochDay())
        assertTrue(Recurrence.matches(daily, day.plusDays(4)))
        assertFalse(Recurrence.matches(daily, day.plusDays(6)))
        val weekly = series("2026-11-25", "WEEKLY", 2, 1 or 4).copy(repeatCount = 3)
        assertTrue(Recurrence.matches(weekly, day))
        assertTrue(Recurrence.matches(weekly, LocalDate.parse("2026-12-07")))
        assertTrue(Recurrence.matches(weekly, LocalDate.parse("2026-12-09")))
        assertFalse(Recurrence.matches(weekly, LocalDate.parse("2026-12-21")))
        val monthly = series("2024-01-31", "MONTHLY").copy(repeatCount = 2)
        assertTrue(Recurrence.matches(monthly, LocalDate.parse("2024-02-29")))
        assertFalse(Recurrence.matches(monthly, LocalDate.parse("2024-03-31")))
        val yearly = series("2024-02-29", "YEARLY", 2).copy(repeatCount = 2)
        assertTrue(Recurrence.matches(yearly, LocalDate.parse("2026-02-28")))
        assertFalse(Recurrence.matches(yearly, LocalDate.parse("2028-02-29")))
        val cancelled = Recurrence.instance(weekly, day.toEpochDay()).copy(cancelled = true)
        assertTrue(Recurrence.tasksOn(listOf(weekly, cancelled), day, day.atStartOfDay()).isEmpty())
        assertFalse(Recurrence.matches(weekly, LocalDate.parse("2026-12-21")))
    }

    @Test fun exceptionsAndStatusAreIndependent() {
        val template = series("2026-11-25", "DAILY")
        val day = LocalDate.parse("2026-11-27")
        val now = LocalDateTime.parse("2026-11-27T12:00")
        val item = Recurrence.tasksOn(listOf(template), day, now).single()
        val done = item.copy(status = TaskStatus.DONE)
        assertEquals(listOf(done), Recurrence.tasksOn(listOf(template, done), day, now))
        assertTrue(Recurrence.tasksOn(listOf(template, item.copy(cancelled = true)), day, now).isEmpty())
        assertEquals(TaskStatus.PLANNED, Recurrence.tasksOn(listOf(template, done), day.plusDays(1), now).single().status)
        val moved = item.copy(dateEpochDay = day.plusDays(1).toEpochDay())
        assertTrue(Recurrence.tasksOn(listOf(template, moved), day, now).isEmpty())
        assertEquals(2, Recurrence.tasksOn(listOf(template, moved), day.plusDays(1), now).map { it.id }.distinct().size)
    }
    @Test fun customMonthlyRulesMatchPreviewAndFiniteSeries() {
        val anchor = LocalDate.parse("2026-01-27")
        val rules = listOf("MONTHLY_DAY" to 15, "MONTHLY_LAST" to 0, "MONTHLY_WEEKDAY" to 32)
        for ((rule, days) in rules) {
            val pattern = series(anchor.toString(), rule, 2, days).copy(repeatCount = 5)
            val dates = Recurrence.nextDates(rule, 2, days, anchor, count = 5)
            org.junit.Assert.assertEquals(5, dates.size)
            val actual = (0L..500L).map { anchor.plusDays(it) }.filter { Recurrence.matches(pattern, it) }
            org.junit.Assert.assertEquals(dates, actual)
        }
        org.junit.Assert.assertEquals(listOf("2026-02-28", "2026-03-31"),
            Recurrence.nextDates("MONTHLY_LAST", 1, 0, LocalDate.parse("2026-02-01"), count=2).map { it.toString() })
        org.junit.Assert.assertEquals(listOf("2026-02-15"),
            Recurrence.nextDates("MONTHLY_DAY", 1, 15, anchor, count=1).map { it.toString() })
        org.junit.Assert.assertTrue(Recurrence.nextDates("MONTHLY_DAY", 1, 15, anchor,
            untilDay=anchor.plusDays(1).toEpochDay()).isEmpty())
    }

    @Test fun customPreviewHandlesLongIntervalsAndLeapYears() {
        val anchor = LocalDate.parse("2024-02-29")
        org.junit.Assert.assertEquals(listOf("2024-02-29", "2026-02-28", "2028-02-29"),
            Recurrence.nextDates("YEARLY", 2, 0, anchor, count=3).map { it.toString() })
        org.junit.Assert.assertEquals(listOf(anchor, anchor.plusYears(999)),
            Recurrence.nextDates("YEARLY", 999, 0, anchor, count=2))
        val mask = 1 or 16
        val weekly = series(anchor.toString(), "WEEKLY", 2, mask).copy(repeatCount=5)
        val dates = Recurrence.nextDates("WEEKLY",2,mask,anchor,count=5)
        org.junit.Assert.assertEquals(dates,(0L..100L).map { anchor.plusDays(it) }.filter { Recurrence.matches(weekly,it) })
    }

    @Test fun customRulesAppearInSearchWithoutExceedingCount() {
        val anchor = LocalDate.parse("2026-01-27")
        val pattern = series(anchor.toString(),"MONTHLY_DAY",1,15).copy(repeatCount=2)
        val result = DiarySearch.find(listOf(pattern), emptyList(), anchor.atStartOfDay(),
            DiaryFilter(from=anchor,to=anchor.plusYears(1)))
        org.junit.Assert.assertEquals(listOf("2026-03-15","2026-02-15"),
            result.hits.map { LocalDate.ofEpochDay(it.day).toString() })
    }

}
