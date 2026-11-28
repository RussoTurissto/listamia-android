package com.listamia.app.domain

import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class RepeatRule(val label: String) {
    NONE("Без повторения"), DAILY("Ежедневно"), WEEKLY("Еженедельно"),
    MONTHLY("Ежемесячно"), YEARLY("Ежегодно")
}

object Recurrence {
    fun matches(series: TaskEntity, day: LocalDate): Boolean {
        val anchor = LocalDate.ofEpochDay(series.dateEpochDay)
        if (day < anchor || series.repeatInterval !in 1..999) return false
        if (series.repeatUntilDay?.let { day.toEpochDay() > it } == true) return false
        val interval = series.repeatInterval.toLong()
        val matching = when (series.repeatRule) {
            "DAILY" -> ChronoUnit.DAYS.between(anchor, day) % interval == 0L
            "WEEKLY" -> {
                val monday = anchor.minusDays((anchor.dayOfWeek.value - 1).toLong())
                val week = ChronoUnit.DAYS.between(monday, day) / 7
                week % interval == 0L && (series.repeatDays and (1 shl (day.dayOfWeek.value - 1))) != 0
            }
            "MONTHLY" -> ChronoUnit.MONTHS.between(YearMonth.from(anchor), YearMonth.from(day)) % interval == 0L &&
                day.dayOfMonth == minOf(anchor.dayOfMonth, day.lengthOfMonth())
            "YEARLY" -> (day.year - anchor.year).toLong() % interval == 0L && day.month == anchor.month &&
                day.dayOfMonth == minOf(anchor.dayOfMonth, day.lengthOfMonth())
            else -> false
        }
        if (!matching) return false
        val limit = series.repeatCount ?: return true
        val ordinal = when (series.repeatRule) {
            "DAILY" -> ChronoUnit.DAYS.between(anchor, day) / interval + 1
            "MONTHLY" -> ChronoUnit.MONTHS.between(YearMonth.from(anchor), YearMonth.from(day)) / interval + 1
            "YEARLY" -> (day.year - anchor.year).toLong() / interval + 1
            "WEEKLY" -> {
                val monday = anchor.minusDays((anchor.dayOfWeek.value - 1).toLong())
                val week = ChronoUnit.DAYS.between(monday, day) / 7
                val startIndex = anchor.dayOfWeek.value - 1
                val endIndex = day.dayOfWeek.value - 1
                val mask = series.repeatDays and 127
                fun count(from: Int, to: Int): Long =
                    (from..to).count { (mask and (1 shl it)) != 0 }.toLong()
                if (week == 0L) count(startIndex, endIndex)
                else count(startIndex, 6) + (week / interval - 1) * Integer.bitCount(mask) + count(0, endIndex)
            }
            else -> return false
        }
        return ordinal <= limit
    }

    fun occurrenceId(seriesId: String, day: Long) = "$seriesId:$day"

    fun instance(series: TaskEntity, day: Long): TaskEntity = series.copy(
        id = occurrenceId(series.id, day), dateEpochDay = day,
        repeatRule = "NONE", repeatInterval = 1, repeatDays = 0, repeatUntilDay = null, repeatCount = null,
        seriesId = series.id, occurrenceDay = day, status = TaskStatus.PLANNED
    )

    fun effectiveStatus(task: TaskEntity, now: LocalDateTime): TaskEntity {
        val today = now.toLocalDate().toEpochDay()
        val deadline = task.endMinute ?: task.startMinute
        val overdue = task.dateEpochDay < today || (task.dateEpochDay == today &&
            deadline != null && deadline < now.hour * 60 + now.minute)
        return if (task.status == TaskStatus.PLANNED && overdue) task.copy(status = TaskStatus.NOT_DONE) else task
    }

    fun tasksOn(rows: List<TaskEntity>, day: LocalDate, now: LocalDateTime): List<TaskEntity> {
        val epoch = day.toEpochDay()
        val exceptions = rows.filter { it.seriesId != null }.map { it.id }.toHashSet()
        val seriesIds = rows.filter { it.repeatRule != "NONE" }.map { it.id }.toHashSet()
        val direct = rows.filter { it.repeatRule == "NONE" && !it.cancelled && it.dateEpochDay == epoch &&
            (it.seriesId == null || it.seriesId in seriesIds) }
        val generated = rows.asSequence().filter { it.repeatRule != "NONE" && matches(it, day) }
            .map { instance(it, epoch) }.filter { it.id !in exceptions }.toList()
        return (direct + generated).map { effectiveStatus(it, now) }
    }

    fun overdue(rows: List<TaskEntity>, now: LocalDateTime): List<TaskEntity> {
        val today = now.toLocalDate().toEpochDay()
        val exceptions = rows.filter { it.seriesId != null }.map { it.id }.toHashSet()
        val seriesIds = rows.filter { it.repeatRule != "NONE" }.map { it.id }.toHashSet()
        val direct = rows.filter { it.repeatRule == "NONE" && !it.cancelled && it.dateEpochDay < today &&
            (it.seriesId == null || it.seriesId in seriesIds) }
        val generated = rows.filter { it.repeatRule != "NONE" }.flatMap { series ->
            (series.dateEpochDay until today).asSequence()
                .filter { matches(series, LocalDate.ofEpochDay(it)) }
                .map { instance(series, it) }.filter { it.id !in exceptions }.toList()
        }
        return (direct + generated).map { effectiveStatus(it, now) }
            .filter { it.status == TaskStatus.PLANNED || it.status == TaskStatus.NOT_DONE }
            .sortedByDescending { it.dateEpochDay }
    }
}
