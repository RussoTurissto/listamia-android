package com.listamia.app.ui.task

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.listamia.app.ui.theme.BrandWordmark
import com.listamia.app.ui.theme.readableHeadingColor
import com.listamia.app.ui.today.DiaryGlyph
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
import com.listamia.app.data.CategoryDefinition
import com.listamia.app.data.CategoryCatalog
import com.listamia.app.data.TaskEntity
import com.listamia.app.domain.TaskDraft
import com.listamia.app.domain.TaskChecklist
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
    attachmentCount: Int = 0,
    attachmentPage: (@Composable (String, () -> Unit) -> Unit)? = null,
    onOpenAttachments: () -> Unit = {},
    onDiscard: suspend () -> Unit = {},
    categories:List<CategoryDefinition> = CategoryCatalog.defaults,
    templates:List<com.listamia.app.data.TaskTemplate> = emptyList(),
    onSaveTemplate:(TaskDraft,String,(String?)->Unit)->Unit={_,_,done->done("Недоступно")},
    onDeleteTemplate:(String,(String?)->Unit)->Unit={_,done->done("Недоступно")},
    copyInitial: TaskEntity? = null,
) {
    val source = initial ?: copyInitial
    val scope = rememberCoroutineScope()
    var attachmentsOpen by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable(source?.id) { mutableStateOf(source?.title.orEmpty()) }
    var categoryName by rememberSaveable(source?.id) { mutableStateOf(source?.categoryKey().orEmpty()) }
    var epochDay by rememberSaveable(source?.id) {
        mutableStateOf(source?.dateEpochDay ?: defaultDate.toEpochDay())
    }
    var durationDays by rememberSaveable(source?.id){mutableStateOf(source?.durationDays?:0)}
    var priority by rememberSaveable(source?.id) { mutableStateOf(source?.priority ?: false) }
    var start by rememberSaveable(source?.id) { mutableStateOf(source?.startMinute?.toString().orEmpty()) }
    var end by rememberSaveable(source?.id) { mutableStateOf(source?.endMinute?.toString().orEmpty()) }
    var description by rememberSaveable(source?.id) { mutableStateOf(source?.description.orEmpty()) }
    var checklistData by rememberSaveable(source?.id) { mutableStateOf(source?.checklistData.orEmpty()) }
    var templatesOpen by rememberSaveable{mutableStateOf(false)}
    var checklistOpen by rememberSaveable { mutableStateOf(false) }
    var reminderOffsets by rememberSaveable(source?.id) { mutableStateOf(source?.reminderOffsets) }
    var reminderMinute by rememberSaveable(source?.id) { mutableStateOf(source?.reminderMinute) }
    var reminderOpen by rememberSaveable { mutableStateOf(false) }
    var repeatRule by rememberSaveable(source?.id) { mutableStateOf(source?.repeatRule ?: "NONE") }
    var repeatInterval by rememberSaveable(source?.id) { mutableStateOf((source?.repeatInterval ?: 1).toString()) }
    var repeatDays by rememberSaveable(source?.id) { mutableStateOf(source?.repeatDays ?: 0) }
    var repeatEndMode by rememberSaveable(source?.id) {
        mutableStateOf(if (source?.repeatUntilDay != null) "DATE" else if (source?.repeatCount != null) "COUNT" else "NEVER")
    }
    var repeatUntil by rememberSaveable(source?.id) { mutableStateOf(source?.repeatUntilDay ?: epochDay) }
    var repeatCount by rememberSaveable(source?.id) { mutableStateOf((source?.repeatCount ?: 10).toString()) }
    var customOpen by rememberSaveable { mutableStateOf(false) }
    var datePicker by rememberSaveable { mutableStateOf<String?>(null) }
    var timePicker by rememberSaveable { mutableStateOf<String?>(null) }
    var customMode by rememberSaveable(source?.id) { mutableStateOf(source?.repeatRule in setOf("MONTHLY_DAY", "MONTHLY_WEEKDAY", "MONTHLY_LAST") || (source?.repeatInterval ?: 1) > 1 || source?.repeatUntilDay != null || source?.repeatCount != null || Integer.bitCount(source?.repeatDays ?: 0) > 1) }
    var repeatPanel by rememberSaveable { mutableStateOf(false) }
    var warning by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var errors by remember { mutableStateOf(emptyMap<TaskField, String>()) }
    val scroll = rememberScrollState()
    val spacing = LocalDiarySpacing.current

    val draft = TaskDraft(
        id = initial?.id,
        title = title,
        category = TaskCategory.entries.firstOrNull { it.name == categoryName } ?: TaskCategory.PERSONAL.takeIf { CategoryCatalog.validId(categoryName) },
        customCategoryId=categoryName.takeIf(CategoryCatalog::validId),
        dateEpochDay = epochDay,
        durationDays=durationDays,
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
        checklistData=checklistData,
    )

    val dirty = initial?.let { draft != TaskDraft.from(it) } ?: (
        attachmentCount > 0 || title.isNotBlank() || categoryName.isNotEmpty() || priority ||
            epochDay != defaultDate.toEpochDay() || durationDays!=0 || start.isNotEmpty() ||
            end.isNotEmpty() || description.isNotBlank() || checklistData.isNotEmpty() || repeatRule != "NONE" || reminderOffsets!=null || reminderMinute!=null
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

    fun discard() {
        if (saving) return
        warning = false
        saving = true
        scope.launch {
            try {
                onDiscard()
                onClose()
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                errorMessage = error.localizedMessage ?: "Не удалось удалить временные вложения"
                scroll.animateScrollTo(scroll.maxValue)
            } finally {
                saving = false
            }
        }
    }

    if (attachmentsOpen && attachmentPage != null) {
        attachmentPage(title) { attachmentsOpen = false }
        return
    }

    fun requestClose() {
        if (!saving) {
            if (dirty) warning = true else discard()
        }
    }

    BackHandler { requestClose() }

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top+WindowInsetsSides.Horizontal))
                .padding(horizontal=12.dp)) {
                Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                    IconButton(onClick=::requestClose,modifier=Modifier.align(Alignment.CenterStart).testTag("editor-back")
                        .semantics{contentDescription="Назад"}) { DiaryGlyph("back",Modifier.size(23.dp)) }
                    BrandWordmark(Modifier.padding(horizontal=48.dp))
                    IconButton(onClick = { templatesOpen = true },
                        modifier = Modifier.align(Alignment.CenterEnd).testTag("open-templates")
                            .semantics { contentDescription = "Шаблоны задач" }) {
                        DiaryGlyph("list", Modifier.size(22.dp))
                    }
                }
                BrandWordmark(Modifier.fillMaxWidth().padding(bottom=6.dp),
                    color=MaterialTheme.colorScheme.onBackground,fontSize=30.sp,
                    text=if(copyInitial!=null)"Копия задачи" else if(initial==null)"Новая задача" else "Редактирование")
            }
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
            EditorPanel("Задача","list") {
                CapitalizedTextField(
                    value=title,onValueChange={title=it;errors=errors-TaskField.TITLE},label="Название задачи *",
                    modifier=Modifier.fillMaxWidth().padding(horizontal=8.dp,vertical=5.dp).testTag("task-title-input"),
                    isError=errors.containsKey(TaskField.TITLE),supportingText=errors[TaskField.TITLE],maxLines=3)
                FlowRow(Modifier.fillMaxWidth().padding(horizontal=10.dp),horizontalArrangement=Arrangement.spacedBy(6.dp),
                    verticalArrangement=Arrangement.spacedBy(0.dp)) {
                    Row(Modifier.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        DiaryGlyph("folder",Modifier.size(20.dp)); Text("Категория *",fontWeight=FontWeight.Medium)
                    }
                    CategoryCatalog.complete(categories).filter{!it.hidden||it.id==categoryName}.forEach{category->
                        FilterChip(selected=categoryName==category.id,onClick={categoryName=category.id;errors=errors-TaskField.CATEGORY},
                            label={Text(category.title)},
                            leadingIcon=if(category.builtIn) null else { { DiaryGlyph(category.icon,Modifier.size(18.dp),
                                category.color?.let{readableHeadingColor(Color(it),MaterialTheme.colorScheme.surface)}?:MaterialTheme.colorScheme.primary) } },
                            modifier=Modifier.heightIn(min=48.dp).testTag(when(category.id){"WORK"->"category-work";"PERSONAL"->"category-personal";else->"category-"+category.id}))
                    }
                    if(CategoryCatalog.complete(categories).none{!it.hidden||it.id==categoryName})
                        Text("Все категории скрыты. Откройте настройки категорий.",color=MaterialTheme.colorScheme.error)
                }
                errors[TaskField.CATEGORY]?.let{Text(it,Modifier.padding(horizontal=10.dp),color=MaterialTheme.colorScheme.error)}
            }
            EditorPanel("Расписание","calendar"){
                EditorRow("Дата",LocalDate.ofEpochDay(epochDay).format(ruDate),"calendar","task-date",selected=true){datePicker="TASK"}
                EditorDivider()
                EditorRow("Дата окончания",if(durationDays==0)"В тот же день" else LocalDate.ofEpochDay(epochDay+durationDays).format(ruDate),"calendar","task-end-date",
                    selected=durationDays>0,onClear=if(durationDays>0)({durationDays=0})else null){datePicker="FINISH"}
                if(durationDays>0)Text("Задача отображается во всех днях интервала.",Modifier.padding(horizontal=10.dp),style=MaterialTheme.typography.bodySmall)
                EditorDivider()
                EditorRow("Время начала",start.toIntOrNull()?.let(::readableTime)?:"Не задано","clock","start-time",
                    selected=start.isNotEmpty(),onClear=if(start.isNotEmpty()) ({start="";end="";errors=errors-TaskField.START_TIME-TaskField.END_TIME}) else null){timePicker="START"}
                EditorDivider()
                EditorRow("Время окончания",end.toIntOrNull()?.let(::readableTime)?:"Не задано","clock","end-time",
                    enabled=start.isNotEmpty(),selected=end.isNotEmpty(),
                    onClear=if(end.isNotEmpty()) ({end="";errors=errors-TaskField.END_TIME}) else null){timePicker="END"}
                errors[TaskField.START_TIME]?.let{Text(it,Modifier.padding(horizontal=10.dp),color=MaterialTheme.colorScheme.error)}
                errors[TaskField.END_TIME]?.let{Text(it,Modifier.padding(horizontal=10.dp),color=MaterialTheme.colorScheme.error)}
            }
            EditorPanel("Дополнительно","settings"){
                Row(Modifier.fillMaxWidth().padding(horizontal=10.dp).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    DiaryGlyph("star",Modifier.size(21.dp))
                    Text("Приоритетная задача",Modifier.weight(1f),fontWeight=FontWeight.Medium)
                    Switch(checked=priority,onCheckedChange={priority=it},modifier=Modifier.testTag("task-priority"))
                }
                EditorDivider()
                EditorRow("Напоминания",reminderSummary(reminderOffsets,reminderMinute),"bell","task-reminders",
                    selected=reminderOffsets!=null||reminderMinute!=null){reminderOpen=true}
                if(initial?.seriesId==null){
                    EditorDivider()
                    EditorRow("Повторение",if(customMode&&repeatRule!="NONE")"Пользовательское" else RepeatRule.entries.firstOrNull{it.name==repeatRule}?.label.orEmpty(),
                        "refresh",if(repeatPanel)"repeat-summary-row" else "repeat-menu",selected=repeatRule!="NONE"){
                        repeatPanel = true
                    }
                    if(customMode&&repeatRule!="NONE") Text(customRepeatSummary(repeatRule,repeatInterval.toIntOrNull()?:1,repeatDays,
                        repeatEndMode,repeatUntil,repeatCount.toIntOrNull()?:0),Modifier.padding(horizontal=10.dp,vertical=4.dp).testTag("custom-repeat-summary"),
                        style=MaterialTheme.typography.bodySmall)
                    errors[TaskField.DATE]?.let{Text(it,Modifier.padding(horizontal=10.dp),color=MaterialTheme.colorScheme.error)}
                }else Text("Редактируется только этот экземпляр серии",Modifier.padding(10.dp),style=MaterialTheme.typography.bodySmall)
            }
            EditorPanel("Подзадачи","list"){
                EditorRow("Чек-лист",if(checklistData.isEmpty())"Добавить" else TaskChecklist.summary(checklistData),
                    "list","open-checklist",selected=checklistData.isNotEmpty()){checklistOpen=true}
            }
            com.listamia.app.ui.text.RichTextEditor(value=description,onChange={description=it},enabled=true,label="Описание",capitalize=true,
                modifier=Modifier.fillMaxWidth().testTag("task-description"),minLines=3)
            if (initial == null && attachmentPage != null) {
                CompactAction(if (attachmentCount == 0) "📎 Вложения" else "📎 Вложения ($attachmentCount)",
                    { onOpenAttachments(); attachmentsOpen = true },
                    Modifier.fillMaxWidth().testTag("draft-attachments"), enabled = !saving)
            }
            errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.padding(bottom = 4.dp))
        }
    }

    if(templatesOpen) TemplateDialog(templates,draft,initial==null,{templatesOpen=false},onApply={template->
        val d=template.draftFor(epochDay)
        title=d.title;categoryName=d.customCategoryId?:d.category?.name.orEmpty();priority=d.priority
        start=d.startMinute?.toString().orEmpty();end=d.endMinute?.toString().orEmpty();durationDays=d.durationDays
        description=d.description;checklistData=d.checklistData;reminderOffsets=d.reminderOffsets;reminderMinute=d.reminderMinute
        repeatRule=d.repeatRule;repeatInterval=d.repeatInterval.toString();repeatDays=d.repeatDays
        repeatEndMode=if(d.repeatUntilDay!=null)"DATE" else if(d.repeatCount!=null)"COUNT" else "NEVER"
        repeatUntil=d.repeatUntilDay?:epochDay;repeatCount=(d.repeatCount?:10).toString()
        customMode=d.repeatRule in setOf("MONTHLY_DAY","MONTHLY_WEEKDAY","MONTHLY_LAST")||d.repeatInterval>1||d.repeatUntilDay!=null||d.repeatCount!=null||Integer.bitCount(d.repeatDays)>1
        errors=emptyMap();errorMessage=null;templatesOpen=false
    },onSave=onSaveTemplate,onDelete=onDeleteTemplate)
    if(checklistOpen) ChecklistEditorDialog(checklistData,allowCompletion=repeatRule=="NONE",
        onDismiss={checklistOpen=false},onApply={checklistData=it;checklistOpen=false})
    if(repeatPanel && !customOpen && datePicker==null) {
        var repeatMenu by remember { mutableStateOf(false) }
        var endMenu by remember { mutableStateOf(false) }
        CompactDialog(onDismiss={repeatPanel = false},header={CompactTitle("Повторение")},footer={
            CompactAction("Готово",{repeatPanel = false},Modifier.fillMaxWidth().testTag("repeat-done"),filled=true)
        }) {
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
                            repeatPanel = false
                            customOpen = true
                        }, modifier = Modifier.testTag("repeat-CUSTOM"))
                    }
                }
                if (customMode && repeatRule != "NONE") {
                    Text(customRepeatSummary(repeatRule, repeatInterval.toIntOrNull() ?: 1, repeatDays,
                        repeatEndMode, repeatUntil, repeatCount.toIntOrNull() ?: 0),
                        style = MaterialTheme.typography.bodyMedium)
                    val preview = remember(repeatRule, repeatInterval, repeatDays, epochDay, repeatEndMode, repeatUntil, repeatCount) {
                        Recurrence.nextDates(repeatRule, repeatInterval.toIntOrNull() ?: 0, repeatDays,
                            LocalDate.ofEpochDay(epochDay), repeatUntil.takeIf { repeatEndMode == "DATE" },
                            repeatCount.toIntOrNull().takeIf { repeatEndMode == "COUNT" })
                    }
                    Text(preview.joinToString(" · ") { it.format(ruDate) }, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { repeatPanel=false; customOpen = true }, modifier = Modifier.testTag("edit-custom-repeat")) { Text("Изменить график") }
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

        }
    }
    if(reminderOpen) TaskReminderDialog(reminderOffsets,reminderMinute,priority,start.toIntOrNull(),
        onDismiss={ reminderOpen=false }) { offsets,minute ->
        reminderOffsets=offsets; reminderMinute=minute; reminderOpen=false
    }
    datePicker?.let { target ->
        CalendarDialog(LocalDate.ofEpochDay(when(target){"TASK"->epochDay;"FINISH"->epochDay+durationDays;else->maxOf(repeatUntil,epochDay)}),
            emptyList(),java.time.LocalDateTime.now(),onSelect={ date ->
                when(target){
                    "TASK"->epochDay=date.toEpochDay()
                    "FINISH"->{val days=date.toEpochDay()-epochDay;if(days in 0..366)durationDays=days.toInt() else errorMessage="Интервал не должен превышать 366 дней"}
                    else->repeatUntil=date.toEpochDay()
                }
                errors=errors-TaskField.DATE; datePicker=null
            },onClose={ datePicker=null },minDate=if(target=="UNTIL"||target=="FINISH") LocalDate.ofEpochDay(epochDay) else null,
            showTaskLegend=false)
    }
    timePicker?.let { target ->
        val now=java.time.LocalTime.now()
        val minute=if(target=="START") start.toIntOrNull() ?: now.hour*60+now.minute
            else end.toIntOrNull() ?: start.toIntOrNull() ?: now.hour*60+now.minute
        CompactTimeDialog(if(target=="START") "Начало задачи" else "Окончание задачи",minute,
            onDismiss={ timePicker=null }) { selected ->
            if(target=="START") { start=selected.toString(); errors=errors-TaskField.START_TIME }
            else { end=selected.toString(); errors=errors-TaskField.END_TIME
                if(durationDays==0 && start.toIntOrNull()?.let{selected<it}==true)durationDays=1
            }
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
                CompactAction("Не сохранять",{ discard() },Modifier.weight(1f),danger=true)
            }
        }) {
            Text("Сохранить изменения перед выходом?")
        }
    }
}

