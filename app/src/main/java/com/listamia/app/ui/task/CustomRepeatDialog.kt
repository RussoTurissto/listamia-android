package com.listamia.app.ui.task

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.listamia.app.domain.Recurrence
import com.listamia.app.ui.today.CompactDialog
import com.listamia.app.ui.today.CalendarDialog
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val weekdays = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
private val ordinals = listOf("Первый", "Второй", "Третий", "Четвёртый", "Последний")
private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale("ru"))

internal fun customRepeatSummary(rule: String, interval: Int, days: Int, end: String, until: Long, count: Int): String {
    val frequency = when(rule) {
        "DAILY" -> "Дни"
        "WEEKLY" -> "Недели · " + weekdays.filterIndexed { i, _ -> days and (1 shl i) != 0 }.joinToString(", ")
        "MONTHLY_DAY" -> "Месяцы · " + days + "-е число"
        "MONTHLY_WEEKDAY" -> "Месяцы · " + ordinals.getOrElse(days / 7) { "" } + " · " + weekdays.getOrElse(days % 7) { "" }
        "MONTHLY_LAST" -> "Месяцы · последний день"
        "MONTHLY" -> "Месяцы · по исходной дате"
        else -> "Годы"
    }
    return "Интервал: " + interval + " · " + frequency + when(end) {
        "DATE" -> " · до " + LocalDate.ofEpochDay(until).format(dateFormat)
        "COUNT" -> " · всего " + count + " повторений"
        else -> " · бессрочно"
    }
}

