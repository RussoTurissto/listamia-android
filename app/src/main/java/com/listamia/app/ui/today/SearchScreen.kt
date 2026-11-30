package com.listamia.app.ui.today

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import com.listamia.app.ui.theme.DiaryHeader
import com.listamia.app.ui.theme.LocalDiarySpacing
import com.listamia.app.ui.theme.NotebookText
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.listamia.app.data.*
import com.listamia.app.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
private fun SearchChoice(label: String, selected: String, options: List<Pair<String, String>>,
    onSelect: (String) -> Unit, tag: String) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().testTag(tag)) {
            Text(label + ": " + (options.firstOrNull { it.first == selected }?.second ?: "Все"), Modifier.weight(1f))
            Text("▾")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false },modifier=Modifier.widthIn(max=280.dp)) {
            options.forEach { (key, value) ->
                CompactMenuItem(text = { Text(value) }, onClick = { open = false; onSelect(key) },
                    modifier = Modifier.testTag(tag + "-" + key))
            }
        }
    }
}

private fun searchCategory(c: TaskCategory) = if (c == TaskCategory.WORK) "Работа" else "Личные"
private fun searchStatus(s: TaskStatus) = when(s) {
    TaskStatus.PLANNED -> "Запланирована"
    TaskStatus.DONE -> "Выполнена"
    TaskStatus.NOT_DONE -> "Не выполнена"
    TaskStatus.MISSED -> "Пропущена"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(rows: List<TaskEntity>, notes: List<DailyNoteEntity>, clock: LocalDateTime,
    onClose: () -> Unit, onTask: (TaskEntity) -> Unit, onNote: (DailyNoteEntity) -> Unit,
    categories:List<com.listamia.app.data.CategoryDefinition> = com.listamia.app.data.CategoryCatalog.defaults) {
    var query by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf<Long?>(null) }
    var to by rememberSaveable { mutableStateOf<Long?>(null) }
    var category by rememberSaveable { mutableStateOf("ALL") }
    var priority by rememberSaveable { mutableStateOf("ALL") }
    var status by rememberSaveable { mutableStateOf("ALL") }
    var filters by rememberSaveable { mutableStateOf(false) }
    var dateTarget by rememberSaveable { mutableStateOf<String?>(null) }
    val dateFormat = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale("ru")) }
    val filter = DiaryFilter(query, from?.let(LocalDate::ofEpochDay), to?.let(LocalDate::ofEpochDay),
        TaskCategory.entries.firstOrNull { it.name == category },
        when(priority) { "YES" -> true; "NO" -> false; else -> null },
        TaskStatus.entries.firstOrNull { it.name == status },
        customCategoryId=category.takeIf(com.listamia.app.data.CategoryCatalog::validId))
    val invalid = from != null && to != null && from!! > to!!
    var results by remember { mutableStateOf(DiaryResults(emptyList(), false)) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(rows, notes, clock, filter) {
        loading = true
        if (query.isNotBlank()) kotlinx.coroutines.delay(180)
        results = withContext(Dispatchers.Default) { DiarySearch.find(rows, notes, clock, filter) }
        loading = false
    }
    dateTarget?.let { target ->
        CalendarDialog((if(target=="FROM") from else to)?.let(LocalDate::ofEpochDay) ?: clock.toLocalDate(),
            emptyList(),clock,onSelect={ date ->
                if(target=="FROM") from=date.toEpochDay() else to=date.toEpochDay()
                dateTarget=null
            },onClose={ dateTarget=null },showTaskLegend=false)
    }
    BackHandler(onBack = onClose)
    Scaffold(modifier = Modifier.fillMaxSize().imePadding(), topBar = {
        DiaryHeader("Поиск", back = {
            TextButton(onClick = onClose, modifier = Modifier.testTag("close-search")) { Text("‹ Назад") }
        })
    }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(horizontal = LocalDiarySpacing.current.horizontal, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(LocalDiarySpacing.current.gap),
        ) {
            item {
                OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                    label = { Text("Задачи и заметки") }, modifier = Modifier.fillMaxWidth().testTag("search-input"))
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { filters = !filters }, modifier = Modifier.testTag("search-filters")) {
                        Text(if (filters) "Фильтры ▲" else "Фильтры ▼")
                    }
                    TextButton(onClick = { from = null; to = null; category = "ALL"; priority = "ALL"; status = "ALL" }) { Text("Сбросить") }
                }
                if (filters) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { dateTarget = "FROM" }, modifier = Modifier.widthIn(min = 120.dp).testTag("search-from")) {
                            Text("С: " + (from?.let { LocalDate.ofEpochDay(it).format(dateFormat) } ?: "Любой"))
                        }
                        OutlinedButton(onClick = { dateTarget = "TO" }, modifier = Modifier.widthIn(min = 120.dp).testTag("search-to")) {
                            Text("По: " + (to?.let { LocalDate.ofEpochDay(it).format(dateFormat) } ?: "Любой"))
                        }
                    }
                    SearchChoice("Категория", category, listOf("ALL" to "Все") + com.listamia.app.data.CategoryCatalog.complete(categories).map{it.id to it.title},
                        { category = it }, "filter-category")
                    SearchChoice("Приоритет", priority, listOf("ALL" to "Все", "YES" to "Приоритетные", "NO" to "Обычные"),
                        { priority = it }, "filter-priority")
                    SearchChoice("Статус", status, listOf("ALL" to "Все") + TaskStatus.entries.map { it.name to searchStatus(it) },
                        { status = it }, "filter-status")
                    if (category != "ALL" || priority != "ALL" || status != "ALL")
                        Text("Фильтры задач скрывают заметки.", style = MaterialTheme.typography.labelSmall)
                }
                if (from == null || to == null)
                    Text("Для серий показаны ближайшие прошедшие и предстоящие экземпляры. Укажи обе даты для поиска всех повторений.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (invalid) Text("Начальная дата должна быть не позже конечной.", color = MaterialTheme.colorScheme.error)
                else if (loading) Text("Поиск…")
                else Text(if (results.limited) "Первые 500 результатов. Уточни фильтры." else "Найдено: " + results.hits.size,
                    style = MaterialTheme.typography.labelMedium)
            }
            if (!loading && !invalid) items(results.hits, key = {
                when(it) { is DiaryHit.Task -> "task:" + it.item.id; is DiaryHit.Note -> "note:" + it.day }
            }) { hit ->
                Card(Modifier.fillMaxWidth().clickable {
                    when(hit) { is DiaryHit.Task -> onTask(hit.item); is DiaryHit.Note -> onNote(hit.item) }
                }.testTag(when(hit) { is DiaryHit.Task -> "search-task-" + hit.item.title; is DiaryHit.Note -> "search-note-" + hit.day })) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val date = LocalDate.ofEpochDay(hit.day).format(dateFormat)
                        when(hit) {
                            is DiaryHit.Task -> {
                                NotebookText(hit.item.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
                                Text(date + " · " + (com.listamia.app.data.CategoryCatalog.lookup(categories,hit.item.categoryKey())?.title?:searchCategory(hit.item.category)) + " · " + searchStatus(hit.item.status),
                                    style = MaterialTheme.typography.labelSmall)
                                if (hit.item.description.isNotBlank()) com.listamia.app.ui.theme.RichNotebookText(hit.item.description, Modifier.fillMaxWidth(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            is DiaryHit.Note -> {
                                Text("Заметка · " + date, style = MaterialTheme.typography.titleMedium)
                                com.listamia.app.ui.theme.RichNotebookText(hit.item.content, Modifier.fillMaxWidth(), maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
