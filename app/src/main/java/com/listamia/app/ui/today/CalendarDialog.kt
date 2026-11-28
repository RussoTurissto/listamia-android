package com.listamia.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.listamia.app.data.TaskEntity
import com.listamia.app.domain.Recurrence
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarDialog(
    selected: LocalDate, tasks: List<TaskEntity>, now: LocalDateTime,
    onSelect: (LocalDate) -> Unit, onClose: () -> Unit,
) {
    var month by remember { mutableStateOf(YearMonth.from(selected)) }
    val today = now.toLocalDate()
    val occupied = remember(tasks, month, now) {
        (1..month.lengthOfMonth()).filter { Recurrence.tasksOn(tasks, month.atDay(it), now).isNotEmpty() }.toSet()
    }
    val first = month.atDay(1).dayOfWeek.value - 1
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(4.dp),
            contentAlignment = Alignment.Center) {
        Surface(Modifier.widthIn(max = 480.dp).fillMaxWidth(), shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface, tonalElevation = 4.dp) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Календарь", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(4.dp))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { month = month.minusMonths(1) }, contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.widthIn(min = 48.dp).testTag("previous-month")) { Text("‹") }
                    Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))),
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    TextButton(onClick = { month = month.plusMonths(1) }, contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.widthIn(min = 48.dp).testTag("next-month")) { Text("›") }
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                val listMode = maxWidth < 336.dp || LocalDensity.current.fontScale > 1.3f
                if (listMode) {
                    // At large fonts or narrow widths, the seven-column grid cannot fit
                    // seven accessible touch targets. Use the same dates in a scrollable list.
                    Column(Modifier.fillMaxWidth()) {
                    (1..month.lengthOfMonth()).forEach { number ->
                        val date = month.atDay(number)
                        TextButton(onClick = { onSelect(date) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("calendar-day-" + date)) {
                            Text(date.format(DateTimeFormatter.ofPattern("d MMMM, EEEE", Locale("ru"))) +
                                (if (number in occupied) " •" else "") + (if (date == selected) " ✓" else ""))
                        }
                    }
                    }
                } else {
                Column {
                Row(Modifier.fillMaxWidth()) {
                    listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(it, style = MaterialTheme.typography.labelSmall) }
                    }
                }
                repeat((first + month.lengthOfMonth() + 6) / 7) { week ->
                    Row(Modifier.fillMaxWidth()) {
                        repeat(7) { column ->
                            val number = week * 7 + column - first + 1
                            if (number !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f).heightIn(min = 48.dp))
                            else {
                                val date = month.atDay(number)
                                val active = date == selected
                                val shape = RoundedCornerShape(8.dp)
                                val primary = MaterialTheme.colorScheme.primary
                                val ink = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                Column(
                                    Modifier.weight(1f).heightIn(min = 48.dp)
                                        .then(if (active) Modifier.background(primary, shape) else Modifier)
                                        .then(if (date == today) Modifier.border(1.dp, primary, shape) else Modifier)
                                        .clickable { onSelect(date) }.testTag("calendar-day-" + date),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(number.toString(), color = ink, style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (date == today) FontWeight.Bold else FontWeight.Normal)
                                    if (number in occupied) Text("•", color = if (active) ink else primary,
                                        style = MaterialTheme.typography.labelSmall)
                                    else Spacer(Modifier.height(4.dp))
                                }
                            }
                        }
                    }
                }
                }
                }
                }
                Text("• — есть задачи", style = MaterialTheme.typography.labelSmall)
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onClose) { Text("Закрыть") }
                    TextButton(onClick = { onSelect(today) }) { Text("Сегодня") }
                }
            }
        }
        }
    }
}