@Composable
private fun RepeatChoice(title: String, checked: Boolean, tag: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp)
        .selectable(checked, role=Role.RadioButton, onClick=onClick).testTag(tag),
        verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        RadioButton(checked, onClick=null)
        Text(title, Modifier.weight(1f), style=MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomRepeatDialog(anchor: LocalDate, initialRule: String, initialInterval: String,
    initialDays: Int, initialEnd: String, initialUntil: Long, initialCount: String, onDismiss: () -> Unit,
    onApply: (String, String, Int, String, Long, String) -> Unit) {
    var unit by rememberSaveable { mutableStateOf(when(initialRule) {
        "WEEKLY" -> "WEEKLY"; "YEARLY" -> "YEARLY"; in Recurrence.monthlyRules -> "MONTHLY"; else -> "DAILY"
    }) }
    var interval by rememberSaveable { mutableStateOf(initialInterval) }
    var mask by rememberSaveable { mutableStateOf(if(initialRule=="WEEKLY" && initialDays in 1..127) initialDays else 1 shl (anchor.dayOfWeek.value-1)) }
    var monthRule by rememberSaveable { mutableStateOf(when(initialRule) {
        "MONTHLY_WEEKDAY" -> "MONTHLY_WEEKDAY"; "MONTHLY_LAST" -> "MONTHLY_LAST"; else -> "MONTHLY_DAY"
    }) }
    var monthDay by rememberSaveable { mutableStateOf((if(initialRule=="MONTHLY_DAY") initialDays else anchor.dayOfMonth).toString()) }
    var ordinal by rememberSaveable { mutableStateOf(if(initialRule=="MONTHLY_WEEKDAY") initialDays / 7 else (anchor.dayOfMonth-1).div(7).coerceAtMost(3)) }
    var weekday by rememberSaveable { mutableStateOf(if(initialRule=="MONTHLY_WEEKDAY") initialDays % 7 else anchor.dayOfWeek.value-1) }
    var end by rememberSaveable { mutableStateOf(initialEnd) }
    var until by rememberSaveable { mutableStateOf(maxOf(initialUntil,anchor.toEpochDay())) }
    var count by rememberSaveable { mutableStateOf(initialCount) }
    var selectDate by rememberSaveable { mutableStateOf(false) }
    val rule = if(unit=="MONTHLY") monthRule else unit
    val days = when(rule) { "WEEKLY" -> mask; "MONTHLY_DAY" -> monthDay.toIntOrNull() ?: 0
        "MONTHLY_WEEKDAY" -> ordinal * 7 + weekday; else -> 0 }
    val n = interval.toIntOrNull() ?: 0
    val limit = count.toIntOrNull() ?: 0
    val preview = remember(rule,n,days,anchor,end,until,limit) {
        Recurrence.nextDates(rule,n,days,anchor,until.takeIf { end=="DATE" },limit.takeIf { end=="COUNT" })
    }
    val valid = preview.isNotEmpty() && (end!="COUNT" || limit in 1..99999)
    if(selectDate) {
        CalendarDialog(LocalDate.ofEpochDay(until), emptyList(), LocalDateTime.now(),
            onSelect={ if(it>=anchor) { until=it.toEpochDay(); selectDate=false } }, onClose={ selectDate=false })
    }
    if(!selectDate) CompactDialog(onDismiss) {
        Text("Пользовательское повторение", style=MaterialTheme.typography.titleMedium, fontWeight=FontWeight.SemiBold)
        Text("Повторять каждые", style=MaterialTheme.typography.labelLarge)
        OutlinedTextField(interval,{ interval=it.filter(Char::isDigit).take(3) },
            label={ Text("Интервал (1–999)") }, singleLine=true, keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),
            modifier=Modifier.fillMaxWidth().testTag("custom-repeat-interval"),isError=n !in 1..999)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            listOf("DAILY" to "Дни","WEEKLY" to "Недели","MONTHLY" to "Месяцы","YEARLY" to "Годы").forEach { (key,label) ->
                FilterChip(unit==key,{ unit=key },label={ Text(label) },modifier=Modifier.testTag("custom-unit-"+key))
            }
        }
        if(unit=="WEEKLY") {
            Text("Дни недели",style=MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                weekdays.forEachIndexed { i, label ->
                    FilterChip(mask and (1 shl i) != 0,{ mask=mask xor (1 shl i) }, label={ Text(label) },
                        modifier=Modifier.heightIn(min=48.dp).testTag("custom-weekday-"+i))
                }
            }
        }
        if(unit=="MONTHLY") {
            RepeatChoice("По числу месяца",monthRule=="MONTHLY_DAY","custom-month-day"){ monthRule="MONTHLY_DAY" }
            RepeatChoice("По порядковому дню недели",monthRule=="MONTHLY_WEEKDAY","custom-month-weekday"){ monthRule="MONTHLY_WEEKDAY" }
            RepeatChoice("Последний день месяца",monthRule=="MONTHLY_LAST","custom-month-last"){ monthRule="MONTHLY_LAST" }
            if(monthRule=="MONTHLY_DAY") {
                OutlinedTextField(monthDay,{ monthDay=it.filter(Char::isDigit).take(2) },label={ Text("Число (1–31)") },
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number), singleLine=true,
                    isError=days !in 1..31, modifier=Modifier.fillMaxWidth().testTag("custom-month-number"))
                Text("Если числа нет, используется последний день месяца.",style=MaterialTheme.typography.bodySmall)
            }
            if(monthRule=="MONTHLY_WEEKDAY") {
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    ordinals.forEachIndexed { i,label -> FilterChip(ordinal==i,{ ordinal=i },label={ Text(label) },modifier=Modifier.testTag("custom-ordinal-"+i)) }
                }
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    weekdays.forEachIndexed { i,label -> FilterChip(weekday==i,{ weekday=i },label={ Text(label) },modifier=Modifier.testTag("custom-month-weekday-"+i)) }
                }
            }
        }
        if(unit=="YEARLY") Text("По дню и месяцу исходной даты; 29 февраля в невисокосный год — 28 февраля.",style=MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text("Окончание повторений",style=MaterialTheme.typography.labelLarge)
        RepeatChoice("Без ограничения",end=="NEVER","custom-end-NEVER"){ end="NEVER" }
        RepeatChoice("До даты включительно",end=="DATE","custom-end-DATE"){ end="DATE" }
        RepeatChoice("После числа повторений",end=="COUNT","custom-end-COUNT"){ end="COUNT" }
        if(end=="DATE") OutlinedButton(onClick={ selectDate=true },modifier=Modifier.fillMaxWidth().testTag("custom-until")) {
            Text(LocalDate.ofEpochDay(until).format(dateFormat))
        }
        if(end=="COUNT") OutlinedTextField(count,{ count=it.filter(Char::isDigit).take(5) },
            label={ Text("Количество (1–99999)") },keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),
            singleLine=true, isError=limit !in 1..99999,modifier=Modifier.fillMaxWidth().testTag("custom-count"))
        HorizontalDivider()
        Text("Ближайшие даты", style=MaterialTheme.typography.labelLarge)
        Text(if(valid) preview.joinToString("\n"){ it.format(dateFormat) } else "Проверьте интервал, дни и окончание серии.",
            color=if(valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            style=MaterialTheme.typography.bodyMedium, modifier=Modifier.testTag("custom-repeat-preview"))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick=onDismiss,modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=6.dp,vertical=8.dp)){ Text("Отмена") }
            Button(onClick={ onApply(rule,interval,days,end,until,count) },enabled=valid,modifier=Modifier.weight(1f).testTag("apply-custom-repeat"),
                contentPadding=PaddingValues(horizontal=6.dp,vertical=8.dp)){ Text("Применить") }
        }
    }
}
