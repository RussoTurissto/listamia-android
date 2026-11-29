package com.listamia.app.domain

import com.listamia.app.data.TaskCategory
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek
import kotlin.math.roundToInt

enum class StatisticsPeriod { DAY, WEEK, MONTH;
    fun range(day: LocalDate): Pair<LocalDate, LocalDate> = when(this) {
        DAY -> day to day
        WEEK -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) to
            day.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        MONTH -> day.withDayOfMonth(1) to day.withDayOfMonth(day.lengthOfMonth())
    }
}

data class StatusCounts(val total: Int, val done: Int, val notDone: Int, val missed: Int, val planned: Int) {
    val percent: Int get() = if (total == 0) 0 else (done * 100.0 / total).roundToInt()
    companion object {
        fun of(tasks: List<TaskEntity>) = StatusCounts(tasks.size,
            tasks.count { it.status == TaskStatus.DONE }, tasks.count { it.status == TaskStatus.NOT_DONE },
            tasks.count { it.status == TaskStatus.MISSED }, tasks.count { it.status == TaskStatus.PLANNED })
    }
}
data class DiarySummary(val total: StatusCounts, val work: StatusCounts, val personal: StatusCounts, val created: Int, val custom:Map<String,StatusCounts> = emptyMap())

object DiaryStatistics {
    fun calculate(rows: List<TaskEntity>, now: LocalDateTime, day: LocalDate,
        period: StatisticsPeriod, zone: ZoneId = ZoneId.systemDefault()): DiarySummary {
        val (from, to) = period.range(day)
        val tasks = (from.toEpochDay()..to.toEpochDay()).flatMap { Recurrence.tasksOn(rows, LocalDate.ofEpochDay(it), now) }.distinctBy{it.id}
        val created = rows.count {
            !it.cancelled && it.seriesId == null &&
                Instant.ofEpochMilli(it.createdAtEpochMillis).atZone(zone).toLocalDate() in from..to
        }
        return DiarySummary(StatusCounts.of(tasks), StatusCounts.of(tasks.filter { it.categoryKey()==TaskCategory.WORK.name }),
            StatusCounts.of(tasks.filter { it.categoryKey()==TaskCategory.PERSONAL.name }), created,
            tasks.filter{it.customCategoryId!=null}.groupBy{it.categoryKey()}.mapValues{StatusCounts.of(it.value)})
    }
}
