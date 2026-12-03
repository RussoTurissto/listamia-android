package com.listamia.app.ui.today

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.listamia.app.data.AttachmentStorage
import com.listamia.app.ui.RecordingWaveform
import java.io.File

private enum class VoiceQuality(val label: String, val rates: List<Int>) {
    STANDARD("Стандартное", listOf(128000)),
    HIGH("Высокое", listOf(160000, 128000)),
}

@Composable
internal fun VoiceRecordingDialog(onDismiss: () -> Unit, onSave: (File) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var file by remember { mutableStateOf<File?>(null) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var startedAt by remember { mutableStateOf(0L) }
    var elapsed by remember { mutableStateOf(0L) }
    var committedTime by remember { mutableStateOf(0L) }
    var paused by remember { mutableStateOf(false) }
    var waveform by remember { mutableStateOf(emptyList<Float>()) }
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val preferences = remember(context) { context.getSharedPreferences("listamia_voice", Context.MODE_PRIVATE) }
    var quality by remember(preferences) {
        mutableStateOf(VoiceQuality.entries.firstOrNull { it.name == preferences.getString("quality", null) } ?: VoiceQuality.HIGH)
    }
    val microphones = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.getSystemService(AudioManager::class.java)?.getDevices(AudioManager.GET_DEVICES_INPUTS).orEmpty().toList()
        } else emptyList()
    }
    var microphone by remember { mutableStateOf<AudioDeviceInfo?>(null) }
    var routedName by remember { mutableStateOf<String?>(null) }
    var selectedRate by remember { mutableIntStateOf(0) }

    LaunchedEffect(recorder, paused) {
        val active = recorder ?: return@LaunchedEffect
        while (!paused) {
            elapsed = committedTime + SystemClock.elapsedRealtime() - startedAt
            val peak = runCatching { active.maxAmplitude }.getOrDefault(0) / 32768f
            waveform = (waveform + peak).takeLast(48)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                routedName = runCatching { active.routedDevice?.productName?.toString() }.getOrNull() ?: routedName
            }
            delay(100)
        }
    }

    fun togglePause() {
        val active = recorder ?: return
        try {
            if (paused) {
                active.resume()
                startedAt = SystemClock.elapsedRealtime()
            } else {
                active.pause()
                committedTime += SystemClock.elapsedRealtime() - startedAt
                elapsed = committedTime
            }
            paused = !paused
        } catch (_: RuntimeException) {
            error = "Не удалось изменить режим записи."
        }
    }

    fun stopRecording() {
        val active = recorder ?: return
        recorder = null
        if (!paused && startedAt > 0L) elapsed = committedTime + SystemClock.elapsedRealtime() - startedAt
        try {
            active.stop()
            ready = file?.length()?.let { it > 0 } == true
        } catch (_: RuntimeException) {
            error = "Не удалось завершить запись. Попробуйте записать ещё раз."
        } finally {
            active.release()
        }
    }

    fun startRecording() {
        file?.delete()
        file = null
        ready = false
        error = null
        routedName = null
        elapsed = 0
        committedTime = 0
        paused = false
        waveform = emptyList()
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
            fun startWithRate(rate: Int): MediaRecorder {
                val active = MediaRecorder()
                try {
                    active.setAudioSource(MediaRecorder.AudioSource.MIC)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && microphone != null) {
                        check(active.setPreferredDevice(microphone)) { "Выбранный микрофон недоступен." }
                    }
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
            var failure: Exception? = null
            for (rate in quality.rates) {
                try {
                    recorder = startWithRate(rate)
                    selectedRate = rate
                    break
                } catch (e: Exception) {
                    destination.delete()
                    failure = e
                }
            }
            if (recorder == null) throw requireNotNull(failure)
            startedAt = SystemClock.elapsedRealtime()
        } catch (_: Exception) {
            recorder?.release()
            recorder = null
            error = "Не удалось включить микрофон. Проверьте доступ к нему."
        }
    }
    DisposableEffect(lifecycle) {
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
                recorder != null -> {
                    Text((if (paused) "Пауза · " else "Запись · ") + audioTime(elapsed))
                    routedName?.let { Text(it) }
                    if (selectedRate != quality.rates.first()) Text("Выбрано совместимое качество записи.")
                    RecordingWaveform(waveform)
                    CompactAction(if (paused) "Продолжить" else "Пауза", ::togglePause, Modifier.fillMaxWidth())
                    CompactAction("Остановить запись", ::stopRecording, Modifier.fillMaxWidth())
                }
                ready && draft != null -> AudioPreview(android.net.Uri.fromFile(draft))
                else -> {
                    VoiceChoice("Качество", quality, VoiceQuality.entries, VoiceQuality::label) {
                        quality = it
                        preferences.edit().putString("quality", it.name).apply()
                    }
                    if (microphones.isNotEmpty()) {
                        VoiceChoice("Микрофон", microphone, listOf(null) + microphones,
                            { it?.productName?.toString() ?: "Системный" }) { microphone = it }
                    }
                    CompactAction("Начать запись", ::startRecording, Modifier.fillMaxWidth(), filled = true)
                }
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

@Composable
private fun <T> VoiceChoice(
    label: String,
    current: T,
    options: List<T>,
    name: (T) -> String,
    select: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label)
        Box {
            CompactAction(name(current), { expanded = true }, Modifier.fillMaxWidth())
            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(text = { Text(name(option)) }, onClick = {
                        expanded = false
                        select(option)
                    })
                }
            }
        }
    }
}
