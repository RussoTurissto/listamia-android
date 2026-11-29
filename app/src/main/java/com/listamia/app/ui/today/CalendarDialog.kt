package com.listamia.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.listamia.app.ui.theme.LocalAppearance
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
    minDate: LocalDate? = null, showTaskLegend: Boolean = true,
) {
    var month by remember { mutableStateOf(YearMonth.from(selected)) }
    val today = now.toLocalDate()
    var jump by remember { mutableStateOf(false) }
    var jumpYear by remember { mutableStateOf(month.year.toString()) }
    var jumpMonth by remember { mutableStateOf(month.monthValue.toString()) }
    val animate = LocalAppearance.current.animations
    CompactDialog(onClose, maxWidth=360.dp, header={
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            DiaryGlyph("calendar",Modifier.size(20.dp))
            Text("Календарь",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
            IconButton(onClick=onClose,modifier=Modifier.testTag("close-calendar").semantics { contentDescription="Закрыть" }) {
                DiaryGlyph("close",Modifier.size(18.dp))
            }
        }
    },footer={
        CompactAction("К текущей дате",{ onSelect(today) },Modifier.fillMaxWidth().testTag("calendar-today"),filled=true,enabled=minDate==null || today>=minDate)
    }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick={ month=month.minusMonths(1) },contentPadding=PaddingValues(0.dp),
                modifier=Modifier.width(48.dp).testTag("previous-month"),shape=RoundedCornerShape(10.dp)) { Text("‹") }
            Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))).replaceFirstChar { it.uppercase() },
                fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f).clickable { jumpYear=month.year.toString(); jumpMonth=month.monthValue.toString(); jump=!jump }.testTag("calendar-month-title"),textAlign=TextAlign.Center)
            OutlinedButton(onClick={ month=month.plusMonths(1) },contentPadding=PaddingValues(0.dp),
                modifier=Modifier.width(48.dp).testTag("next-month"),shape=RoundedCornerShape(10.dp)) { Text("›") }
        }
        if(jump) {
            val year=jumpYear.toIntOrNull()
            val number=jumpMonth.toIntOrNull()
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                CompactNumber(jumpMonth,{ jumpMonth=it.filter(Char::isDigit).take(2) },Modifier.weight(1f),"Месяц",error=number==null || number !in 1..12)
                CompactNumber(jumpYear,{ jumpYear=it.filter(Char::isDigit).take(4) },Modifier.weight(1f),"Год",error=year==null || year !in 1..9999)
            }
            CompactAction("Перейти",{ month=YearMonth.of(requireNotNull(year),requireNotNull(number)); jump=false },
                Modifier.fillMaxWidth(),enabled=year!=null && year in 1..9999 && number!=null && number in 1..12)
        }
                Box(Modifier.fillMaxWidth().testTag("calendar-month-swipe").pointerInput(month) {
                    var drag = 0f
                    val threshold = 48.dp.toPx()
                    detectHorizontalDragGestures(onDragStart = { drag = 0f }, onDragCancel = { drag = 0f },
                        onDragEnd = { if (drag > threshold) month = month.minusMonths(1)
                            else if (drag < -threshold) month = month.plusMonths(1) }) { change, amount ->
                        change.consume(); drag += amount
                    }
                }) {
                AnimatedContent(targetState = month, transitionSpec = {
                    if (animate) {
                        val direction = if (targetState > initialState) 1 else -1
                        slideInHorizontally(tween(180)) { it * direction } togetherWith
                            slideOutHorizontally(tween(180)) { -it * direction }
                    } else fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                }, label = "calendar-month") { displayed ->
                val occupied = remember(tasks, displayed, now) {
                    (1..displayed.lengthOfMonth()).filter { Recurrence.tasksOn(tasks, displayed.atDay(it), now).isNotEmpty() }.toSet()
                }
                val first = displayed.atDay(1).dayOfWeek.value - 1
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                val listMode = maxWidth < 280.dp || LocalDensity.current.fontScale > 1.3f
                if (listMode) {
                    // At large fonts or narrow widths, the seven-column grid cannot fit
                    // seven accessible touch targets. Use the same dates in a scrollable list.
                    Column(Modifier.fillMaxWidth()) {
                    (1..displayed.lengthOfMonth()).forEach { number ->
                        val date = displayed.atDay(number)
                        TextButton(onClick = { onSelect(date) },enabled=minDate==null || date>=minDate,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("calendar-day-" + date)) {
                            Text(date.format(DateTimeFormatter.ofPattern("d MMMM, EEEE", Locale("ru"))) +
                                (if (number in occupied) " •" else "") + (if (date == selected) " ✓" else ""))
                        }
                    }
                    }
                } else {
                Column {
                val weekendInk = MaterialTheme.colorScheme.error
                Row(Modifier.fillMaxWidth()) {
                    listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEachIndexed { index, name ->
                        Box(Modifier.weight(1f), contentAlignment=Alignment.Center) {
                            Text(name,style=MaterialTheme.typography.labelSmall,color=if(index>=5) weekendInk else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                val gridStart = displayed.atDay(1).minusDays(first.toLong())
                repeat((first + displayed.lengthOfMonth() + 6) / 7) { week ->
                    Row(Modifier.fillMaxWidth()) {
                        repeat(7) { column ->
                            val date = gridStart.plusDays((week * 7 + column).toLong())
                            val inMonth = YearMonth.from(date) == displayed
                            val number = date.dayOfMonth
                            val active = date == selected
                            val shape = RoundedCornerShape(8.dp)
                            val primary = MaterialTheme.colorScheme.primary
                            val ink = when {
                                active -> MaterialTheme.colorScheme.onPrimary
                                (minDate!=null && date<minDate) || !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.55f)
                                column>=5 -> weekendInk
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            val hasTasks = if(inMonth) number in occupied else Recurrence.tasksOn(tasks,date,now).isNotEmpty()
                            Box(Modifier.weight(1f).heightIn(min=48.dp).clip(shape)
                                .clickable(enabled=minDate==null || date>=minDate) { onSelect(date) }.testTag("calendar-day-" + date),
                                contentAlignment=Alignment.Center) {
                                Column(Modifier.fillMaxWidth().padding(horizontal=2.dp,vertical=2.dp)
                                    .then(if(active) Modifier.background(primary,shape) else Modifier)
                                    .then(if(date==today && !active) Modifier.border(1.dp,primary,shape) else Modifier)
                                    .heightIn(min=32.dp),
                                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                                    Text(number.toString(),color=ink,style=MaterialTheme.typography.bodyMedium,
                                        fontWeight=if(date==today || active) FontWeight.Bold else FontWeight.Normal)
                                    if(hasTasks) Box(Modifier.size(4.dp).background(if(active) ink else primary,RoundedCornerShape(2.dp)))
                                    else Spacer(Modifier.height(4.dp))
                                }
                            }
                        }
                    }
                }
                }
                }
                }
                }
                }
        if(showTaskLegend) Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.Center, verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(5.dp).background(MaterialTheme.colorScheme.primary,RoundedCornerShape(3.dp)))
            Spacer(Modifier.width(6.dp))
            Text("Есть задачи",style=MaterialTheme.typography.labelSmall)
        }
    }
}
