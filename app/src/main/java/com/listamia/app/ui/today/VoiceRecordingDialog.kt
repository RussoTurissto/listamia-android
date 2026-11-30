package com.listamia.app.ui.today

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import android.media.MediaRecorder
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.listamia.app.data.AttachmentStorage
import java.io.File

@Composable
internal fun VoiceRecordingDialog(onDismiss: () -> Unit, onSave: (File) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var file by remember { mutableStateOf<File?>(null) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var startedAt by remember { mutableStateOf(0L) }
    var elapsed by remember { mutableStateOf(0L) }
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(recorder) {
        while (recorder != null && startedAt > 0L) {
            elapsed = SystemClock.elapsedRealtime() - startedAt
            delay(250)
        }
    }

    fun stopRecording() {
        val active = recorder ?: return
        recorder = null
        if (startedAt > 0L) elapsed = SystemClock.elapsedRealtime() - startedAt
        try {
            active.stop()
            ready = file?.length()?.let { it > 0 } == true
        } catch (_: RuntimeException) {
            error = "Не удалось завершить запись. Попробуйте записать ещё раз."
        } finally {
            active.release()
        }
    }

    DisposableEffect(lifecycle) {
        try {
            check(context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED)
            val directory = File(context.cacheDir, "attachment-voice")
            check(directory.isDirectory || directory.mkdirs())
            directory.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86400000L }
                ?.forEach { it.delete() }
            val destination = File.createTempFile("Голос-", ".m4a", directory)
            file = destination
            // Prefer a higher AAC bit rate; preserve the known compatible profile as fallback.
            @Suppress("DEPRECATION")
            fun startWithRate(rate: Int): MediaRecorder {
                val active = MediaRecorder()
                try {
                    active.setAudioSource(MediaRecorder.AudioSource.MIC)
                    active.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    active.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    active.setAudioChannels(1)
                    active.setAudioSamplingRate(48000)
                    active.setAudioEncodingBitRate(rate)
                    active.setMaxFileSize(AttachmentStorage.MAX_BYTES - 65536)
                    active.setOutputFile(destination.absolutePath)
                    active.setOnInfoListener { source, code, _ ->
                        if (source === recorder && code == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) stopRecording()
                    }
                    active.setOnErrorListener { source, _, _ ->
                        if (source === recorder) {
                            stopRecording()
                            ready = false
                            error = "Запись прервана. Попробуйте ещё раз."
                        }
                    }
                    active.prepare()
                    active.start()
                    return active
                } catch (e: Exception) {
                    active.release()
                    throw e
                }
            }
            recorder = try { startWithRate(160000) } catch (_: Exception) {
                destination.delete()
                startWithRate(128000)
            }
            startedAt = SystemClock.elapsedRealtime()
        } catch (_: Exception) {
            recorder?.release()
            recorder = null
            error = "Не удалось включить микрофон. Проверьте доступ к нему."
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                stopRecording()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            stopRecording()
            file?.delete()
        }
    }

    CompactAlertDialog(onDismissRequest = onDismiss, title = { Text("Запись голоса") },
        text = {
            val draft = file
            when {
                recorder != null -> { Text("Запись · " + audioTime(elapsed)); CompactAction("Остановить запись", ::stopRecording, Modifier.fillMaxWidth()) }
                ready && draft != null -> AudioPreview(android.net.Uri.fromFile(draft))
            }
            error?.let { Text(it) }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = {
                file?.let { draft ->
                    try {
                        onSave(draft)
                        file = null // The attachment importer now owns the temporary file.
                    } catch (_: Exception) {
                        error = "Не удалось добавить запись во вложения"
                    }
                }
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } })
}
