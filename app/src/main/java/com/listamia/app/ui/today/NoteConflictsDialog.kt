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
import com.listamia.app.domain.RichText
import com.listamia.app.sync.DiaryConflictChoice
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val noteDate = DateTimeFormatter.ofPattern("dd.MM.yyyy")

@Composable
internal fun NoteConflictsDialog(state: LanConnectionState, onClose: () -> Unit) {
    var day by remember { mutableStateOf<Long?>(null) }
    val selected = state.noteConflicts.firstOrNull { it.day == day }
    var decision by remember(selected) { mutableStateOf<DiaryConflictChoice?>(null) }
    val enabled = state.pairing != null && !state.checking
    fun back() {
        if (state.checking) return
        when {
            decision != null -> decision = null
            selected != null -> day = null
            else -> onClose()
        }
    }
    CompactAlertDialog(onDismissRequest = ::back, title = {
        Text(selected?.let { LocalDate.ofEpochDay(it.day).format(noteDate) } ?: "Конфликты заметок")
    }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.noteConflictMessage.isNotEmpty()) Text(state.noteConflictMessage)
            if (selected == null) {
                if (state.noteConflicts.isEmpty() && !state.checking) Text("Конфликтов нет.")
                for (conflict in state.noteConflicts) {
                    OutlinedButton(onClick = { day = conflict.day }, modifier = Modifier.fillMaxWidth()) {
                        Text(LocalDate.ofEpochDay(conflict.day).format(noteDate))
                    }
                }
                if (state.moreNoteConflicts) OutlinedButton(enabled = !state.checking, onClick = { state.loadNoteConflicts(true) }) {
                    Text("Показать ещё")
                }
            } else {
                Text("На телефоне", style = MaterialTheme.typography.titleSmall)
                Text(selected.android?.let(RichText::plain) ?: "Заметки нет")
                Text("На ПК", style = MaterialTheme.typography.titleSmall)
                Text(selected.windows?.let(RichText::plain) ?: "Заметки нет")
                when (decision) {
                    DiaryConflictChoice.ANDROID -> Text(if (selected.android == null) "Удалить текст заметки на ПК?" else "Сохранить текст с телефона на обоих устройствах?")
                    DiaryConflictChoice.WINDOWS -> Text(if (selected.windows == null) "Удалить текст заметки на телефоне?" else "Сохранить текст с ПК на обоих устройствах?")
                    null -> {
                        OutlinedButton(enabled = enabled, onClick = { decision = DiaryConflictChoice.ANDROID }) { Text("Оставить версию телефона") }
                        OutlinedButton(enabled = enabled, onClick = { decision = DiaryConflictChoice.WINDOWS }) { Text("Оставить версию ПК") }
                    }
                }
            }
        }
    }, confirmButton = {
        val choice = decision
        if (choice == null || selected == null) {
            TextButton(enabled = !state.checking, onClick = ::back) { Text(if (selected == null) "Закрыть" else "К списку") }
        } else {
            TextButton(enabled = enabled, onClick = {
                decision = null
                state.resolveNoteConflict(selected, choice)
            }) { Text("Подтвердить") }
        }
    }, dismissButton = if (decision == null) null else {
        { TextButton(enabled = !state.checking, onClick = { decision = null }) { Text("Отмена") } }
    })
}
