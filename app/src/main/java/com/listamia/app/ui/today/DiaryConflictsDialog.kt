package com.listamia.app.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskCategory
import com.listamia.app.data.TaskStatus
import com.listamia.app.domain.RichText
import com.listamia.app.domain.TaskChecklist
import com.listamia.app.sync.DiaryConflictChoice
import com.listamia.app.sync.DiaryConflictView
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun DiaryConflictsDialog(state: LanConnectionState, onClose: () -> Unit) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    val selected = state.conflicts.firstOrNull { it.entry.taskId == selectedId }
    var decision by remember(selected) { mutableStateOf<DiaryConflictChoice?>(null) }
    val enabled = state.pairing != null && !state.checking && selected?.canResolve == true

    fun back() {
        if (state.checking) return
        if (decision != null) decision = null
        else if (selected != null) selectedId = null
        else onClose()
    }

    fun choose(conflict: DiaryConflictView, choice: DiaryConflictChoice) {
        if (conflict.android == null || conflict.windows == null) decision = choice
        else state.resolveConflict(conflict, choice)
    }

    CompactAlertDialog(onDismissRequest = ::back, title = { Text(if (selected == null) "Конфликты задач" else "Сравнение версий") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.conflictMessage.isNotEmpty()) Text(state.conflictMessage)
                if (selected == null) {
                    if (state.conflicts.isEmpty() && !state.checking && state.conflictMessage.isEmpty()) Text("Конфликтов нет.")
                    for (conflict in state.conflicts) {
                        OutlinedButton(onClick = { selectedId = conflict.entry.taskId }, modifier = Modifier.fillMaxWidth()) {
                            Text(conflict.android?.title ?: conflict.windows?.title ?: "Задача с ограничением обмена")
                        }
                    }
                    if (state.moreConflicts) OutlinedButton(enabled = !state.checking, onClick = { state.loadConflicts(more = true) }) {
                        Text("Показать ещё")
                    }
                } else {
                    ConflictVersion("На телефоне", selected.android)
                    if (selected.entry.blocked) Text("На ПК: задача пока не поддерживается синхронизацией.")
                    else ConflictVersion("На ПК", selected.windows)
                    when {
                        !selected.canResolve -> Text("Выбор недоступен, пока задача содержит данные, которые ещё не обмениваются.")
                        decision != null -> Text(confirmationText(selected, requireNotNull(decision)))
                        else -> {
                            OutlinedButton(enabled = enabled, onClick = { choose(selected, DiaryConflictChoice.ANDROID) }) {
                                Text("Оставить версию телефона")
                            }
                            OutlinedButton(enabled = enabled, onClick = { choose(selected, DiaryConflictChoice.WINDOWS) }) {
                                Text("Оставить версию ПК")
                            }
                        }
                    }
                }
            }
        }, confirmButton = {
            val chosen = decision
            if (chosen == null || selected == null) {
                TextButton(enabled = !state.checking, onClick = ::back) { Text(if (selected == null) "Закрыть" else "К списку") }
            } else {
                TextButton(enabled = enabled, onClick = { decision = null; state.resolveConflict(selected, chosen) }) { Text("Подтвердить") }
            }
        }, dismissButton = if (decision == null) null else {
            { TextButton(enabled = !state.checking, onClick = { decision = null }) { Text("Отмена") } }
        })
}

private fun confirmationText(conflict: DiaryConflictView, choice: DiaryConflictChoice): String = when (choice) {
    DiaryConflictChoice.ANDROID -> if (conflict.android == null) "Удалить задачу на ПК?" else "Восстановить задачу на ПК из версии телефона?"
    DiaryConflictChoice.WINDOWS -> if (conflict.windows == null) "Удалить задачу на телефоне?" else "Восстановить задачу на телефоне из версии ПК?"
}

@Composable
private fun ConflictVersion(label: String, task: TaskEntity?) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        if (task == null) {
            Text("Задача отсутствует")
            return@Column
        }
        Text(task.title, style = MaterialTheme.typography.bodyLarge)
        val date = LocalDate.ofEpochDay(task.dateEpochDay)
        val duration = if (task.durationDays == 0) "" else " — ${LocalDate.ofEpochDay(task.endDay()).format(conflictDate)}"
        val time = listOfNotNull(task.startMinute?.let(::conflictTime), task.endMinute?.let(::conflictTime)).joinToString("–")
        Text(listOf(date.format(conflictDate) + duration, time, conflictStatus(task.status)).filter(String::isNotEmpty).joinToString(" · "))
        Text(if (task.category == TaskCategory.WORK) "Работа" else "Личная")
        if (task.priority) Text("Приоритетная задача")
        if (task.reminderMinute != null) Text("Напоминание в ${conflictTime(task.reminderMinute)}")
        if (task.reminderOffsets != null) Text(if (task.reminderOffsets.isEmpty()) "Напоминания выключены" else "Смещения, мин · ${task.reminderOffsets}")
        val description = RichText.plain(task.description)
        if (description.isNotBlank()) Text(description)
        for (item in TaskChecklist.decode(task.checklistData)) Text((if (item.done) "✓ " else "○ ") + item.text)
    }
}

private val conflictDate = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private fun conflictTime(minute: Int) = String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60)
private fun conflictStatus(status: TaskStatus) = when (status) {
    TaskStatus.PLANNED -> "Запланирована"
    TaskStatus.NOT_DONE -> "Не выполнена"
    TaskStatus.DONE -> "Выполнена"
    TaskStatus.MISSED -> "Пропущена"
}
