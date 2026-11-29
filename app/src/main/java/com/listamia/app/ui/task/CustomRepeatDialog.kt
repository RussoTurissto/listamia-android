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
import com.listamia.app.ui.today.CompactTitle
import com.listamia.app.ui.today.CompactNumber
import com.listamia.app.ui.today.CompactSelect
import com.listamia.app.ui.today.CompactAction
import com.listamia.app.ui.today.CompactWeekdays
import com.listamia.app.ui.today.CompactOption
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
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
            onSelect={ if(it>=anchor) { until=it.toEpochDay(); selectDate=false } }, onClose={ selectDate=false },minDate=anchor,showTaskLegend=false)
    }
    val units=listOf("DAILY" to "Дни","WEEKLY" to "Недели","MONTHLY" to "Месяцы","YEARLY" to "Годы")
    val endings=listOf("NEVER" to "Без ограничения","DATE" to "До даты включительно","COUNT" to "По числу повторений")
    if(!selectDate) CompactDialog(onDismiss,header={ CompactTitle("Пользовательское повторение") },footer={
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            CompactAction("Отмена",onDismiss,Modifier.weight(1f))
            CompactAction("Применить",{ onApply(rule,interval,days,end,until,count) },
                Modifier.weight(1f).testTag("apply-custom-repeat"),filled=true,enabled=valid)
        }
    }) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.Bottom) {
            CompactNumber(interval,{ interval=it.filter(Char::isDigit).take(3) },Modifier.weight(.38f),
                "Каждые",error=n !in 1..999,fieldTag="custom-repeat-interval")
            CompactSelect("Период",units.first { it.first==unit }.second,units,Modifier.weight(.62f),
                optionTag={ "custom-unit-"+it },fieldTag="custom-period") { unit=it }
        }
        if(unit=="WEEKLY") {
            Text("Дни недели",style=MaterialTheme.typography.labelMedium)
            CompactWeekdays({ mask and (1 shl it)!=0 },"custom-weekday-") { mask=mask xor (1 shl it) }
        }
        if(unit=="MONTHLY") {
            CompactOption("По числу месяца",monthRule=="MONTHLY_DAY","custom-month-day"){ monthRule="MONTHLY_DAY" }
            CompactOption("По порядковому дню недели",monthRule=="MONTHLY_WEEKDAY","custom-month-weekday"){ monthRule="MONTHLY_WEEKDAY" }
            CompactOption("Последний день месяца",monthRule=="MONTHLY_LAST","custom-month-last"){ monthRule="MONTHLY_LAST" }
            if(monthRule=="MONTHLY_DAY") {
                CompactNumber(monthDay,{ monthDay=it.filter(Char::isDigit).take(2) },
                    Modifier.fillMaxWidth(),"Число (1–31)",error=days !in 1..31)
                Text("Если числа нет, используется последний день месяца.",style=MaterialTheme.typography.bodySmall)
            }
            if(monthRule=="MONTHLY_WEEKDAY") {
                CompactSelect("Порядок",ordinals[ordinal],ordinals.mapIndexed { index,label -> index.toString() to label },
                    Modifier.fillMaxWidth(),optionTag={ "custom-ordinal-"+it }) { ordinal=it.toInt() }
                CompactWeekdays({ weekday==it },"custom-month-weekday-") { weekday=it }
            }
        }
        if(unit=="YEARLY") Text("По дню и месяцу исходной даты; 29 февраля в невисокосный год — 28 февраля.",style=MaterialTheme.typography.bodySmall)
        HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
        CompactSelect("Окончание повторений",endings.first { it.first==end }.second,endings,
            Modifier.fillMaxWidth(),optionTag={ "custom-end-"+it },fieldTag="custom-ending") { end=it }
        if(end=="DATE") CompactAction(LocalDate.ofEpochDay(until).format(dateFormat),{ selectDate=true },
            Modifier.fillMaxWidth().testTag("custom-until"))
        if(end=="COUNT") CompactNumber(count,{ count=it.filter(Char::isDigit).take(5) },
            Modifier.fillMaxWidth(),"Количество (1–99999)",error=limit !in 1..99999)
        HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
        Text("Ближайшие даты",style=MaterialTheme.typography.labelMedium)
        if(valid) FlowRow(Modifier.fillMaxWidth().testTag("custom-repeat-preview"),
            horizontalArrangement=Arrangement.spacedBy(4.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            preview.forEach { date ->
                Text(date.format(dateFormat),color=MaterialTheme.colorScheme.onSecondaryContainer,
                    style=MaterialTheme.typography.labelSmall,
                    modifier=Modifier.background(MaterialTheme.colorScheme.secondaryContainer,RoundedCornerShape(6.dp))
                        .padding(horizontal=6.dp,vertical=4.dp))
            }
        } else Text("Проверьте интервал, дни и окончание серии.",color=MaterialTheme.colorScheme.error,
            style=MaterialTheme.typography.bodySmall,modifier=Modifier.testTag("custom-repeat-preview"))
    }
}
