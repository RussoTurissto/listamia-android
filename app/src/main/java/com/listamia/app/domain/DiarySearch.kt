package com.listamia.app.domain

import com.listamia.app.data.DailyNoteEntity
import com.listamia.app.data.TaskCategory
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class DiaryFilter(
    val query: String = "",
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val category: TaskCategory? = null,
    val priority: Boolean? = null,
    val status: TaskStatus? = null,
    val customCategoryId:String?=null,
)

sealed interface DiaryHit {
    val day: Long
    data class Task(val item: TaskEntity) : DiaryHit { override val day = item.dateEpochDay }
    data class Note(val item: DailyNoteEntity) : DiaryHit { override val day = item.dateEpochDay }
}

data class DiaryResults(val hits: List<DiaryHit>, val limited: Boolean)

object DiarySearch {
    // Generate dates by recurrence periods, not by iterating every calendar day.
    private fun occurrences(series: TaskEntity, from: LocalDate, to: LocalDate): Sequence<LocalDate> = sequence {
        val anchor = LocalDate.ofEpochDay(series.dateEpochDay)
        val start = maxOf(anchor, from)
        if (start > to || !Recurrence.validPattern(series.repeatRule, series.repeatInterval, series.repeatDays)) return@sequence
        val interval = series.repeatInterval.toLong()
        when (series.repeatRule) {
            "DAILY" -> {
                val days = ChronoUnit.DAYS.between(anchor, start)
                var d = anchor.plusDays(((days + interval - 1) / interval) * interval)
                while (d <= to) { yield(d); d = d.plusDays(interval) }
            }
            "WEEKLY" -> {
                val monday = anchor.minusDays((anchor.dayOfWeek.value - 1).toLong())
                var week = monday.plusWeeks((ChronoUnit.WEEKS.between(monday, start) / interval) * interval)
                while (week <= to) {
                    for (i in 0..6) {
                        val d = week.plusDays(i.toLong())
                        if (d in start..to && (series.repeatDays and (1 shl i)) != 0) yield(d)
                    }
                    week = week.plusWeeks(interval)
                }
            }
            in Recurrence.monthlyRules -> {
                val month = YearMonth.from(anchor)
                var m = month.plusMonths((ChronoUnit.MONTHS.between(month, YearMonth.from(start)) / interval) * interval)
                while (m <= YearMonth.from(to)) {
                    val d = Recurrence.monthlyDate(series.repeatRule, series.repeatDays, anchor, m)
                    if (d in start..to) yield(d)
                    m = m.plusMonths(interval)
                }
            }
            "YEARLY" -> {
                var y = anchor.year.toLong() + ((start.year - anchor.year).toLong() / interval) * interval
                while (y <= to.year.toLong()) {
                    val m = YearMonth.of(y.toInt(), anchor.month)
                    val d = m.atDay(minOf(anchor.dayOfMonth, m.lengthOfMonth()))
                    if (d in start..to) yield(d)
                    y += interval
                }
            }
        }
    }

    fun find(rows: List<TaskEntity>, notes: List<DailyNoteEntity>, now: LocalDateTime, filter: DiaryFilter): DiaryResults {
        val today = now.toLocalDate()
        val from = filter.from
        val to = filter.to
        if (from != null && to != null && from > to) return DiaryResults(emptyList(), false)
        val terms = filter.query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.distinct()
        fun contains(value: String) = terms.all { value.contains(it, ignoreCase = true) }
        fun inRange(day: Long) = (from == null || day >= from.toEpochDay()) && (to == null || day <= to.toEpochDay())
        fun matchesFields(task: TaskEntity) = (terms.isEmpty() || contains(task.title + "\n" + RichText.plain(task.description) + "\n" + TaskChecklist.decode(task.checklistData).joinToString("\n") { it.text })) &&
            (filter.category == null || (filter.category == task.category && task.customCategoryId==null)) &&
            (filter.customCategoryId==null || filter.customCategoryId==task.customCategoryId) &&
            (filter.priority == null || filter.priority == task.priority)
        fun matchesTask(task: TaskEntity) = (from==null||task.endDay()>=from.toEpochDay()) && (to==null||task.dateEpochDay<=to.toEpochDay()) && matchesFields(task) &&
            (filter.status == null || filter.status == task.status)

        val hits = mutableListOf<DiaryHit>()
        val templates = rows.filter { it.repeatRule != "NONE" }
        val seriesIds = templates.map { it.id }.toHashSet()
        val exceptions = rows.filter { it.seriesId != null }.map { it.id }.toHashSet()
        rows.asSequence().filter { it.repeatRule == "NONE" && !it.cancelled && (it.seriesId == null || it.seriesId in seriesIds) }
            .map { Recurrence.effectiveStatus(it, now) }.filter(::matchesTask)
            .forEach { hits += DiaryHit.Task(it) }

        var limited = false
        templates.filter(::matchesFields).filter {
            filter.status == null || filter.status == TaskStatus.PLANNED || filter.status == TaskStatus.NOT_DONE
        }.forEach { series ->
            val anchor = LocalDate.ofEpochDay(series.dateEpochDay)
            val explicitRange = from != null && to != null
            // Unbounded search returns one representative occurrence per series on each
            // side of today. With two date limits search includes every occurrence (up to the result cap).
            val interval = series.repeatInterval.coerceIn(1, 999).toLong()
            val horizon = when (series.repeatRule) {
                "DAILY" -> interval + 1
                "WEEKLY" -> interval * 7 + 7
                in Recurrence.monthlyRules -> interval * 31 + 31
                else -> interval * 366 + 366
            }
            val window = horizon * (exceptions.size.toLong() + 2)
            val pivot = minOf(today, to ?: today)
            val start = if (explicitRange) maxOf(anchor, requireNotNull(from).minusDays(series.durationDays.toLong()))
                else maxOf(anchor, from?.minusDays(series.durationDays.toLong()) ?: anchor, pivot.minusDays(window+series.durationDays))
            val end = to ?: maxOf(today, anchor, start).plusDays(window)
            if (end < start) return@forEach
            val candidates = occurrences(series, start, end)
                .filter { Recurrence.matches(series, it) }
                .map { Recurrence.instance(series, it.toEpochDay()) }
                .filter { it.id !in exceptions }
                .map { Recurrence.effectiveStatus(it, now) }
                .filter(::matchesTask)
            if (explicitRange) {
                val found = candidates.take(501).toList()
                if (found.size > 500) limited = true
                found.take(500).forEach { hits += DiaryHit.Task(it) }
            } else {
                var past: TaskEntity? = null
                for (task in candidates) {
                    if (task.dateEpochDay < today.toEpochDay()) past = task
                    else { hits += DiaryHit.Task(task); break }
                }
                past?.let { hits += DiaryHit.Task(it) }
            }
        }
        if (filter.category == null && filter.customCategoryId==null && filter.priority == null && filter.status == null) {
            notes.filter { it.content.isNotBlank() && inRange(it.dateEpochDay) && contains(RichText.plain(it.content)) }
                .forEach { hits += DiaryHit.Note(it) }
        }
        val ordered = hits.sortedWith(compareByDescending<DiaryHit> { it.day }.thenBy {
            when (it) { is DiaryHit.Task -> it.item.title.lowercase(); is DiaryHit.Note -> it.item.content.lowercase() }
        })
        return DiaryResults(ordered.take(500), limited || ordered.size > 500)
    }
}
