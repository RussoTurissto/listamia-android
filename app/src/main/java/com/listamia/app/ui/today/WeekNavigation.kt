package com.listamia.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import com.listamia.app.domain.Recurrence
import com.listamia.app.ui.theme.NotebookText
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun weekStart(day: LocalDate) = day.minusDays((day.dayOfWeek.value - 1).toLong())
private val shortDate = DateTimeFormatter.ofPattern("d MMMM", Locale("ru"))
internal fun weekRange(start: LocalDate): String {
    val end = start.plusDays(6)
    return when {
        start.year != end.year -> "${start.format(shortDate)} ${start.year} – ${end.format(shortDate)} ${end.year}"
        start.month == end.month -> "${start.dayOfMonth}–${end.format(shortDate)} ${end.year}"
        else -> "${start.format(shortDate)} – ${end.format(shortDate)} ${end.year}"
    }
}
private val dayName = DateTimeFormatter.ofPattern("EEE", Locale("ru"))
private val fullDate = DateTimeFormatter.ofPattern("d MMMM, EEEE", Locale("ru"))

@Composable
internal fun weekTasks(rows: List<TaskEntity>, selected: LocalDate, now: LocalDateTime): Map<LocalDate, List<TaskEntity>> {
    val start = weekStart(selected)
    var result by remember(start) { mutableStateOf(emptyMap<LocalDate, List<TaskEntity>>()) }
    LaunchedEffect(start, rows, now) {
        result = withContext(Dispatchers.Default) {
            (0L..6L).associate { offset ->
                val day = start.plusDays(offset)
                day to Recurrence.tasksOn(rows, day, now)
            }
        }
    }
    return result
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun WeekNavigation(selected: LocalDate, today: LocalDate, entries: Map<LocalDate, List<TaskEntity>>,
    onSelect: (LocalDate) -> Unit, onCalendar: () -> Unit, onOverview: () -> Unit) {
    val start = weekStart(selected)
    val select by rememberUpdatedState(onSelect)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onSelect(selected.minusDays(1)) }, modifier = Modifier.widthIn(min = 48.dp)
                .testTag("previous-day").semantics { contentDescription = "Предыдущий день" },
                contentPadding = PaddingValues(0.dp)) { Text("‹") }
            Box(Modifier.weight(1f).heightIn(min = 48.dp)
                .combinedClickable(onClick = onCalendar, onLongClick = onOverview, onLongClickLabel = "Обзор недели")
                .testTag("open-calendar"), contentAlignment = Alignment.Center) {
                Text(selected.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru"))),
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(4.dp))
            }
            TextButton(onClick = { onSelect(selected.plusDays(1)) }, modifier = Modifier.widthIn(min = 48.dp)
                .testTag("next-day").semantics { contentDescription = "Следующий день" },
                contentPadding = PaddingValues(0.dp)) { Text("›") }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().pointerInput(selected) {
            val threshold = 54.dp.toPx()
            var drag = 0f
            detectHorizontalDragGestures(onDragStart = { drag = 0f }, onDragEnd = {
                if (drag > threshold) select(selected.minusWeeks(1))
                else if (drag < -threshold) select(selected.plusWeeks(1))
            }, onDragCancel = { drag = 0f }) { change, amount -> change.consume(); drag += amount }
        }) {
            val scale = LocalDensity.current.fontScale
            val columns = when {
                maxWidth >= 336.dp && scale <= 1.3f -> 7
                maxWidth >= 240.dp && scale <= 1.3f -> 4
                maxWidth >= 240.dp -> 3
                else -> 2
            }
            val days = (0L..6L).map { start.plusDays(it) }
            Column {
                days.chunked(columns).forEach { chunk ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        chunk.forEach { date ->
                            val active = date == selected
                            val count = entries[date]?.size ?: 0
                            val shape = RoundedCornerShape(8.dp)
                            val primary = MaterialTheme.colorScheme.primary
                            val color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            Column(Modifier.weight(1f).heightIn(min = 48.dp)
                                .then(if (active) Modifier.background(primary, shape) else Modifier)
                                .then(if (date == today) Modifier.border(1.dp, primary, shape) else Modifier)
                                .clickable { onSelect(date) }.testTag("week-day-" + date)
                                .semantics { this.selected = active; contentDescription = date.format(fullDate) + ", задач: " + count }
                                .padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center) {
                                Text(date.format(dayName), color = color, style = MaterialTheme.typography.labelSmall)
                                Text(date.dayOfMonth.toString(), color = color, style = MaterialTheme.typography.bodyMedium)
                                Text(if (count > 0) "•" else " ", color = color, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WeekAgenda(selected: LocalDate, entries: Map<LocalDate, List<TaskEntity>>, onDay: (LocalDate) -> Unit,
    onOpen: (TaskEntity) -> Unit) {
    val start = weekStart(selected)
    (0L..6L).forEach { offset ->
        val day = start.plusDays(offset)
        val tasks = entries[day].orEmpty().sortedWith(compareByDescending<TaskEntity> { it.priority }
            .thenBy { it.startMinute ?: Int.MAX_VALUE }.thenBy { it.title })
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onDay(day) }, modifier = Modifier.fillMaxWidth().testTag("agenda-day-" + day)) {
                    Text(day.format(fullDate), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text("›")
                }
                if (tasks.isEmpty()) Text("Нет задач", color = MaterialTheme.colorScheme.onSurfaceVariant)
                tasks.forEach { task ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onOpen(task) }
                        .testTag("week-task-" + task.id).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(when(task.status) {
                            TaskStatus.DONE -> "✓"; TaskStatus.NOT_DONE -> "!"; TaskStatus.MISSED -> "−"; TaskStatus.PLANNED -> "○"
                        }, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp))
                        Column(Modifier.weight(1f)) {
                            NotebookText(task.title, Modifier.fillMaxWidth())
                            task.startMinute?.let { minute ->
                                Text("%02d:%02d".format(Locale.ROOT, minute / 60, minute % 60),
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
