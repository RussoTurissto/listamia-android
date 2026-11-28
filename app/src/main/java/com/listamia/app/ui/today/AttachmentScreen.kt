package com.listamia.app.ui.today

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import com.listamia.app.ui.theme.DiaryHeader
import com.listamia.app.ui.theme.LocalDiarySpacing
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.listamia.app.data.AttachmentEntity
import java.util.Locale

private fun readableSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale("ru"), "%.1f МБ", bytes / 1048576.0)
    bytes >= 1024 -> String.format(Locale("ru"), "%.1f КБ", bytes / 1024.0)
    else -> "$bytes Б"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AttachmentScreen(
    title: String, items: List<AttachmentEntity>, busy: Boolean, message: String?,
    onAdd: (List<Uri>) -> Unit, onRemove: (AttachmentEntity) -> Unit,
    uriFor: (AttachmentEntity) -> Uri, onClose: () -> Unit,
) {
    val context = LocalContext.current
    var remove by remember { mutableStateOf<AttachmentEntity?>(null) }
    var openError by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) onAdd(it)
    }
    fun close() { if (!busy) onClose() }
    fun open(item: AttachmentEntity) {
        try {
            val uri = uriFor(item)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, item.mime)
                clipData = ClipData.newRawUri(item.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Открыть вложение"))
        } catch (error: Exception) {
            openError = error.localizedMessage ?: "Нет приложения для открытия файла"
        }
    }
    BackHandler { close() }
    Scaffold(topBar = {
        DiaryHeader(title = "Вложения", back = {
            TextButton(onClick = ::close, enabled = !busy, modifier = Modifier.testTag("close-attachments")) {
                Text("‹ Назад")
            }
        })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(LocalDiarySpacing.current.horizontal), verticalArrangement = Arrangement.spacedBy(LocalDiarySpacing.current.gap)) {
            item {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text("Локальные копии · до 50 МБ на файл", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("add-attachment")) {
                    Text("Добавить фото или файл")
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                message?.let { Text(it, modifier = Modifier.testTag("attachment-message")) }
                if (items.isEmpty() && !busy) Text("Пока нет вложений")
            }
            items(items, key = { it.id }) { item ->
                Card(Modifier.fillMaxWidth().testTag("attachment-" + item.id)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text((if (item.mime.startsWith("image/")) "Фото" else "Файл") + " · " + readableSize(item.bytes),
                            style = MaterialTheme.typography.bodySmall)
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { open(item) }, enabled = !busy) { Text("Открыть") }
                            TextButton(onClick = { remove = item }, enabled = !busy) { Text("Удалить") }
                        }
                    }
                }
            }
        }
    }
    remove?.let { item ->
        AlertDialog(onDismissRequest = { remove = null }, title = { Text("Удалить вложение?") },
            text = { Text("Локальная копия «" + item.name + "» будет удалена. Исходный файл не затрагивается.") },
            confirmButton = { TextButton(onClick = { remove = null; onRemove(item) }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("Отмена") } })
    }
    openError?.let { error ->
        AlertDialog(onDismissRequest = { openError = null }, title = { Text("Не удалось открыть файл") },
            text = { Text(error) }, confirmButton = { TextButton(onClick = { openError = null }) { Text("Закрыть") } })
    }
}
