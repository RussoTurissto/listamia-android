package com.listamia.app.ui.today

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.listamia.app.data.TaskEntity
import com.listamia.app.domain.*
import com.listamia.app.ui.theme.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun CountsCard(title: String, counts: StatusCounts) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(LocalDiarySpacing.current.card), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text("Выполнено: ${counts.percent}%", style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(progress = { counts.percent / 100f }, modifier = Modifier.fillMaxWidth())
            Text("Всего задач: ${counts.total}")
            Text("Выполнено: ${counts.done}")
            Text("Не выполнено: ${counts.notDone}")
            Text("Пропущено: ${counts.missed}")
            Text("Запланировано: ${counts.planned}")
        }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatisticsScreen(rows: List<TaskEntity>, clock: LocalDateTime, selected: LocalDate, onClose: () -> Unit,
    categories:List<com.listamia.app.data.CategoryDefinition> = com.listamia.app.data.CategoryCatalog.defaults) {
    var period by rememberSaveable { mutableStateOf(StatisticsPeriod.DAY.name) }
    var day by rememberSaveable { mutableStateOf(selected.toEpochDay()) }
    val selectedPeriod = StatisticsPeriod.valueOf(period)
    val date = LocalDate.ofEpochDay(day)
    val (from, to) = selectedPeriod.range(date)
    var summary by remember { mutableStateOf<DiarySummary?>(null) }
    LaunchedEffect(rows, clock, day, period) {
        summary = null
        summary = withContext(Dispatchers.Default) { DiaryStatistics.calculate(rows, clock, date, selectedPeriod) }
    }
    BackHandler(onBack = onClose)
    Scaffold(topBar = { DiaryHeader("Статистика", back = {
        TextButton(onClick = onClose, modifier = Modifier.testTag("close-statistics")) { Text("‹ Назад") }
    }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState()).padding(LocalDiarySpacing.current.horizontal),
            verticalArrangement = Arrangement.spacedBy(LocalDiarySpacing.current.gap)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatisticsPeriod.entries.forEach { choice ->
                    FilterChip(selected = selectedPeriod == choice, onClick = { period = choice.name },
                        label = { Text(when(choice) { StatisticsPeriod.DAY -> "День"; StatisticsPeriod.WEEK -> "Неделя"; StatisticsPeriod.MONTH -> "Месяц" }) },
                        modifier = Modifier.testTag("stats-" + choice.name))
                }
            }
            val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")
            Text(if (from == to) from.format(fmt) else from.format(fmt) + " — " + to.format(fmt),
                style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { day = from.minusDays(1).toEpochDay() }) { Text("‹ Ранее") }
                TextButton(onClick = { day = clock.toLocalDate().toEpochDay() }) { Text("Сегодня") }
                TextButton(onClick = { day = to.plusDays(1).toEpochDay() }) { Text("Далее ›") }
            }
            val value = summary
            if (value == null) Text("Подсчёт…") else {
                Text("Создано задач и серий: ${value.created}", modifier = Modifier.testTag("stats-created"))
                CountsCard("Все задачи", value.total)
                CountsCard("Работа", value.work)
                CountsCard("Личные", value.personal)
                categories.filterNot{it.builtIn}.forEach{c->
                    val counts=value.custom[c.id]?:StatusCounts(0,0,0,0,0)
                    if(!c.hidden||counts.total>0)CountsCard(c.title,counts)
                }
            }
            Text("Процент — выполненные / все задачи на выбранный период. Повторения считаются по экземплярам; удалённые задачи не учитываются.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}
