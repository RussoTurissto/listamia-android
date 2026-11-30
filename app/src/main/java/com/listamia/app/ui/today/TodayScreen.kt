package com.listamia.app.ui.today

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import com.listamia.app.ui.theme.Appearance
import com.listamia.app.ui.theme.NotebookText
import com.listamia.app.ui.theme.NotebookHeading
import com.listamia.app.ui.theme.NotebookPlaceholder
import com.listamia.app.ui.theme.NotebookPage
import com.listamia.app.ui.theme.NotebookMeta
import com.listamia.app.ui.theme.LocalNotebookPitch
import com.listamia.app.ui.theme.notebookRows
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.style.Hyphens
import com.listamia.app.ui.theme.notebookInk
import com.listamia.app.ui.theme.wrapTaskLines
import com.listamia.app.ui.theme.hyphenPaint
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.listamia.app.ui.theme.HeadingSection
import com.listamia.app.ui.theme.headingColor
import com.listamia.app.ui.theme.alignedStyle
import com.listamia.app.ui.theme.notebookTextStyle
import com.listamia.app.ui.theme.DiaryBanner
import com.listamia.app.ui.theme.DiaryHeaderPhoto
import com.listamia.app.ui.theme.HeaderChoice
import com.listamia.app.ui.theme.PaperChoice
import com.listamia.app.ui.theme.headerTransitionHeight
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material3.IconButton
import com.listamia.app.ui.theme.BrandWordmark
import com.listamia.app.ui.theme.readableHeadingColor
import com.listamia.app.domain.TaskUrgency
import com.listamia.app.domain.TaskChecklist
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.material3.ButtonDefaults
import com.listamia.app.ui.theme.diarySheet
import com.listamia.app.ui.theme.DiaryStyle
import com.listamia.app.ui.theme.LocalAppearance
import com.listamia.app.ui.theme.LocalDiarySpacing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import android.os.Bundle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.listamia.app.data.taskAttachmentOwner
import com.listamia.app.data.dayAttachmentOwner
import com.listamia.app.data.TaskCategory
import com.listamia.app.data.CategoryDefinition
import com.listamia.app.data.CategoryCatalog
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import com.listamia.app.domain.DaySection
import com.listamia.app.domain.TaskDraft
import com.listamia.app.domain.TaskRules
import com.listamia.app.ui.task.TaskEditorScreen
import com.listamia.app.ui.theme.CardPaper
import com.listamia.app.ui.theme.MutedInk
import com.listamia.app.ui.theme.Paper
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Preserve editing/detail state across orientation and system-font configuration changes.
private val taskSnapshotSaver = Saver<TaskEntity?, Bundle>(
    save = { task -> task?.let {
        Bundle().apply {
            putString("id", it.id); putLong("day", it.dateEpochDay); putString("title", it.title)
            putString("moveHistory",it.moveHistory); putInt("durationDays",it.durationDays); putString("category", it.category.name); putString("customCategoryId",it.customCategoryId); putBoolean("priority", it.priority)
            putString("status", it.status.name); putInt("start", it.startMinute ?: -1)
            putInt("end", it.endMinute ?: -1); putString("description", it.description)
            putLong("created", it.createdAtEpochMillis); putLong("updated", it.updatedAtEpochMillis)
            putString("repeat", it.repeatRule); putInt("interval", it.repeatInterval)
            putInt("days", it.repeatDays); putString("series", it.seriesId)
            if (it.occurrenceDay != null) putLong("occurrence", it.occurrenceDay)
            putBoolean("cancelled", it.cancelled)
            it.repeatUntilDay?.let { day -> putLong("repeatUntilDay", day) }
            it.repeatCount?.let { count -> putInt("repeatCount", count) }
            putString("reminderOffsets",it.reminderOffsets)
            putString("checklistData",it.checklistData)
            it.reminderMinute?.let { minute -> putInt("reminderMinute",minute) }
        }
    } },
    restore = { saved ->
        TaskEntity(
            id = requireNotNull(saved.getString("id")), dateEpochDay = saved.getLong("day"),
            title = saved.getString("title").orEmpty(), category = TaskCategory.valueOf(requireNotNull(saved.getString("category"))),
            customCategoryId=saved.getString("customCategoryId"),
            durationDays=saved.getInt("durationDays"),moveHistory=saved.getString("moveHistory").orEmpty(),
            priority = saved.getBoolean("priority"), status = TaskStatus.valueOf(requireNotNull(saved.getString("status"))),
            startMinute = saved.getInt("start").takeIf { it >= 0 }, endMinute = saved.getInt("end").takeIf { it >= 0 },
            description = saved.getString("description").orEmpty(), createdAtEpochMillis = saved.getLong("created"),
            updatedAtEpochMillis = saved.getLong("updated"), repeatRule = saved.getString("repeat") ?: "NONE",
            repeatInterval = saved.getInt("interval", 1), repeatDays = saved.getInt("days"),
            seriesId = saved.getString("series"), occurrenceDay = if (saved.containsKey("occurrence")) saved.getLong("occurrence") else null,
            cancelled = saved.getBoolean("cancelled"),
            repeatUntilDay = if (saved.containsKey("repeatUntilDay")) saved.getLong("repeatUntilDay") else null,
            repeatCount = if (saved.containsKey("repeatCount")) saved.getInt("repeatCount") else null,
            reminderOffsets=saved.getString("reminderOffsets"),
            checklistData=saved.getString("checklistData").orEmpty(),
            reminderMinute=if(saved.containsKey("reminderMinute")) saved.getInt("reminderMinute") else null,
        )
    },
)

