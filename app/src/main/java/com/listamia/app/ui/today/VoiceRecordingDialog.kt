package com.listamia.app.ui.today

import android.media.MediaPlayer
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
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun stopPreview() {
        player?.release()
        player = null
    }

    fun stopRecording() {
        val active = recorder ?: return
        recorder = null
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
            @Suppress("DEPRECATION")
            val active = MediaRecorder()
            recorder = active
            active.setAudioSource(MediaRecorder.AudioSource.MIC)
            active.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            active.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            active.setAudioChannels(1)
            active.setAudioSamplingRate(48000)
            active.setAudioEncodingBitRate(128000)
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
        } catch (_: Exception) {
            recorder?.release()
            recorder = null
            error = "Не удалось включить микрофон. Проверьте доступ к нему."
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                stopRecording()
                stopPreview()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            stopRecording()
            stopPreview()
            file?.delete()
        }
    }

    CompactAlertDialog(onDismissRequest = onDismiss, title = { Text("Запись голоса") },
        text = {
            val draft = file
            when {
                recorder != null -> CompactAction("Остановить запись", ::stopRecording)
                ready && draft != null -> CompactAction(if (player == null) "Прослушать" else "Остановить прослушивание", {
                    if (player != null) stopPreview() else try {
                        val preview = MediaPlayer()
                        player = preview
                        preview.setDataSource(draft.absolutePath)
                        preview.setOnCompletionListener { if (it === player) stopPreview() }
                        preview.setOnErrorListener { source, _, _ ->
                            if (source === player) stopPreview()
                            error = "Не удалось воспроизвести запись"
                            true
                        }
                        preview.prepare()
                        preview.start()
                    } catch (_: Exception) {
                        stopPreview()
                        error = "Не удалось воспроизвести запись"
                    }
                })
            }
            error?.let { Text(it) }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = {
                file?.let { draft ->
                    stopPreview()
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