@Composable
private fun EditorPanel(title:String,icon:String,content:@Composable androidx.compose.foundation.layout.ColumnScope.()->Unit){
    val scheme=MaterialTheme.colorScheme
    val shape=RoundedCornerShape(12.dp)
    val light=scheme.surface.luminance()>.5f
    val heading=if(light) Color(0xFFE3E3BC) else Color(0xFF424C35)
    Column(Modifier.fillMaxWidth().clip(shape).background(scheme.surface).border(1.dp,scheme.outlineVariant,shape)){
        Row(Modifier.fillMaxWidth().background(heading).padding(horizontal=12.dp,vertical=7.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
            val ink=readableHeadingColor(scheme.onSurface,heading)
            DiaryGlyph(icon,Modifier.size(20.dp),ink)
            Text(title,fontWeight=FontWeight.Bold,color=ink,style=MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.fillMaxWidth().padding(bottom=3.dp),content=content)
    }
}
@Composable
private fun EditorDivider(){
    HorizontalDivider(Modifier.padding(horizontal=10.dp),color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.65f))
}
@Composable
private fun EditorRow(title:String,value:String,icon:String,tag:String,enabled:Boolean=true,selected:Boolean=false,
    onClear:(()->Unit)?=null,onClick:()->Unit){
    val scheme=MaterialTheme.colorScheme
    val color=if(enabled)scheme.onSurface else scheme.onSurfaceVariant.copy(alpha=.65f)
    val valueColor=if(selected)readableHeadingColor(scheme.primary,scheme.surface) else scheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically){
        Row(Modifier.weight(1f).heightIn(min=48.dp).clickable(enabled=enabled,onClick=onClick).testTag(tag).padding(horizontal=4.dp,vertical=6.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
            DiaryGlyph(icon,Modifier.size(20.dp),color)
            Text(title,Modifier.weight(1f),color=color,fontWeight=FontWeight.Medium,style=MaterialTheme.typography.bodyMedium)
            Text(value,Modifier.weight(1f),color=valueColor,textAlign=TextAlign.End,style=MaterialTheme.typography.bodyMedium)
            if(enabled)DiaryGlyph("chevron",Modifier.size(14.dp),scheme.onSurfaceVariant)
        }
        if(onClear!=null) IconButton(onClick=onClear,modifier=Modifier.size(48.dp).semantics{contentDescription="Сбросить "+title}){
            DiaryGlyph("close",Modifier.size(15.dp))
        }
    }
}
