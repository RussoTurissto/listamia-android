package com.listamia.app.ui.today

import androidx.activity.compose.BackHandler
import com.listamia.app.ui.theme.DiaryHeader
import com.listamia.app.ui.theme.LocalDiarySpacing
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyNoteScreen(
    day: Long, text: String, loaded: Boolean, saving: Boolean, error: String?,
    onChange: (String) -> Unit, onClose: () -> Unit,
    attachmentCount: Int, onAttachments: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var closeAfterSave by remember { mutableStateOf(false) }
    fun finish() {
        if (saving) closeAfterSave = true
        else if (error == null) onClose()
    }
    LaunchedEffect(saving, error, closeAfterSave) {
        if (closeAfterSave && !saving && error == null) onClose()
        if (error != null) closeAfterSave = false
    }
    BackHandler { finish() }
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        topBar = {
            DiaryHeader(
                title = "Заметки дня",
                back = { TextButton(onClick = ::finish, modifier = Modifier.testTag("close-note")) { Text("‹ Назад") } },
                actions = {
                    TextButton(onClick = { confirmDelete = true }, enabled = loaded && text.isNotBlank() && !saving,
                        modifier = Modifier.testTag("delete-note")) { Text("Удалить") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LocalDiarySpacing.current.horizontal, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(LocalDiarySpacing.current.gap),
        ) {
            Text(LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru"))),
                style = MaterialTheme.typography.titleMedium)
            Text(when {
                !loaded -> "Загрузка…"
                error != null -> "Ошибка сохранения: " + error
                saving -> "Сохранение…"
                else -> "Сохранено автоматически"
            }, color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("note-save-state"))
            if (error != null) {
                TextButton(onClick = { onChange(text) }, modifier = Modifier.testTag("retry-note")) { Text("Повторить сохранение") }
            }
            OutlinedButton(onClick = onAttachments, enabled = loaded && !saving && error == null,
                modifier = Modifier.fillMaxWidth().testTag("note-attachments")) {
                Text("Вложения ($attachmentCount)")
            }
            OutlinedTextField(
                value = text,
                onValueChange = onChange,
                enabled = loaded && !closeAfterSave,
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).testTag("note-input"),
                minLines = 4,
                placeholder = { Text("Запиши мысли, идеи или итоги дня…") },
            )
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить заметку?") },
            text = { Text("Текст за эту дату будет удалён. Вложения дня сохранятся; их можно удалить отдельно.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onChange("") },
                    modifier = Modifier.testTag("confirm-delete-note")) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}
