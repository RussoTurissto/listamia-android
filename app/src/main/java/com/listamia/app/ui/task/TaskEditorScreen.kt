package com.listamia.app.ui.task

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import com.listamia.app.ui.theme.DiaryHeader
import com.listamia.app.ui.theme.LocalDiarySpacing
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.listamia.app.data.TaskCategory
import com.listamia.app.data.TaskEntity
import com.listamia.app.domain.TaskDraft
import com.listamia.app.domain.TaskField
import com.listamia.app.domain.RepeatRule
import com.listamia.app.domain.Recurrence
import com.listamia.app.ui.today.CompactDialog
import com.listamia.app.ui.today.CompactTitle
import com.listamia.app.ui.today.CompactAction
import com.listamia.app.ui.today.CompactWeekdays
import com.listamia.app.ui.today.CompactTimeDialog
import com.listamia.app.ui.today.TaskReminderDialog
import com.listamia.app.ui.today.reminderSummary
import com.listamia.app.ui.today.CompactAlertDialog
import com.listamia.app.ui.today.CompactMenuItem
import com.listamia.app.ui.today.CalendarDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.listamia.app.ui.text.CapitalizedTextField
import kotlinx.coroutines.launch

private val ruDate = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru"))

private fun readableTime(minute: Int): String =
    "%02d:%02d".format(Locale.ROOT, minute / 60, minute % 60)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorScreen(
    initial: TaskEntity?,
    defaultDate: LocalDate,
    onSave: (TaskDraft, (String?) -> Unit) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var title by rememberSaveable(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var categoryName by rememberSaveable(initial?.id) { mutableStateOf(initial?.category?.name.orEmpty()) }
    var epochDay by rememberSaveable(initial?.id) {
        mutableStateOf(initial?.dateEpochDay ?: defaultDate.toEpochDay())
    }
    var priority by rememberSaveable(initial?.id) { mutableStateOf(initial?.priority ?: false) }
    var start by rememberSaveable(initial?.id) { mutableStateOf(initial?.startMinute?.toString().orEmpty()) }
    var end by rememberSaveable(initial?.id) { mutableStateOf(initial?.endMinute?.toString().orEmpty()) }
    var description by rememberSaveable(initial?.id) { mutableStateOf(initial?.description.orEmpty()) }
    var reminderOffsets by rememberSaveable(initial?.id) { mutableStateOf(initial?.reminderOffsets) }
    var reminderMinute by rememberSaveable(initial?.id) { mutableStateOf(initial?.reminderMinute) }
    var reminderOpen by rememberSaveable { mutableStateOf(false) }
    var repeatRule by rememberSaveable(initial?.id) { mutableStateOf(initial?.repeatRule ?: "NONE") }
    var repeatInterval by rememberSaveable(initial?.id) { mutableStateOf((initial?.repeatInterval ?: 1).toString()) }
    var repeatDays by rememberSaveable(initial?.id) { mutableStateOf(initial?.repeatDays ?: 0) }
    var repeatEndMode by rememberSaveable(initial?.id) {
        mutableStateOf(if (initial?.repeatUntilDay != null) "DATE" else if (initial?.repeatCount != null) "COUNT" else "NEVER")
    }
    var repeatUntil by rememberSaveable(initial?.id) { mutableStateOf(initial?.repeatUntilDay ?: epochDay) }
    var repeatCount by rememberSaveable(initial?.id) { mutableStateOf((initial?.repeatCount ?: 10).toString()) }
    var customOpen by rememberSaveable { mutableStateOf(false) }
    var datePicker by rememberSaveable { mutableStateOf<String?>(null) }
    var timePicker by rememberSaveable { mutableStateOf<String?>(null) }
    var customMode by rememberSaveable(initial?.id) { mutableStateOf(initial?.repeatRule in setOf("MONTHLY_DAY", "MONTHLY_WEEKDAY", "MONTHLY_LAST") || (initial?.repeatInterval ?: 1) > 1 || initial?.repeatUntilDay != null || initial?.repeatCount != null || Integer.bitCount(initial?.repeatDays ?: 0) > 1) }
    var endMenu by remember { mutableStateOf(false) }
    var repeatMenu by remember { mutableStateOf(false) }
    var expanded by rememberSaveable(initial?.id) { mutableStateOf(false) }
    var warning by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var errors by remember { mutableStateOf(emptyMap<TaskField, String>()) }
    val scroll = rememberScrollState()
    val spacing = LocalDiarySpacing.current

    val draft = TaskDraft(
        id = initial?.id,
        title = title,
        category = TaskCategory.entries.firstOrNull { it.name == categoryName },
        dateEpochDay = epochDay,
        priority = priority,
        startMinute = start.toIntOrNull(),
        endMinute = end.toIntOrNull(),
        description = description,
        repeatRule = repeatRule,
        repeatInterval = if (repeatRule == "NONE") 1 else repeatInterval.toIntOrNull() ?: 0,
        repeatDays = if (repeatRule in setOf("WEEKLY", "MONTHLY_DAY", "MONTHLY_WEEKDAY")) repeatDays else 0,
        repeatUntilDay = repeatUntil.takeIf { repeatRule != "NONE" && repeatEndMode == "DATE" },
        repeatCount = (repeatCount.toIntOrNull() ?: 0).takeIf { repeatRule != "NONE" && repeatEndMode == "COUNT" },
        reminderOffsets=reminderOffsets,reminderMinute=reminderMinute,
    )

    val dirty = initial?.let { draft != TaskDraft.from(it) } ?: (
        title.isNotBlank() || categoryName.isNotEmpty() || priority ||
            epochDay != defaultDate.toEpochDay() || start.isNotEmpty() ||
            end.isNotEmpty() || description.isNotBlank() || repeatRule != "NONE" || reminderOffsets!=null || reminderMinute!=null
    )

    fun save() {
        if (saving) return
        val invalid = draft.validate()
        if (invalid.isNotEmpty()) {
            errors = invalid.associate { it.field to it.message }
            errorMessage = "Исправьте ошибки в форме"
            scope.launch { scroll.animateScrollTo(if (invalid.all { it.field == TaskField.DATE }) scroll.maxValue else 0) }
            warning = false
            return
        }
        errors = emptyMap()
        errorMessage = null
        saving = true
        warning = false
        onSave(draft) { error ->
            saving = false
            if (error == null) onClose() else {
                errorMessage = error
                scope.launch { scroll.animateScrollTo(scroll.maxValue) }
            }
        }
    }

    fun requestClose() {
        if (!saving) {
            if (dirty) warning = true else onClose()
        }
    }

    BackHandler { requestClose() }

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            DiaryHeader(if (initial == null) "Новая задача" else "Редактирование")
        },
        bottomBar = {
            Surface(shadowElevation = 5.dp, color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = ::requestClose, modifier = Modifier.weight(1f), enabled = !saving,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) {
                        Text("Отмена")
                    }
                    Button(
                        onClick = ::save,
                        modifier = Modifier.weight(1f).testTag("save-task"),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        enabled = !saving,
                    ) {
                        Text(if (saving) "Сохранение…" else "Сохранить")
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .verticalScroll(scroll)
                .padding(horizontal = spacing.horizontal, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(spacing.gap),
        ) {
            CapitalizedTextField(
                value = title,
                onValueChange = { title = it; errors = errors - TaskField.TITLE },
                label = "Название *",
                modifier = Modifier.fillMaxWidth().testTag("task-title-input"),
                isError = errors.containsKey(TaskField.TITLE),
                supportingText = errors[TaskField.TITLE],
                maxLines = 3,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Категория *", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    FilterChip(
                        selected = categoryName == TaskCategory.WORK.name,
                        onClick = { categoryName = TaskCategory.WORK.name; errors = errors - TaskField.CATEGORY },
                        label = { Text("Работа") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("category-work"),
                    )
                    FilterChip(
                        selected = categoryName == TaskCategory.PERSONAL.name,
                        onClick = { categoryName = TaskCategory.PERSONAL.name; errors = errors - TaskField.CATEGORY },
                        label = { Text("Личные") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("category-personal"),
                    )
                }
                errors[TaskField.CATEGORY]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            OutlinedButton(
                onClick = {
                    datePicker = "TASK"
                },
                modifier = Modifier.fillMaxWidth().testTag("task-date"),
            ) {
                Text("Дата: ${LocalDate.ofEpochDay(epochDay).format(ruDate)}")
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Приоритетная задача", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Checkbox(checked = priority, onCheckedChange = { priority = it }, modifier = Modifier.testTag("task-priority"))
            }
            HorizontalDivider()
            Text("Время выполнения (необязательно)", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = {
                    timePicker = "START"
                }, modifier = Modifier.testTag("start-time")) {
                    Text(if (start.isEmpty()) "Время" else readableTime(start.toInt()))
                }
                if (start.isNotEmpty()) {
                    TextButton(onClick = { start = ""; end = "" }) { Text("Без времени") }
                }
            }
            if (start.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        timePicker = "END"
                    }) {
                        Text(if (end.isEmpty()) "Добавить окончание" else "До ${readableTime(end.toInt())}")
                    }
                    if (end.isNotEmpty()) TextButton(onClick = { end = "" }) { Text("Убрать") }
                }
                errors[TaskField.END_TIME]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            OutlinedButton(onClick={ reminderOpen=true },modifier=Modifier.fillMaxWidth().testTag("task-reminders")) {
                Text("Напоминания: "+reminderSummary(reminderOffsets,reminderMinute),modifier=Modifier.weight(1f))
                Text("›")
            }
            HorizontalDivider()
            if (initial?.seriesId == null) {
                Text("Повторение", style = MaterialTheme.typography.titleMedium)
                Box(Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { repeatMenu = true },
                        modifier = Modifier.fillMaxWidth().testTag("repeat-menu"),
                    ) {
                        Text(if (customMode && repeatRule != "NONE") "Пользовательское повторение" else RepeatRule.entries.firstOrNull { it.name == repeatRule }?.label.orEmpty(), modifier = Modifier.weight(1f))
                        Text("▾")
                    }
                    DropdownMenu(expanded = repeatMenu, onDismissRequest = { repeatMenu = false }) {
                        RepeatRule.entries.filter { it.name !in setOf("MONTHLY_DAY","MONTHLY_WEEKDAY","MONTHLY_LAST") }.forEach { rule ->
                            CompactMenuItem(
                                text = { Text(rule.label) },
                                onClick = {
                                    if (repeatRule != rule.name) { repeatDays = 0; repeatInterval = "1"; repeatEndMode = "NEVER" }
                                    repeatRule = rule.name
                                    customMode = false
                                    repeatMenu = false
                                    if (rule == RepeatRule.WEEKLY && repeatDays == 0)
                                        repeatDays = 1 shl (LocalDate.ofEpochDay(epochDay).dayOfWeek.value - 1)
                                    errors = errors - TaskField.DATE
                                },
                                modifier = Modifier.testTag("repeat-" + rule.name),
                            )
                        }
                        CompactMenuItem(text = { Text("Пользовательское…") }, onClick = {
                            repeatMenu = false
                            customOpen = true
                        }, modifier = Modifier.testTag("repeat-CUSTOM"))
                    }
                }
                if (customMode && repeatRule != "NONE") {
                    Text(customRepeatSummary(repeatRule, repeatInterval.toIntOrNull() ?: 1, repeatDays,
                        repeatEndMode, repeatUntil, repeatCount.toIntOrNull() ?: 0),
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("custom-repeat-summary"))
                    val preview = remember(repeatRule, repeatInterval, repeatDays, epochDay, repeatEndMode, repeatUntil, repeatCount) {
                        Recurrence.nextDates(repeatRule, repeatInterval.toIntOrNull() ?: 0, repeatDays,
                            LocalDate.ofEpochDay(epochDay), repeatUntil.takeIf { repeatEndMode == "DATE" },
                            repeatCount.toIntOrNull().takeIf { repeatEndMode == "COUNT" })
                    }
                    Text(preview.joinToString(" · ") { it.format(ruDate) }, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { customOpen = true }, modifier = Modifier.testTag("edit-custom-repeat")) { Text("Изменить график") }
                } else if (repeatRule != "NONE") {
                    OutlinedTextField(
                        value = repeatInterval,
                        onValueChange = { repeatInterval = it.filter { char -> char.isDigit() }.take(3) },
                        label = { Text("Интервал (1–999)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("repeat-interval"),
                    )
                    if (repeatRule == "WEEKLY") {
                        CompactWeekdays({ repeatDays and (1 shl it) != 0 },"repeat-day-") {
                            repeatDays = repeatDays xor (1 shl it)
                        }
                        Text("Дата задаёт начало серии. Задачи появляются в выбранные дни недели.")
                    }
                    if (repeatRule == "MONTHLY" || repeatRule == "YEARLY")
                        Text("Если числа нет в месяце, используется последний день.")
                    val endLabels = mapOf("NEVER" to "Бессрочно", "DATE" to "До даты включительно", "COUNT" to "После числа повторений")
                    Box(Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { endMenu = true }, modifier = Modifier.fillMaxWidth().testTag("repeat-end-menu")) {
                            Text(endLabels.getValue(repeatEndMode), Modifier.weight(1f))
                            Text("▾")
                        }
                        DropdownMenu(expanded = endMenu, onDismissRequest = { endMenu = false }) {
                            endLabels.forEach { (mode, label) ->
                                CompactMenuItem(text = { Text(label) }, onClick = {
                                    repeatEndMode = mode
                                    if (mode == "DATE" && repeatUntil < epochDay) repeatUntil = epochDay
                                    endMenu = false
                                    errors = errors - TaskField.DATE
                                }, modifier = Modifier.testTag("repeat-end-" + mode))
                            }
                        }
                    }
                    if (repeatEndMode == "DATE") {
                        OutlinedButton(onClick = {
                            datePicker = "UNTIL"
                        }, modifier = Modifier.fillMaxWidth().testTag("repeat-end-date")) {
                            Text("До " + LocalDate.ofEpochDay(repeatUntil).format(ruDate))
                        }
                    }
                    if (repeatEndMode == "COUNT") {
                        OutlinedTextField(value = repeatCount,
                            onValueChange = { repeatCount = it.filter(Char::isDigit).take(5) },
                            label = { Text("Число повторений (1–99999)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().testTag("repeat-end-count"), singleLine = true)
                    }
                    Text("Отменённые экземпляры учитываются в числе повторений. Индивидуально сохранённые экземпляры не удаляются при изменении серии.",
                        style = MaterialTheme.typography.bodySmall)
                }
                errors[TaskField.DATE]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            } else {
                Text("Редактируется только этот экземпляр серии")
            }
            HorizontalDivider()
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Дополнительно ▲" else "Дополнительно ▼")
            }
            if (expanded) {
                CapitalizedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "Описание",
                    modifier = Modifier.fillMaxWidth().testTag("task-description"),
                    minLines = 3,
                )
            } else if (description.isNotEmpty()) {
                Text("Описание заполнено", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.padding(bottom = 4.dp))
        }
    }

    if(reminderOpen) TaskReminderDialog(reminderOffsets,reminderMinute,priority,start.toIntOrNull(),
        onDismiss={ reminderOpen=false }) { offsets,minute ->
        reminderOffsets=offsets; reminderMinute=minute; reminderOpen=false
    }
    datePicker?.let { target ->
        CalendarDialog(LocalDate.ofEpochDay(if(target=="TASK") epochDay else maxOf(repeatUntil,epochDay)),
            emptyList(),java.time.LocalDateTime.now(),onSelect={ date ->
                if(target=="TASK") epochDay=date.toEpochDay() else repeatUntil=date.toEpochDay()
                errors=errors-TaskField.DATE; datePicker=null
            },onClose={ datePicker=null },minDate=if(target=="UNTIL") LocalDate.ofEpochDay(epochDay) else null,
            showTaskLegend=false)
    }
    timePicker?.let { target ->
        val now=java.time.LocalTime.now()
        val minute=if(target=="START") start.toIntOrNull() ?: now.hour*60+now.minute
            else end.toIntOrNull() ?: start.toIntOrNull() ?: now.hour*60+now.minute
        CompactTimeDialog(if(target=="START") "Начало задачи" else "Окончание задачи",minute,
            onDismiss={ timePicker=null }) { selected ->
            if(target=="START") { start=selected.toString(); errors=errors-TaskField.START_TIME }
            else { end=selected.toString(); errors=errors-TaskField.END_TIME }
            timePicker=null
        }
    }
    if (customOpen) {
        CustomRepeatDialog(LocalDate.ofEpochDay(epochDay), repeatRule, repeatInterval, repeatDays,
            repeatEndMode, repeatUntil, repeatCount, onDismiss = { customOpen = false }) { rule, interval, days, mode, until, count ->
            repeatRule = rule; repeatInterval = interval; repeatDays = days; repeatEndMode = mode
            repeatUntil = until; repeatCount = count; customMode = true; customOpen = false
            errors = errors - TaskField.DATE
        }
    }

    if (warning) {
        CompactDialog({ warning=false },header={ CompactTitle("Несохранённые изменения") },footer={
            CompactAction("Сохранить и выйти",{ save() },Modifier.fillMaxWidth(),filled=true)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                CompactAction("Продолжить",{ warning=false },Modifier.weight(1f))
                CompactAction("Не сохранять",{ warning=false; onClose() },Modifier.weight(1f),danger=true)
            }
        }) {
            Text("Сохранить изменения перед выходом?")
        }
    }
}
