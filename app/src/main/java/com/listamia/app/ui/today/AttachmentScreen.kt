package com.listamia.app.ui.today

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Size
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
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
    onCapture: (Uri, File) -> Unit, onRename: (AttachmentEntity, String) -> Unit,
) {
    val context = LocalContext.current
    var remove by remember { mutableStateOf<AttachmentEntity?>(null) }
    var openError by remember { mutableStateOf<String?>(null) }
    var rename by remember { mutableStateOf<AttachmentEntity?>(null) }
    var renameText by rememberSaveable { mutableStateOf("") }
    var pendingCapture by rememberSaveable { mutableStateOf<String?>(null) }
    var voiceOpen by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<AttachmentEntity?>(null) }
    val voicePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) voiceOpen = true else openError = "Для записи голоса нужен доступ к микрофону"
    }
    val cameraDir = remember(context) { File(context.cacheDir, "attachment-camera") }
    fun captureUri(file: File): Uri = FileProvider.getUriForFile(context, context.packageName + ".attachments", file)
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val name = pendingCapture
        pendingCapture = null
        val file = name?.let { File(cameraDir, it) }
        if (file != null) {
            if (success && file.isFile && file.length() > 0) {
                try { onCapture(captureUri(file), file) }
                catch (error: Exception) { file.delete(); openError = error.localizedMessage ?: "Не удалось сохранить снимок" }
            } else {
                file.delete()
                if (success) openError = "Камера не сохранила фотографию"
            }
        }
    }
    fun takePhoto() {
        var file: File? = null
        try {
            check(cameraDir.isDirectory || cameraDir.mkdirs()) { "Не удалось создать папку камеры" }
            cameraDir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86400000L }?.forEach { it.delete() }
            val name = "Фото-" + java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(java.util.Date()) +
                "-" + UUID.randomUUID().toString().take(8) + ".jpg"
            val destination = File(cameraDir, name)
            file = destination
            check(destination.createNewFile())
            pendingCapture = name
            camera.launch(captureUri(destination))
        } catch (error: Exception) {
            file?.delete()
            pendingCapture = null
            openError = error.localizedMessage ?: "Камера недоступна"
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) takePhoto() else openError = "Для съёмки вложения нужен доступ к камере"
    }
    fun requestPhoto() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            takePhoto()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) onAdd(it)
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val selected = GalleryPicker.selectedPhotos(result.resultCode, result.data)
        if (selected.isNotEmpty()) onAdd(selected)
    }
    fun choosePhotos() {
        val installed = GalleryPicker.installedGallery(context)
        if (installed != null) {
            try {
                photos.launch(installed)
                return
            } catch (_: android.content.ActivityNotFoundException) {
                // The gallery may have been disabled after resolution.
            } catch (_: SecurityException) {
                // Some manufacturer pickers require a private permission.
            }
        }
        try {
            photos.launch(GalleryPicker.systemPicker(context))
        } catch (_: android.content.ActivityNotFoundException) {
            openError = "На телефоне нет приложения для выбора фотографий"
        } catch (_: SecurityException) {
            openError = "Не удалось открыть выбор фотографий"
        }
    }
    fun close() { if (!busy) onClose() }
    fun open(item: AttachmentEntity, choose: Boolean = false) {
        try {
            val uri = uriFor(item)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, item.mime)
                clipData = ClipData.newRawUri(item.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(if (choose) Intent.createChooser(intent, "Открыть вложение") else intent)
        } catch (error: Exception) {
            openError = error.localizedMessage ?: "Нет приложения для открытия файла"
        }
    }
    fun show(item: AttachmentEntity) {
        if (item.mime.startsWith("image/") || item.mime.startsWith("audio/")) preview = item else open(item)
    }
    BackHandler { close() }
    Scaffold(topBar = {
        DiaryHeader(title = "Вложения (${items.size})", back = {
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
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    AttachmentAction("Камера", "camera", "add-camera", !busy && pendingCapture == null, ::requestPhoto)
                    AttachmentAction("Галерея", "image", "add-gallery", !busy, ::choosePhotos)
                    AttachmentAction("Файл", "file", "add-attachment", !busy) { picker.launch(arrayOf("*/*")) }
                    AttachmentAction("Записать голос", "voice", "record-voice", !busy) {
                        voicePermission.launch(android.Manifest.permission.RECORD_AUDIO)
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                message?.let { Text(it, modifier = Modifier.testTag("attachment-message")) }
                if (items.isEmpty() && !busy) Text("Пока нет вложений")
            }
            items(items, key = { it.id }) { item ->
                Card(Modifier.fillMaxWidth().testTag("attachment-" + item.id),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    var menu by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        AttachmentThumbnail(item, uriFor, Modifier.size(56.dp).clickable(enabled = !busy) { show(item) })
                        Column(Modifier.weight(1f).clickable(enabled = !busy) { show(item) }) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val format = item.name.substringAfterLast('.', "").takeIf { it.isNotBlank() && it.length <= 8 }?.uppercase(Locale.ROOT)
                                ?: item.mime.substringAfter('/')
                            Text(format + " · " + readableSize(item.bytes), style = MaterialTheme.typography.bodySmall)
                        }
                        Box {
                            IconButton(onClick = { menu = true }, enabled = !busy) { Text("⋮", style = MaterialTheme.typography.headlineSmall) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                CompactMenuItem(text = { Text("Открыть") }, onClick = { menu = false; show(item) })
                                CompactMenuItem(text = { Text("Открыть с помощью…") }, onClick = { menu = false; open(item, choose = true) })
                                CompactMenuItem(text = { Text("Переименовать") }, onClick = { menu = false; renameText = item.name; rename = item })
                                CompactMenuItem(text = { Text("Удалить", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; remove = item })
                            }
                        }
                    }
                }
            }
        }
    }
    preview?.let { item ->
        if (item.mime.startsWith("image/")) PhotoPreview(items.filter { it.mime.startsWith("image/") }, item.id,
            uriFor, { preview = null; open(it, choose = true) }, { preview = null })
        else CompactDialog({ preview = null }, header = { CompactTitle(item.name) }, footer = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactAction("Закрыть", { preview = null }, Modifier.weight(1f))
                CompactAction("Открыть с помощью…", { preview = null; open(item, choose = true) }, Modifier.weight(1f))
            }
        }) {
            val uri = remember(item.id) { runCatching { uriFor(item) }.getOrNull() }
            if (uri != null) AudioPreview(uri) else Text("Аудиофайл недоступен", color = MaterialTheme.colorScheme.error)
        }
    }
    if (voiceOpen) VoiceRecordingDialog(onDismiss = { voiceOpen = false }, onSave = { file ->
        onCapture(captureUri(file), file)
        voiceOpen = false
    })
    rename?.let { item ->
        val valid = renameText.isNotBlank() && renameText.length <= 200 &&
            renameText.none { it == '/' || it == '\\' || it.isISOControl() }
        CompactAlertDialog(onDismissRequest = { rename = null }, title = { Text("Переименовать вложение") },
            text = { CompactNumber(renameText,{ renameText=it.take(200) },Modifier.fillMaxWidth(),"Имя файла",
                error=!valid,numeric=false,fieldTag="attachment-rename-input") },
            confirmButton = { CompactAction("Сохранить",{ rename=null; onRename(item,renameText.trim()) },Modifier.fillMaxWidth(),filled=true,enabled=valid) },
            dismissButton = { TextButton(onClick = { rename = null }) { Text("Отмена") } })
    }
    remove?.let { item ->
        CompactDeleteDialog("Удалить вложение?",
            "Локальная копия «" + item.name + "» будет удалена. Исходный файл не затрагивается.",
            "confirm-delete-attachment", onDismiss = { remove = null },
            onConfirm = { remove = null; onRemove(item) })
    }
    openError?.let { error ->
        CompactAlertDialog(onDismissRequest = { openError = null }, title = { Text("Не удалось выполнить действие") },
            text = { Text(error) }, confirmButton = { TextButton(onClick = { openError = null }) { Text("Закрыть") } })
    }
}

