package com.listamia.app.ui.today

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaPlayer
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.listamia.app.data.AttachmentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

internal fun audioTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}

@Composable
internal fun AudioPreview(uri: Uri, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var player by remember(uri) { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(uri) { mutableStateOf(false) }
    var playing by remember(uri) { mutableStateOf(false) }
    var length by remember(uri) { mutableStateOf(0) }
    var position by remember(uri) { mutableStateOf(0) }
    var error by remember(uri) { mutableStateOf(false) }
    var scrubbing by remember(uri) { mutableStateOf(false) }
    DisposableEffect(uri, lifecycle) {
        val p = MediaPlayer()
        player = p
        try {
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            p.setDataSource(context, uri)
            p.setOnPreparedListener {
                if (player === p) { length = p.duration.coerceAtLeast(0); prepared = true }
            }
            p.setOnCompletionListener { if (player === p) { playing = false; position = 0; runCatching { p.seekTo(0) } } }
            p.setOnErrorListener { _, _, _ ->
                if (player === p) { error = true; prepared = false; playing = false }
                true
            }
            p.prepareAsync()
        } catch (_: Exception) { error = true }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && prepared) {
                runCatching { p.pause() }; playing = false
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player = null
            p.release()
        }
    }
    LaunchedEffect(player, playing) {
        while (playing) {
            if (!scrubbing) position = runCatching { player?.currentPosition ?: 0 }.getOrDefault(position)
            delay(250)
        }
    }
    Column(modifier.fillMaxWidth()) {
        if (error) Text("Не удалось воспроизвести аудио", color = MaterialTheme.colorScheme.error)
        else if (!prepared) Text("Подготовка аудио…")
        else {
            Slider(value = position.toFloat().coerceIn(0f, length.coerceAtLeast(1).toFloat()),
                onValueChange = { next -> scrubbing = true; position = next.toInt() },
                onValueChangeFinished = { runCatching { player?.seekTo(position) }; scrubbing = false },
                valueRange = 0f..length.coerceAtLeast(1).toFloat(), enabled = length > 0,
                modifier = Modifier.testTag("audio-seek"))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(audioTime(position.toLong()), style = MaterialTheme.typography.labelMedium)
                Text(audioTime(length.toLong()), style = MaterialTheme.typography.labelMedium)
            }
            CompactAction(if (playing) "Пауза" else "Воспроизвести", {
                runCatching {
                    val p = requireNotNull(player)
                    if (playing) { p.pause(); position = p.currentPosition; playing = false }
                    else { p.start(); playing = true }
                }.onFailure { error = true; playing = false }
            }, Modifier.fillMaxWidth().testTag("audio-play-pause"))
        }
    }
}

@Composable
internal fun PhotoPreview(items: List<AttachmentEntity>, initialId: String,
    uriFor: (AttachmentEntity) -> Uri, onExternal: (AttachmentEntity) -> Unit, onClose: () -> Unit) {
    var selected by remember(initialId) { mutableStateOf(initialId) }
    val index = items.indexOfFirst { it.id == selected }
    val item = items.getOrNull(index)
    if (item == null) { LaunchedEffect(selected) { onClose() }; return }
    val context = LocalContext.current
    var loading by remember(item.id) { mutableStateOf(true) }
    val bitmap by produceState<ImageBitmap?>(null, item.id, item.bytes) {
        value = null
        loading = true
        value = withContext(Dispatchers.IO) {
            runCatching {
                val uri = uriFor(item)
                if (Build.VERSION.SDK_INT >= 28) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        var sample = 1
                        while (maxOf(info.size.width, info.size.height) / sample > 2400) sample *= 2
                        decoder.setTargetSampleSize(sample)
                    }.asImageBitmap()
                } else {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    var sample = 1
                    while (maxOf(options.outWidth, options.outHeight) / sample > 2400) sample *= 2
                    options.inJustDecodeBounds = false
                    options.inSampleSize = sample
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options)?.asImageBitmap() }
                }
            }.getOrNull()
        }
        loading = false
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.name, Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onClose, modifier = Modifier.testTag("photo-close")) { Text("Закрыть") }
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
                    val density = LocalDensity.current
                    val w = with(density) { maxWidth.toPx() }
                    val h = with(density) { maxHeight.toPx() }
                    var scale by remember(item.id) { mutableStateOf(1f) }
                    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }
                    val transform = rememberTransformableState { zoom, pan, _ ->
                        scale = (scale * zoom).coerceIn(1f, 4f)
                        val x = w * (scale - 1f) / 2f
                        val y = h * (scale - 1f) / 2f
                        offset = Offset((offset.x + pan.x).coerceIn(-x, x), (offset.y + pan.y).coerceIn(-y, y))
                    }
                    val image = bitmap
                    if (image != null) Image(image, item.name, Modifier.fillMaxSize().testTag("photo-image")
                        .transformable(transform).graphicsLayer {
                            scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
                        }, contentScale = ContentScale.Fit)
                    else if (loading) CircularProgressIndicator(Modifier.size(28.dp))
                    else Text("Не удалось открыть фотографию")
                }
                Text("${index + 1} из ${items.size}", Modifier.align(Alignment.CenterHorizontally),
                    style = MaterialTheme.typography.labelMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactAction("Назад", { selected = items[index - 1].id }, Modifier.weight(1f).testTag("photo-previous"), enabled = index > 0)
                    CompactAction("Далее", { selected = items[index + 1].id }, Modifier.weight(1f).testTag("photo-next"), enabled = index < items.lastIndex)
                }
                CompactAction("Открыть с помощью…", { onExternal(item) }, Modifier.fillMaxWidth())
            }
        }
    }
}