private val dayFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru"))
private fun formatTime(minute: Int): String = "%d:%02d".format(Locale.ROOT, minute / 60, minute % 60)
private fun categoryLabel(value: TaskCategory): String = when (value) {
    TaskCategory.WORK -> "Работа"
    TaskCategory.PERSONAL -> "Личные"
}
@Composable
private fun statusColor(status: TaskStatus): Color = when(status) {
    TaskStatus.DONE -> if (Paper.luminance() > .5f) Color(0xFF357A49) else Color(0xFF91C9A0)
    TaskStatus.NOT_DONE -> MaterialTheme.colorScheme.error
    TaskStatus.MISSED -> MutedInk
    TaskStatus.PLANNED -> MaterialTheme.colorScheme.primary
}
private fun TaskCategory.headingSection() = if (this == TaskCategory.WORK) HeadingSection.WORK else HeadingSection.PERSONAL

private fun statusLabel(value: TaskStatus): String = when (value) {
    TaskStatus.PLANNED -> "Запланирована"
    TaskStatus.DONE -> "Выполнена"
    TaskStatus.NOT_DONE -> "Не выполнена"
    TaskStatus.MISSED -> "Пропущена"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(viewModel: TodayViewModel, modifier: Modifier = Modifier,
    appearance: Appearance = Appearance(), onAppearanceChange: (Appearance) -> Unit = {},
    onStatusBarLight: (Boolean) -> Unit = {}) {
    val spacing = LocalDiarySpacing.current
    val pageScroll = rememberScrollState()
    var headerHeightPx by remember { mutableStateOf(0) }
    val statusHeightPx = WindowInsets.statusBars.getTop(LocalDensity.current)
    val pinAt = (headerHeightPx - statusHeightPx).coerceAtLeast(0)
    val calendarPinned = headerHeightPx > 0 && pageScroll.value >= pinAt
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var weekly by rememberSaveable { mutableStateOf(false) }
    var showStatistics by rememberSaveable { mutableStateOf(false) }
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val searchState = rememberSaveableStateHolder()
    val pageMotion = remember { Animatable(1f) }
    var previousPage by remember { mutableStateOf(selectedDate) }
    var pageDirection by remember { mutableStateOf(1f) }
    LaunchedEffect(selectedDate, appearance.animations) {
        val changed = previousPage != selectedDate
        if (changed) pageDirection = if (selectedDate > previousPage) 1f else -1f
        previousPage = selectedDate
        if (changed && appearance.animations) {
            pageMotion.snapTo(0f)
            pageMotion.animateTo(1f, tween(180))
        } else pageMotion.snapTo(1f)
    }
    val observedTasks by viewModel.tasks.collectAsStateWithLifecycle()
    val tasks = observedTasks.filter { selectedDate.toEpochDay() in it.dateEpochDay..it.endDay() }
    val overdue by viewModel.overdue.collectAsStateWithLifecycle()
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val storedTemplates by viewModel.templates.collectAsStateWithLifecycle()
    val storedCategories by viewModel.categories.collectAsStateWithLifecycle()
    val categories=CategoryCatalog.complete(storedCategories)
    val clock by viewModel.clock.collectAsStateWithLifecycle()
    val weekEntries = remember(rows, selectedDate, clock) { weekTasks(rows, selectedDate, clock) }
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val noteEdits by viewModel.noteEdits.collectAsStateWithLifecycle()
    val allAttachments by viewModel.attachments.collectAsStateWithLifecycle()
    val attachmentOwners = remember(allAttachments) { allAttachments.map { it.owner }.toSet() }
    var attachmentOwner by rememberSaveable { mutableStateOf<String?>(null) }
    var attachmentTitle by rememberSaveable { mutableStateOf("") }
    fun openAttachments(owner: String, title: String) {
        viewModel.clearAttachmentMessage()
        attachmentTitle = title
        attachmentOwner = owner
    }
    var noteDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var showCalendar by remember { mutableStateOf(false) }
    var savedNotice by remember { mutableStateOf(false) }
    var noticeCount by remember { mutableStateOf(0) }
    LaunchedEffect(noticeCount) {
        if (noticeCount > 0) {
            savedNotice = true
            delay(if (appearance.animations) 1850 else 2000) // Preserve the two-second notice.
            savedNotice = false
        }
    }
    var editMode by rememberSaveable { mutableStateOf(false) }
    var draftOwner by rememberSaveable { mutableStateOf("draft:" + java.util.UUID.randomUUID()) }
    LaunchedEffect(Unit) {
        try {
            viewModel.cleanAbandonedDrafts(draftOwner)
        } catch (error: java.io.IOException) {
            android.util.Log.w("Listamia", "Unable to clean an abandoned attachment", error)
        }
    }
    var editTask by rememberSaveable(stateSaver = taskSnapshotSaver) { mutableStateOf<TaskEntity?>(null) }
    var copyInitial by rememberSaveable(stateSaver = taskSnapshotSaver) { mutableStateOf<TaskEntity?>(null) }
    val taskUndo by viewModel.taskUndo.collectAsStateWithLifecycle()
    LaunchedEffect(taskUndo) { taskUndo?.let { token -> delay(if (token.returnDay != null) 8000 else 30000); viewModel.clearTaskUndo(token) } }
    var detailTask by rememberSaveable(stateSaver = taskSnapshotSaver) { mutableStateOf<TaskEntity?>(null) }
    var statusTask by remember { mutableStateOf<TaskEntity?>(null) }
    var deleteTask by remember { mutableStateOf<TaskEntity?>(null) }
    var showOverdue by remember { mutableStateOf(false) }
    var moveTasks by remember{mutableStateOf<List<TaskEntity>>(emptyList())}
    var feedback by remember { mutableStateOf<String?>(null) }
    var feedbackSequence by remember { mutableStateOf(0) }
    val reminderNavigation by viewModel.reminderNavigation.collectAsStateWithLifecycle()
    LaunchedEffect(reminderNavigation,editMode) {
        reminderNavigation?.let { nav ->
            // Do not discard an unsaved task editor. Leave its draft open until the user closes it.
            if(!editMode) {
                showSettings=false; showStatistics=false; showSearch=false; attachmentOwner=null; noteDay=null
                showCalendar=false; weekly=false; statusTask=null; deleteTask=null; showOverdue=false
                viewModel.chooseDate(LocalDate.ofEpochDay(nav.day)); detailTask=nav.task
                viewModel.consumeReminderNavigation()
            }
        }
    }
    LaunchedEffect(feedbackSequence) {
        if (feedbackSequence > 0) { delay(2000); feedback = null }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay((60_000L - System.currentTimeMillis() % 60_000L).coerceAtLeast(1L))
                viewModel.refreshOverdue()
            }
        }
    }

    fun notify(message: String) {
        feedback = message
        feedbackSequence++
    }

    fun changeStatus(task: TaskEntity, newStatus: TaskStatus) {
        if (task.status == newStatus) return
        viewModel.changeStatus(task, newStatus, ::notify)
    }

    val photoVisible = appearance.header != HeaderChoice.NONE
    val mainVisible = !showSettings && !showStatistics && attachmentOwner == null && noteDay == null && !showSearch && !editMode
    val lightPaper = Paper.luminance() > .5f
    SideEffect { onStatusBarLight(if (mainVisible && photoVisible && !calendarPinned) false else lightPaper) }

    if (showSettings) {
        SettingsScreen(appearance, onAppearanceChange, onClose = { showSettings = false },
            onStatistics = { showSettings = false; showStatistics = true },categories=categories,onSaveCategories=viewModel::saveCategories)
        return
    }
    if (showStatistics) {
        StatisticsScreen(rows, clock, selectedDate, onClose = { showStatistics = false },categories=categories)
        return
    }
    @Composable
    fun AttachmentsPage(owner: String, title: String, close: () -> Unit) {
        val busy by viewModel.attachmentBusy.collectAsStateWithLifecycle()
        val message by viewModel.attachmentMessage.collectAsStateWithLifecycle()
        AttachmentScreen(
            title = title,
            items = allAttachments.filter { it.owner == owner },
            busy = busy, message = message,
            onAdd = { viewModel.addAttachments(owner, it) },
            onCapture = { uri, file -> viewModel.addAttachments(owner, listOf(uri), file) },
            onRename = viewModel::renameAttachment,
            onRemove = viewModel::removeAttachment,
            uriFor = viewModel::attachmentUri,
            onClose = close,
        )
    }
    val owner = attachmentOwner
    if (owner != null) {
        AttachmentsPage(owner, attachmentTitle) { attachmentOwner = null }
        return
    }
    val openedNote = noteDay
    if (openedNote != null) {
        val draft = noteEdits[openedNote]
        val stored = notes?.firstOrNull { it.dateEpochDay == openedNote }
        DailyNoteScreen(
            day = openedNote,
            text = draft?.text ?: stored?.content.orEmpty(),
            loaded = notes != null || draft != null,
            saving = draft?.saving == true,
            error = draft?.error,
            onChange = { viewModel.saveNote(openedNote, it) },
            attachmentCount = allAttachments.count { it.owner == dayAttachmentOwner(openedNote) },
            onAttachments = { openAttachments(dayAttachmentOwner(openedNote), "Заметки дня") },
            onClose = { noteDay = null },
            onNavigate = { day -> noteDay = day; viewModel.chooseDate(LocalDate.ofEpochDay(day)); weekly = false },
        )
        return
    }
    if (showSearch) {
        searchState.SaveableStateProvider("diary-search") {
        SearchScreen(
            rows = rows, notes = notes.orEmpty(), clock = clock, categories=categories,
            onClose = { showSearch = false },
            onTask = {
                showSearch = false
                weekly = false
                viewModel.chooseDate(LocalDate.ofEpochDay(it.dateEpochDay))
                detailTask = it
            },
            onNote = {
                showSearch = false
                viewModel.chooseDate(LocalDate.ofEpochDay(it.dateEpochDay))
                noteDay = it.dateEpochDay
            },
        )
        }
        return
    }

    if (editMode) {
        TaskEditorScreen(
            initial = editTask,
            copyInitial = copyInitial,
            attachmentCount = allAttachments.count { it.owner == draftOwner },
            attachmentPage = if (editTask != null) null else { title, close ->
                AttachmentsPage(draftOwner, title.ifBlank { "Новая задача" }, close)
            },
            onOpenAttachments = viewModel::clearAttachmentMessage,
            onDiscard = { if (editTask == null) viewModel.discardDraftAttachments(draftOwner) },
            categories=categories,templates=storedTemplates,onSaveTemplate=viewModel::saveTemplate,onDeleteTemplate=viewModel::deleteTemplate,
            defaultDate = selectedDate,
            onSave = { draft, done ->
                viewModel.save(draft, editTask, draftOwner.takeIf { editTask == null }) { error ->
                    done(error)
                    if (error == null) { weekly = false; noticeCount++ }
                }
            },
            onClose = { editMode = false; editTask = null; copyInitial = null },
        )
        return
    }

    Box(modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Paper,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    draftOwner = "draft:" + java.util.UUID.randomUUID()
                    editTask = null
                    copyInitial = null
                    editMode = true
                },
                modifier = Modifier.testTag("create-task"),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Text("+", style = MaterialTheme.typography.headlineMedium) }
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .consumeWindowInsets(inner)
                .verticalScroll(pageScroll),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            val headerText = if (photoVisible) Color.White else MaterialTheme.colorScheme.primary
            Box(Modifier.fillMaxWidth().onSizeChanged { headerHeightPx = it.height }.testTag("edge-to-edge-diary-header")) {
                if (photoVisible) DiaryHeaderPhoto(appearance.header, Modifier.matchParentSize(), headerTransitionHeight(appearance.headerHeight))
                Column(Modifier.fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(horizontal = spacing.horizontal)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        BoxWithConstraints(Modifier.weight(1f),contentAlignment=Alignment.CenterStart) {
                            val scale=LocalDensity.current.fontScale
                            BrandWordmark(Modifier.testTag("diary-wordmark"),color=headerText,
                                fontSize=minOf(24f,maxWidth.value/(4.0f*scale)).sp)
                        }
                        Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                            IconButton(onClick={showSearch=true},modifier=Modifier.size(48.dp).testTag("open-search")
                                .semantics{contentDescription="Поиск"}) {
                                DiaryGlyph("search",Modifier.size(25.dp),headerText)
                            }
                        }
                        Box(Modifier.weight(1f),contentAlignment=Alignment.CenterEnd) {
                            IconButton(onClick={showSettings=true},modifier=Modifier.size(48.dp).testTag("open-settings")
                                .semantics{contentDescription="Настройки"}) {
                                DiaryGlyph("settings",Modifier.size(25.dp),headerText)
                            }
                        }
                    }
                    if (photoVisible) Spacer(Modifier.height(headerTransitionHeight(appearance.headerHeight)))
                }
            }
            Column(Modifier.fillMaxWidth()
                .zIndex(2f)
                .offset { IntOffset(0, (pageScroll.value - pinAt).coerceAtLeast(0)) }
                .background(Paper)
                .testTag("sticky-calendar")
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)) {
            WeekNavigation(selectedDate, clock.toLocalDate(), weekEntries, onSelect = { viewModel.chooseDate(it); weekly = false },
                onCalendar = { showCalendar = true }, onOverview = { weekly = !weekly })
            if (selectedDate != clock.toLocalDate()) {
                val light = Paper.luminance() > .5f
                Surface(onClick = { viewModel.chooseDate(LocalDate.now()); weekly = false },
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 2.dp)
                        .testTag("today-button"),
                    shape = RoundedCornerShape(14.dp),
                    color = if(light) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = .65f),
                    contentColor = if(light) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimaryContainer,
                    border = BorderStroke(1.dp, if(light) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary.copy(alpha = .65f)),
                    shadowElevation = if(light) 0.dp else 2.dp) {
                    Row(Modifier.heightIn(min = 40.dp).padding(horizontal = 14.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                        DiaryGlyph("calendar", Modifier.size(19.dp), MaterialTheme.colorScheme.primary)
                        Text("К текущей дате", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center)
                    }
                }
            }
            }
            if (overdue.isNotEmpty()) {
                OutlinedButton(
                    onClick = { showOverdue = true },
                    modifier = Modifier.fillMaxWidth().testTag("overdue-tasks"),
                ) { Text("Невыполненные за прошлые дни: ${overdue.size}", textAlign = TextAlign.Center) }
            }
            Column(Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(start = 6.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)) {
            if (weekly) {
                WeekAgenda(selectedDate, weekEntries, onDay = { viewModel.chooseDate(it); weekly = false },
                    onOpen = { viewModel.chooseDate(LocalDate.ofEpochDay(it.dateEpochDay)); detailTask = it })
            } else {
            NotebookPage(Modifier.fillMaxWidth().graphicsLayer {
                val progress = pageMotion.value
                alpha = 0.88f + 0.12f * progress
                translationX = 8.dp.toPx() * pageDirection * (1f - progress)
            }.testTag("notebook-page")) {
            TaskSection(
                title = "Приоритетные",
                categories=categories,
                placeholder = "Пока нет приоритетных задач",
                tasks = TaskRules.forSection(tasks, DaySection.PRIORITY),
                onOpen = { detailTask = it },
                onToggle = { changeStatus(it, if (it.status == TaskStatus.DONE) TaskStatus.PLANNED else TaskStatus.DONE) },
                onPickStatus = { statusTask = it },
                now = clock,
                attachmentOwners = attachmentOwners,
                onAttachments = { openAttachments(taskAttachmentOwner(it.id), it.title) },
            )
            categories.forEach { category ->
                val sectionTasks=TaskRules.forCategory(tasks,category.id)
                if(!category.hidden||sectionTasks.isNotEmpty()){
                    TaskSection(
                        title=category.title,
                        placeholder=when(category.id){"WORK"->"Пока нет рабочих задач";"PERSONAL"->"Пока нет личных задач";else->"Пока нет задач"},
                        tasks=sectionTasks,onOpen={detailTask=it},
                        onToggle={changeStatus(it,if(it.status==TaskStatus.DONE)TaskStatus.PLANNED else TaskStatus.DONE)},
                        onPickStatus={statusTask=it},now=clock,attachmentOwners=attachmentOwners,
                        onAttachments={openAttachments(taskAttachmentOwner(it.id),it.title)},
                        category=category,categories=categories,
                    )
                }
            }
            Card(
                shape = RoundedCornerShape(if (appearance.style == DiaryStyle.NOTEBOOK) 4.dp else 18.dp),
                colors = CardDefaults.cardColors(containerColor = if (appearance.style == DiaryStyle.NOTEBOOK) Color.Transparent else CardPaper),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val pitch = LocalNotebookPitch.current
                Column(Modifier.padding(if (pitch > 0) 0.dp else spacing.card),
                    verticalArrangement = Arrangement.spacedBy(if (pitch > 0) 0.dp else spacing.gap)) {
                    NotebookHeading("Заметки дня")
                    val epoch = selectedDate.toEpochDay()
                    val note = noteEdits[epoch]?.text ?: notes?.firstOrNull { it.dateEpochDay == epoch }?.content.orEmpty()
                    val noteClick = Modifier.fillMaxWidth().clickable(enabled = notes != null) { noteDay = epoch }
                        .testTag("open-note")
                    if (notes != null && note.isNotBlank()) {
                        com.listamia.app.ui.theme.RichNotebookText(note, noteClick)
                    } else NotebookPlaceholder(if (notes == null) "Загрузка…" else "Пока нет заметок", noteClick)
                    val fileCount = allAttachments.count { it.owner == dayAttachmentOwner(epoch) }
                    if (fileCount > 0) NotebookMeta("Вложения: $fileCount", Modifier.clickable { openAttachments(dayAttachmentOwner(epoch), "Заметки дня") })
                }
            }
            }
            }
            }
            Spacer(Modifier.height(72.dp))
        }
    }
        if (calendarPinned) Box(Modifier.align(Alignment.TopCenter).fillMaxWidth()
            .background(Paper).windowInsetsTopHeight(WindowInsets.statusBars))

        AnimatedVisibility(
            visible = savedNotice || feedback != null || taskUndo?.returnDay != null,
            enter = fadeIn(tween(if (appearance.animations) 150 else 0)),
            exit = fadeOut(tween(if (appearance.animations) 150 else 0)),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.widthIn(max=340.dp).padding(horizontal=12.dp).testTag(if (feedback == null) "task-saved-notice" else "feedback-notice").semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                val token = taskUndo
                if (token?.returnDay != null && feedback == null && !savedNotice) {
                    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Задачи перенесены", Modifier.weight(1f), color = MaterialTheme.colorScheme.onPrimaryContainer)
                        TextButton(onClick = { viewModel.undoTaskAction(token) { error -> notify(error ?: "Перенос отменён") } },
                            modifier = Modifier.testTag("undo-task-move")) { Text("Отменить") }
                    }
                } else Text(feedback ?: "✓  Задача сохранена", color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
    }
    if (showCalendar) {
        CalendarDialog(selectedDate, rows, clock,
            onSelect = { viewModel.chooseDate(it); showCalendar = false },
            onClose = { showCalendar = false })
    }

    detailTask?.let { shown ->
        val task = tasks.firstOrNull { it.id == shown.id } ?: shown
        val count = allAttachments.count { it.owner == taskAttachmentOwner(task.id) }
        val taskCategory=CategoryCatalog.lookup(categories,task.categoryKey())
        val taskCategoryColor=taskCategory?.color?.let{readableHeadingColor(Color(it),Paper)}?:headingColor(task.category.headingSection())
        CompactDialog(onDismiss={ detailTask=null },header={ CompactTitle("Задача") },footer={
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                CompactAction(if(task.seriesId!=null) "Эту задачу" else "Редактировать",
                    { detailTask=null; editTask=task; editMode=true },Modifier.weight(2f).testTag("edit-task"),filled=true)
                CompactAction("Удалить",{ detailTask=null; deleteTask=task },Modifier.weight(1f).testTag("delete-task"),danger=true)
            }
            if(task.seriesId!=null) CompactAction("Редактировать всю серию",{
                val series=viewModel.seriesFor(task)
                if(series!=null){ detailTask=null; editTask=series; editMode=true } else notify("Серия больше не существует")
            },Modifier.fillMaxWidth().testTag("edit-series"))
        }) {
            NotebookText(task.title,Modifier.fillMaxWidth(),style=MaterialTheme.typography.titleMedium,
                color=if(task.priority) taskCategoryColor else Color.Unspecified)
            FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),
                verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    taskCategory?.let{DiaryGlyph(it.icon,Modifier.size(18.dp),taskCategoryColor)}
                    Text(taskCategory?.title?:categoryLabel(task.category),color=taskCategoryColor)
                }
                Text(statusLabel(task.status),color=statusColor(task.status),fontWeight=FontWeight.Medium)
                if(task.priority) Text("★ Приоритетная",color=if(Paper.luminance()>.5f) Color(0xFF8A6410) else Color(0xFFFFD54F))
            }
            Text(LocalDate.ofEpochDay(task.dateEpochDay).format(dayFormatter)+(if(task.durationDays>0)" — "+LocalDate.ofEpochDay(task.endDay()).format(dayFormatter) else "")+
                (task.startMinute?.let { " · "+formatTime(it)+(task.endMinute?.let { end -> " — "+formatTime(end) } ?: "") } ?: ""))
            if(task.seriesId!=null) Text("Повторяющаяся задача",color=MutedInk,style=MaterialTheme.typography.bodySmall)
            if(task.description.isNotBlank()) {
                HorizontalDivider()
                com.listamia.app.ui.theme.RichNotebookText(task.description,Modifier.fillMaxWidth())
            }
            if(task.checklistData.isNotEmpty()){
                HorizontalDivider()
                val items=remember(task.checklistData){TaskChecklist.decode(task.checklistData)}
                Text("Подзадачи · "+TaskChecklist.summary(task.checklistData),style=MaterialTheme.typography.labelLarge)
                LinearProgressIndicator(progress={items.count{it.done}.toFloat()/items.size},modifier=Modifier.fillMaxWidth())
                items.forEach{item->key(item.id){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Checkbox(item.done,{viewModel.changeChecklist(task,item.id,it,::notify)},
                            Modifier.testTag("checklist-check-"+item.id))
                        Text(item.text,Modifier.weight(1f),style=notebookTextStyle(MaterialTheme.typography.bodyMedium),
                            textDecoration=if(item.done)TextDecoration.LineThrough else TextDecoration.None)
                    }
                }}
            }
            taskUndo?.takeIf { it.returnDay == null && it.changes.any { change -> change.after.id == task.id } }?.let { token ->
                CompactAction("Отменить смену статуса", {
                    viewModel.undoTaskAction(token) { error -> if (error != null) notify(error) }
                }, Modifier.fillMaxWidth().testTag("undo-task-status"))
            }
            if(task.status in listOf(TaskStatus.PLANNED,TaskStatus.NOT_DONE))
                CompactAction("Перенести",{detailTask=null;moveTasks=listOf(task)},Modifier.fillMaxWidth().testTag("move-task"))
            if(task.moveHistory.isNotEmpty()){
                HorizontalDivider()
                Text("История переносов",style=MaterialTheme.typography.labelLarge)
                com.listamia.app.domain.TaskMove.decode(task.moveHistory).asReversed().forEach{entry->
                    Text(LocalDate.ofEpochDay(entry.fromDay).format(dayFormatter)+" → "+LocalDate.ofEpochDay(entry.toDay).format(dayFormatter),
                        style=MaterialTheme.typography.bodySmall)
                }
            }
            CompactAction("Копировать", {
                detailTask = null; editTask = null
                draftOwner = "draft:" + java.util.UUID.randomUUID()
                copyInitial = TaskDraft.copySource(task, selectedDate.toEpochDay())
                editMode = true
            }, Modifier.fillMaxWidth().testTag("copy-task"))
            CompactAction("Вложения ($count)",{ openAttachments(taskAttachmentOwner(task.id),task.title) },
                Modifier.fillMaxWidth().testTag("task-attachments"))
        }
    }

    statusTask?.let { task ->
        val current = tasks.firstOrNull { it.id == task.id }?.status ?: task.status
        CompactStatusDialog(current, { statusTask = null }, ::statusLabel, { statusColor(it) }) { status ->
            statusTask = null
            changeStatus(task, status)
        }
    }

    deleteTask?.let { task ->
        CompactDeleteDialog(
            title = "Удалить задачу?",
            message = if (task.seriesId != null) "Удалить этот экземпляр или всю серию? Вся серия будет удалена вместе с её экземплярами."
                else "«${task.title}» будет удалена без возможности восстановления.",
            confirmTag = "confirm-delete-task",
            confirmLabel = if (task.seriesId != null) "Этот экземпляр" else "Удалить",
            onDismiss = { deleteTask = null },
            onConfirm = {
                deleteTask = null
                viewModel.delete(task) { error -> if (error != null) notify(error) }
            },
            onDeleteSeries = if (task.seriesId != null) ({
                deleteTask = null
                viewModel.delete(task, entireSeries = true) { error -> if (error != null) notify(error) }
            }) else null
        )
    }

    if(moveTasks.isNotEmpty())MoveTasksDialog(moveTasks,{moveTasks=emptyList()}){items,day,done->
        viewModel.moveTasks(items,day){error->if(error==null){weekly=false};done(error)}
    }
    if (showOverdue) {
        CompactAlertDialog(
            onDismissRequest = { showOverdue = false },
            title = { Text("Невыполненные за прошлые дни") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    CompactAction("Перенести несколько",{showOverdue=false;moveTasks=overdue},Modifier.fillMaxWidth().testTag("move-overdue"),filled=true)
                    overdue.forEach { task ->
                        TextButton(onClick = {
                            showOverdue = false
                            viewModel.chooseDate(LocalDate.ofEpochDay(task.dateEpochDay))
                            detailTask = task
                        }) {
                            Text("${LocalDate.ofEpochDay(task.dateEpochDay).format(dayFormatter)} · ${task.title}")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showOverdue = false }) { Text("Закрыть") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskSection(
    title: String,
    placeholder: String,
    tasks: List<TaskEntity>,
    onOpen: (TaskEntity) -> Unit,
    onToggle: (TaskEntity) -> Unit,
    onPickStatus: (TaskEntity) -> Unit,
    now: java.time.LocalDateTime,
    attachmentOwners: Set<String>,
    onAttachments: (TaskEntity) -> Unit,
    category:CategoryDefinition?=null,
    categories:List<CategoryDefinition> = CategoryCatalog.defaults,
) {
    val spacing = LocalDiarySpacing.current
    val notebook = LocalAppearance.current.style == DiaryStyle.NOTEBOOK
    val pitch = LocalNotebookPitch.current
    Card(
        shape = RoundedCornerShape(if (notebook) 4.dp else 18.dp),
        colors = CardDefaults.cardColors(containerColor = if (notebook) Color.Transparent else CardPaper),
        elevation = CardDefaults.cardElevation(defaultElevation = if (notebook) 0.dp else 2.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(if (pitch > 0) 0.dp else spacing.card),
            verticalArrangement = Arrangement.spacedBy(if (pitch > 0) 0.dp else spacing.gap),
        ) {
            NotebookHeading(title,overrideColor=category?.color?.let{readableHeadingColor(Color(it),Paper)})
            if (tasks.isEmpty()) NotebookPlaceholder(placeholder)
            tasks.forEach { task ->
                TaskEntry(task, onOpen, onToggle, onPickStatus,
                    hasAttachments = taskAttachmentOwner(task.id) in attachmentOwners,
                    onAttachments = onAttachments, now = now,
                    categoryColor=CategoryCatalog.lookup(categories,task.categoryKey())?.color?.let{readableHeadingColor(Color(it),Paper)})
                if(task.durationDays>0) NotebookMeta("До "+LocalDate.ofEpochDay(task.endDay()).format(dayFormatter),Modifier.padding(start=26.dp).clickable{onOpen(task)})
                if(task.checklistData.isNotEmpty()) NotebookMeta("Подзадачи: "+TaskChecklist.summary(task.checklistData),
                    Modifier.padding(start=26.dp).clickable{onOpen(task)}.testTag("checklist-progress-"+task.title))
                if (!notebook) HorizontalDivider(color = MutedInk.copy(alpha = 0.12f))
            }
            if (pitch > 0) Spacer(Modifier.height(with(LocalDensity.current) { pitch.toDp() }))
        }
    }
}

/** Measure the actual time chip before reserving space on the FIRST line only.
 *  Continuation lines use the full writing area and the status stays on the
 *  left edge of the section heading. No stored text is altered.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TaskEntry(task: TaskEntity, onOpen: (TaskEntity) -> Unit,
    onToggle: (TaskEntity) -> Unit, onPickStatus: (TaskEntity) -> Unit,
    hasAttachments: Boolean = false, onAttachments: (TaskEntity) -> Unit = {},
    now: java.time.LocalDateTime = java.time.LocalDateTime.now(),categoryColor:Color?=null) {
    val pitch = LocalNotebookPitch.current
    val time = task.startMinute?.let { formatTime(it) + (task.endMinute?.let { last -> "–${formatTime(last)}" } ?: "") }
    val ink = if (task.priority) categoryColor?:headingColor(task.category.headingSection()) else notebookInk()
    val titleStyle = alignedStyle(notebookTextStyle(MaterialTheme.typography.bodyLarge)).copy(hyphens=Hyphens.None)
    val timeStyle = alignedStyle(MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace,
        fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold))
    val clipColor = MaterialTheme.colorScheme.onSurfaceVariant
    val urgent = TaskUrgency.startsWithinHour(task,now)
    val lightPaper = Paper.luminance() > .5f
    val timeBackground = MaterialTheme.colorScheme.onSurface.copy(alpha = if (lightPaper) .065f else .12f)
    val chipBase = androidx.compose.ui.graphics.lerp(Paper,MaterialTheme.colorScheme.onSurface,if(lightPaper) .065f else .12f)
    val timeColor = if(urgent) readableHeadingColor(if(lightPaper) Color(0xFFB42323) else Color(0xFFFF8585),chipBase)
        else MaterialTheme.colorScheme.onSurface
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val density = LocalDensity.current
    val resolver = LocalFontFamilyResolver.current
    val typeface by resolver.resolve(titleStyle.fontFamily,titleStyle.fontWeight ?: FontWeight.Normal,
        titleStyle.fontStyle ?: FontStyle.Normal,titleStyle.fontSynthesis ?: FontSynthesis.All)
    val paint = remember(titleStyle,typeface,density) { hyphenPaint(titleStyle,typeface as android.graphics.Typeface,density) }
    SubcomposeLayout(modifier = Modifier.fillMaxWidth().notebookRows(pitch,true)) { constraints ->
        val width = constraints.maxWidth
        val markerWidth = minOf(23.dp.roundToPx(),width / 3)
        val markerHeight = 24.dp.roundToPx()
        val mark = subcompose("mark") {
                    Box(
                        modifier = Modifier
                            .width(23.dp)
                            .height(24.dp)
                            .combinedClickable(
                                onClick = { onToggle(task) },
                                onLongClick = { onPickStatus(task) },
                                onLongClickLabel = "Выбрать статус",
                            )
                            .testTag("status-mark-${task.title}")
                            .semantics { contentDescription = "Статус: ${statusLabel(task.status)}" },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        val markColor = statusColor(task.status)
                        Canvas(Modifier.size(17.dp).testTag("status-glyph-${task.title}")) {
                            val stroke = 2.dp.toPx()
                            fun point(x: Float, y: Float) = Offset(size.width * x, size.height * y)
                            fun line(x: Float, y: Float, x2: Float, y2: Float) =
                                drawLine(markColor, point(x,y), point(x2,y2), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                            when (task.status) {
                                TaskStatus.PLANNED -> drawCircle(markColor, radius = size.minDimension * .37f, style = Stroke(stroke))
                                TaskStatus.DONE -> { line(.13f,.53f,.40f,.79f); line(.40f,.79f,.88f,.22f) }
                                TaskStatus.NOT_DONE -> { line(.5f,.16f,.5f,.60f); drawCircle(markColor, stroke / 2, point(.5f,.84f)) }
                                TaskStatus.MISSED -> line(.18f,.5f,.82f,.5f)
                            }
                        }
                    }
        }.single().measure(Constraints.fixed(markerWidth,markerHeight))
        val gap = 3.dp.roundToPx()
        val available = (width-markerWidth-gap).coerceAtLeast(1)
        val timeGap = 4.dp.roundToPx()
        val timePlace = if(time==null) null else subcompose("time") {
            var baselinePx by remember(time,timeStyle) { mutableStateOf(0f) }
            Text(time,Modifier.testTag("task-time-${task.title}").clickable { onOpen(task) }
                .drawBehind {
                    val glyphHeight=minOf(size.height,timeStyle.fontSize.toPx()*1.25f)
                    val center=if(baselinePx>0f) baselinePx-timeStyle.fontSize.toPx()*.34f else size.height/2f
                    val top=(center-glyphHeight/2f).coerceIn(0f,(size.height-glyphHeight).coerceAtLeast(0f))
                    drawRoundRect(timeBackground,Offset(0f,top),Size(size.width,glyphHeight),CornerRadius(4.dp.toPx()))
                }.padding(horizontal=3.dp),
                style=timeStyle,color=timeColor,textAlign=TextAlign.End,maxLines=1,softWrap=false,
                onTextLayout={baselinePx=it.firstBaseline})
        }.single().measure(Constraints(maxWidth=available))
        val clipWidth=if(hasAttachments) minOf(20.dp.roundToPx(),available) else 0
        val clipGap=if(hasAttachments) 3.dp.roundToPx() else 0
        val clipReserve=clipWidth+clipGap
        val remaining=available-(timePlace?.width ?: 0)-if(timePlace!=null) timeGap else 0
        fun measureText(text: String): Int = measurer.measure(text,style=titleStyle,softWrap=false,maxLines=1).size.width
        var inline=timePlace==null || remaining>=maxOf(24.dp.roundToPx(),measureText("ММ-"))
        var lines=if(inline) wrapTaskLines(task.title,remaining.coerceAtLeast(1),available,paint,::measureText,clipReserve) else null
        if(lines==null) {
            inline=false
            lines=requireNotNull(wrapTaskLines(task.title,available,available,paint,::measureText,clipReserve))
        }
        val visual=lines.joinToString("\n")
        val textLayout=measurer.measure(visual,style=titleStyle,softWrap=false,constraints=Constraints.fixedWidth(available))
        val clip=if(hasAttachments) subcompose("attachment") {
            Box(Modifier.testTag("task-attachment-${task.title}")
                .clickable { onAttachments(task) }
                .semantics { contentDescription="Открыть вложения" },contentAlignment=Alignment.Center) {
                Canvas(Modifier.size(14.dp)) {
                    val path=androidx.compose.ui.graphics.Path().apply {
                        moveTo(size.width*.78f,size.height*.31f)
                        lineTo(size.width*.35f,size.height*.75f)
                        quadraticBezierTo(size.width*.16f,size.height*.92f,size.width*.05f,size.height*.72f)
                        quadraticBezierTo(-size.width*.04f,size.height*.58f,size.width*.10f,size.height*.43f)
                        lineTo(size.width*.55f,size.height*.03f)
                        quadraticBezierTo(size.width*.80f,-size.height*.10f,size.width*.96f,size.height*.14f)
                        quadraticBezierTo(size.width*1.04f,size.height*.32f,size.width*.86f,size.height*.52f)
                        lineTo(size.width*.39f,size.height*.94f)
                        quadraticBezierTo(size.width*.26f,size.height*1.04f,size.width*.18f,size.height*.92f)
                    }
                    drawPath(path,clipColor,style=Stroke(width=1.4.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round,join=androidx.compose.ui.graphics.StrokeJoin.Round))
                }
            }
        }.single().measure(Constraints.fixed(clipWidth,minOf(20.dp.roundToPx(),textLayout.size.height.coerceAtLeast(1)))) else null
        val name=subcompose("title") {
            Column(Modifier.fillMaxWidth().clickable { onOpen(task) }.testTag("task-row-${task.title}")) {
                Text(visual,Modifier.fillMaxWidth().testTag("task-title-${task.title}")
                    .clearAndSetSemantics { text=AnnotatedString(task.title) },
                    style=titleStyle,color=ink,softWrap=false)
            }
        }.single().measure(Constraints.fixedWidth(available))
        val first=name[FirstBaseline].let { if(it==AlignmentLine.Unspecified) name.height/2 else it }
        val timeBaseline=timePlace?.get(FirstBaseline)?.let { if(it==AlignmentLine.Unspecified) 0 else it } ?: 0
        val nameY=if(inline) (timeBaseline-first).coerceAtLeast(0) else 0
        val baseline=first+nameY
        val markY=(baseline-6.dp.roundToPx()-mark.height/2).coerceAtLeast(0)
        val timeY=if(inline) (baseline-timeBaseline).coerceAtLeast(0) else {
            // A time-only continuation also lands on the same notebook grid.
            val minimum=nameY+name.height
            if(pitch>0) {
                val next=baseline+((minimum+timeBaseline-baseline+pitch-1)/pitch).coerceAtLeast(1)*pitch
                (next-timeBaseline).coerceAtLeast(minimum)
            } else minimum
        }
        val lastLine=(textLayout.lineCount-1).coerceAtLeast(0)
        val clipX=(kotlin.math.ceil(textLayout.getLineRight(lastLine)).toInt()+clipGap).coerceIn(0,(available-clipWidth).coerceAtLeast(0))
        val clipY=(nameY+textLayout.getLineBaseline(lastLine).toInt()-(clip?.height ?: 0)/2-5.dp.roundToPx()).coerceAtLeast(0)
        val height=constraints.constrainHeight(maxOf(nameY+name.height,markY+mark.height,clipY+(clip?.height ?: 0),
            (timePlace?.height ?: 0)+if(timePlace==null) 0 else timeY))
        layout(width,height,mapOf(FirstBaseline to baseline)) {
            mark.placeRelative(0,markY)
            name.placeRelative(markerWidth+gap,nameY)
            if(timePlace!=null) timePlace.placeRelative(width-timePlace.width,timeY)
            if(clip!=null) clip.placeRelative(markerWidth+gap+clipX,clipY)
        }
    }
}