@Composable
private fun RowScope.AttachmentAction(label: String, glyph: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).testTag(tag),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 5.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AttachmentGlyph(glyph, Modifier.size(22.dp))
            Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun AttachmentGlyph(kind: String, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val w = size.width; val h = size.height; val stroke = 1.7.dp.toPx()
        fun line(x: Float, y: Float, x2: Float, y2: Float) = drawLine(ink, Offset(w*x,h*y), Offset(w*x2,h*y2),stroke)
        when (kind) {
            "voice" -> {
                drawRoundRect(ink, Offset(w*.38f,h*.08f), DrawSize(w*.24f,h*.49f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w*.12f), style = Stroke(stroke))
                drawArc(ink, 0f, 180f, false, Offset(w*.23f,h*.24f), DrawSize(w*.54f,h*.48f), style = Stroke(stroke))
                line(.50f,.72f,.50f,.90f)
                line(.35f,.90f,.65f,.90f)
            }
            "camera" -> {
                drawRoundRect(ink, Offset(w*.07f,h*.25f), DrawSize(w*.86f,h*.64f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w*.1f), style = Stroke(stroke))
                drawCircle(ink,w*.19f,Offset(w*.5f,h*.57f),style=Stroke(stroke))
                line(.30f,.25f,.36f,.12f); line(.36f,.12f,.64f,.12f); line(.64f,.12f,.70f,.25f)
            }
            "image" -> {
                drawRect(ink,Offset(w*.08f,h*.10f),DrawSize(w*.84f,h*.80f),style=Stroke(stroke))
                drawCircle(ink,w*.09f,Offset(w*.72f,h*.32f),style=Stroke(stroke))
                line(.12f,.78f,.38f,.44f); line(.38f,.44f,.62f,.78f); line(.55f,.68f,.76f,.48f); line(.76f,.48f,.90f,.70f)
            }
            else -> {
                line(.22f,.08f,.62f,.08f); line(.62f,.08f,.82f,.30f); line(.82f,.30f,.82f,.92f)
                line(.82f,.92f,.22f,.92f); line(.22f,.92f,.22f,.08f); line(.62f,.08f,.62f,.30f); line(.62f,.30f,.82f,.30f)
                line(.34f,.49f,.70f,.49f); line(.34f,.65f,.70f,.65f)
            }
        }
    }
}

@Composable
private fun AttachmentThumbnail(item: AttachmentEntity, uriFor: (AttachmentEntity) -> Uri, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val thumbnail by produceState<ImageBitmap?>(null, item.id, item.bytes, item.name) {
        value = if (item.mime.startsWith("image/")) withContext(Dispatchers.IO) {
            runCatching {
                val uri = uriFor(item)
                val systemThumbnail = if (Build.VERSION.SDK_INT >= 29)
                    runCatching { context.contentResolver.loadThumbnail(uri, Size(128,128), null).asImageBitmap() }.getOrNull()
                    else null
                systemThumbnail ?: run {
                    val resolver = context.contentResolver
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,options) }
                    var sample = 1
                    while (maxOf(options.outWidth, options.outHeight) / sample > 256) sample *= 2
                    options.inJustDecodeBounds = false; options.inSampleSize = sample
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,options)?.asImageBitmap() }
                }
            }.getOrNull()
        } else null
    }
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center) {
        val bitmap = thumbnail
        if (bitmap != null) Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else AttachmentGlyph(when { item.mime.startsWith("image/") -> "image"; item.mime.startsWith("audio/") -> "voice"; else -> "file" }, Modifier.size(28.dp))
    }
}
