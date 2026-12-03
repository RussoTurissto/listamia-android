package com.listamia.app.ui.today

import android.database.sqlite.SQLiteException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.listamia.app.R
import com.listamia.app.data.ListamiaStore
import com.listamia.app.notifications.ReminderScheduler
import com.listamia.app.sync.DiaryConflictChoice
import com.listamia.app.sync.DiaryConflictView
import com.listamia.app.sync.DiaryCatalogSync
import com.listamia.app.sync.DiaryAttachmentSync
import com.listamia.app.sync.AttachmentNameConflict
import com.listamia.app.sync.AttachmentDeletionReview
import com.listamia.app.sync.DiaryNoteSync
import com.listamia.app.sync.DiaryTaskSync
import com.listamia.app.sync.LanPairing
import com.listamia.app.sync.LanPairingStorage
import com.listamia.app.sync.LanTaskCache
import com.listamia.app.sync.LanTaskCacheStorage
import com.listamia.app.sync.LanTaskEdit
import com.listamia.app.sync.LanTaskResult
import com.listamia.app.sync.LanTaskSnapshot
import com.listamia.app.sync.LanUnpairedException
import com.listamia.app.sync.NoteConflict
import com.listamia.app.widget.DiaryWidget
import java.io.IOException
import java.io.File
import java.security.GeneralSecurityException
import java.util.UUID
import javax.net.ssl.SSLException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun rememberLanConnection(): LanConnectionState? {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state = remember(context, scope) {
        val database = ListamiaStore.get(context)
        val diary = DiaryTaskSync(database) {
            ReminderScheduler.kick(context)
            DiaryWidget.refresh(context)
        }
        LanConnectionState(LanTaskCacheStorage(context), LanPairingStorage(context), diary, DiaryNoteSync(database),
            DiaryCatalogSync(database), DiaryAttachmentSync(database, File(context.filesDir, "attachments")), scope,
            testMode = context.resources.getBoolean(R.bool.listamia_lan_demo_mode))
    }
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            state.restore()
            while (true) {
                state.reconnect()
                delay(4000)
            }
        }
    }
    return state
}

internal class LanConnectionState(
    private val storage: LanTaskCacheStorage,
    private val credentials: LanPairingStorage,
    private val diary: DiaryTaskSync,
    private val notes: DiaryNoteSync,
    private val catalog: DiaryCatalogSync,
    private val attachments: DiaryAttachmentSync,
    private val scope: CoroutineScope,
    val testMode: Boolean,
) {
    var cache by mutableStateOf(storage.read())
        private set
    var pairing by mutableStateOf<LanPairing?>(null)
        private set
    var status by mutableStateOf("")
        private set
    var checking by mutableStateOf(false)
        private set
    var pendingEnrollment by mutableStateOf(false)
        private set
    var diaryStatus by mutableStateOf("")
        private set
    var conflicts by mutableStateOf(emptyList<DiaryConflictView>())
        private set
    var conflictMessage by mutableStateOf("")
        private set
    var moreConflicts by mutableStateOf(false)
        private set
    var noteConflicts by mutableStateOf(emptyList<NoteConflict>())
        private set
    var moreNoteConflicts by mutableStateOf(false)
        private set
    var noteStatus by mutableStateOf("")
        private set
    var catalogStatus by mutableStateOf("")
        private set
    var attachmentStatus by mutableStateOf("")
        private set
    var attachmentNameConflict by mutableStateOf<AttachmentNameConflict?>(null)
        private set
    var attachmentDeletion by mutableStateOf<AttachmentDeletionReview?>(null)
        private set
    var noteConflictMessage by mutableStateOf("")
        private set
    private var lastConflict: DiaryConflictView? = null
    @Volatile var editorOpen = false
    private var restored = false

    suspend fun restore() {
        if (restored) return
        checking = true
        try {
            val saved = withContext(Dispatchers.IO) { credentials.active() to (credentials.pending() != null) }
            pairing = saved.first
            pendingEnrollment = saved.second
        } catch (_: GeneralSecurityException) {
            status = "Не удалось прочитать сохранённое подключение. Сопрягите телефон заново."
        } catch (_: IOException) {
            status = "Не удалось прочитать сохранённое подключение. Сопрягите телефон заново."
        } catch (_: IllegalArgumentException) {
            status = "Сопрягите телефон заново."
        } finally {
            checking = false
        }
        restored = true
    }

    fun reconnect() {
        if (pendingEnrollment) enroll() else pairing?.let(::synchronize)
    }

    fun loadNoteConflicts(more: Boolean = false) {
        if (checking) return
        checking = true
        scope.launch {
            try {
                noteConflictMessage = ""
                refreshNoteConflicts(more)
            } catch (_: SQLiteException) {
                noteConflictMessage = "Не удалось открыть список конфликтов заметок."
            } finally {
                checking = false
            }
        }
    }

    fun resolveNoteConflict(conflict: NoteConflict, keep: DiaryConflictChoice) {
        val connection = pairing ?: return
        if (checking) return
        checking = true
        scope.launch {
            try {
                val resolved = withContext(Dispatchers.IO) { notes.resolve(connection, conflict, keep) }
                noteConflictMessage = if (resolved) "Версия заметки сохранена." else "Заметка изменилась. Сравните версии ещё раз."
                refreshNoteConflicts(false)
            } catch (error: IOException) {
                noteConflictMessage = error.message ?: "Не удалось согласовать версии."
            } catch (_: SQLiteException) {
                noteConflictMessage = "Не удалось сохранить выбранную заметку."
            } finally {
                checking = false
            }
        }
    }

    private suspend fun refreshNoteConflicts(more: Boolean) {
        val before = if (more) noteConflicts.lastOrNull()?.day ?: Long.MAX_VALUE else Long.MAX_VALUE
        val page = withContext(Dispatchers.IO) { notes.conflicts(before) }
        noteConflicts = if (more) noteConflicts + page else page
        moreNoteConflicts = page.size == 12
    }

    fun enableDiary() {
        val connection = pairing ?: return
        if (checking) return
        checking = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { diary.enable(connection) }
                diaryStatus = "Обмен дневником включён."
            } catch (error: IOException) {
                diaryStatus = error.message ?: "Не удалось включить обмен задачами."
            } catch (_: SQLiteException) {
                diaryStatus = "Не удалось открыть журнал обмена задачами."
            } finally {
                checking = false
            }
        }
    }

    fun loadConflicts(more: Boolean = false) {
        if (checking) return
        checking = true
        conflictMessage = ""
        scope.launch {
            try {
                val next = withContext(Dispatchers.IO) { diary.conflictViews(lastConflict?.entry.takeIf { more }) }
                showConflictPage(next, more)
            } catch (_: SQLiteException) {
                conflictMessage = "Не удалось открыть список конфликтов."
            } finally {
                checking = false
            }
        }
    }

    fun resolveConflict(conflict: DiaryConflictView, choice: DiaryConflictChoice) {
        val connection = pairing ?: return
        if (checking) return
        checking = true
        conflictMessage = ""
        scope.launch {
            try {
                val resolved = withContext(Dispatchers.IO) { diary.resolve(connection, conflict, choice) }
                showConflictPage(withContext(Dispatchers.IO) { diary.conflictViews() }, more = false)
                conflictMessage = if (resolved) "Выбранная версия сохранена." else "Задача изменилась. Сравните обновлённые версии."
            } catch (error: IOException) {
                conflictMessage = error.message ?: "Не удалось применить выбранную версию."
            } catch (_: SQLiteException) {
                conflictMessage = "Не удалось сохранить выбранную версию."
            } finally {
                checking = false
            }
        }
    }

    private fun showConflictPage(page: List<DiaryConflictView>, more: Boolean) {
        conflicts = if (more) (conflicts + page).distinctBy { it.entry.taskId } else page
        lastConflict = page.lastOrNull()
        moreConflicts = page.size == 12
    }

    fun enroll(raw: String? = null) {
        if (checking) return
        checking = true
        status = "Подключаем телефон…"
        scope.launch {
            try {
                val enrollment = withContext(Dispatchers.IO) {
                    if (raw != null) credentials.prepare(raw) else credentials.pending()
                } ?: throw IOException("Создайте новый QR-код на ПК.")
                pendingEnrollment = true
                val result = withContext(Dispatchers.IO) {
                    enrollment.finish()
                    credentials.activate(enrollment.phone)
                    if (testMode) enrollment.phone.exchange() else null
                }
                pairing = enrollment.phone
                pendingEnrollment = false
                if (result != null) applyResult(result, null)
                status = "Телефон сопряжён с Листамией на ПК."
            } catch (error: LanUnpairedException) {
                pendingEnrollment = withContext(Dispatchers.IO) { runCatching { credentials.clearPending() }.isFailure }
                status = error.message.orEmpty()
            } catch (error: IllegalArgumentException) {
                status = error.message.orEmpty()
            } catch (_: SSLException) {
                status = "Сертификат ПК не подтверждён. Получите новый QR-код на ПК."
            } catch (_: GeneralSecurityException) {
                status = "Не удалось сохранить защищённое подключение."
            } catch (error: IOException) {
                status = "Не удалось подключиться к ПК. ${error.message.orEmpty()}"
            } finally {
                checking = false
            }
        }
    }

    fun forget() {
        if (checking) return
        checking = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { credentials.clear() }
                pairing = null
                pendingEnrollment = false
                status = "Подключение удалено с телефона."
            } catch (error: IOException) {
                status = error.message.orEmpty()
            } finally {
                checking = false
            }
        }
    }

    fun queue(snapshot: LanTaskSnapshot, value: String): Boolean {
        return try {
            val edit = LanTaskEdit(snapshot.storeId, UUID.randomUUID().toString(), snapshot.revision, value.trim())
            save(cache.copy(pending = edit, conflict = false))
            status = "Правка в очереди."
            pairing?.let(::synchronize)
            true
        } catch (error: IOException) {
            status = error.message.orEmpty()
            false
        }
    }

    fun keepPcVersion() {
        try {
            save(cache.copy(pending = null, conflict = false))
            status = "Оставлена версия ПК."
        } catch (error: IOException) {
            status = error.message.orEmpty()
        }
    }

    private fun save(next: LanTaskCache) {
        if (next != cache && !storage.save(next)) throw IOException("Не удалось записать тестовую задачу на телефон.")
        cache = next
    }

    private fun applyResult(result: LanTaskResult, sent: LanTaskEdit?) {
        val acknowledged = sent != null && cache.pending == sent && !result.conflict
        save(LanTaskCache(result.task, if (acknowledged) null else cache.pending,
            conflict = cache.conflict || result.conflict))
    }

    private fun synchronize(connection: LanPairing) {
        if (checking) return
        checking = true
        scope.launch {
            try {
                val sent = cache.pending.takeUnless { cache.conflict }
                val result = withContext(Dispatchers.IO) {
                    if (testMode) connection.exchange(sent) else {
                        connection.checkConnection()
                        null
                    }
                }
                if (result != null) applyResult(result, sent)
                status = when {
                    cache.conflict -> "ПК уже изменил задачу. Ваша правка сохранена на телефоне."
                    cache.pending != null -> "Правка в очереди."
                    result != null -> "ПК доступен. Ревизия ${result.task.revision}."
                    else -> "ПК доступен."
                }
                synchronizeCatalog(connection)
                synchronizeDiary(connection)
                synchronizeNotes(connection)
                synchronizeAttachments(connection)
            } catch (_: LanUnpairedException) {
                pairing = null
                status = "ПК отклонил сохранённое подключение. Сопрягите телефон заново."
            } catch (_: SSLException) {
                pairing = null
                status = "Сертификат ПК не подтверждён. Сопрягите телефон заново."
            } catch (error: IOException) {
                status = if (cache.pending != null) "Правка в очереди. ${error.message.orEmpty()}"
                    else "Не удалось подключиться к ПК. ${error.message.orEmpty()}"
            } finally {
                checking = false
            }
        }
    }

    private suspend fun synchronizeDiary(connection: LanPairing) {
        try {
            val result = withContext(Dispatchers.IO) { diary.synchronize(connection) { editorOpen } }
            if (result != null) diaryStatus = when {
                result.conflicts > 0 -> "Конфликты задач: ${result.conflicts}. Обе версии сохранены."
                result.pending > 0 -> "Задач в очереди: ${result.pending}."
                else -> "Задачи дневника обновлены."
            }
        } catch (error: IOException) {
            diaryStatus = error.message ?: "Изменения дневника ожидают обмена."
        } catch (_: SQLiteException) {
            diaryStatus = "Изменения дневника ожидают обмена. Журнал пока недоступен."
        }
    }

    private suspend fun synchronizeNotes(connection: LanPairing) {
        try {
            val result = withContext(Dispatchers.IO) { notes.synchronize(connection) { editorOpen } }
            if (result != null) noteStatus = when {
                result.conflicts > 0 -> "Конфликты заметок: ${result.conflicts}."
                result.pending -> "Заметки ожидают обмена."
                else -> "Обмен заметками завершён."
            }
        } catch (_: java.io.EOFException) {
            noteStatus = "ПК не подтвердил обмен заметками."
        } catch (error: IOException) {
            noteStatus = error.message ?: "Заметки ожидают обмена."
        } catch (_: SQLiteException) {
            noteStatus = "Журнал обмена заметками пока недоступен."
        }
    }

    private suspend fun synchronizeCatalog(connection: LanPairing) {
        try {
            when (withContext(Dispatchers.IO) { catalog.synchronize(connection) { editorOpen } }) {
                true -> catalogStatus = ""
                false -> catalogStatus = "Конфликт категорий. Изменения сохранены на обоих устройствах."
                null -> Unit
            }
        } catch (_: IOException) {
            catalogStatus = "ПК пока не подтвердил обмен категориями."
        } catch (_: SQLiteException) {
            catalogStatus = "Журнал категорий пока недоступен."
        }
    }

    private suspend fun synchronizeAttachments(connection: LanPairing) {
        try {
            val update = withContext(Dispatchers.IO) { attachments.synchronize(connection) { editorOpen } }
            if (update != null) attachmentStatus = update
            refreshAttachmentDecisions()
        } catch (_: IOException) {
            attachmentStatus = "Вложения ожидают обмена."
        } catch (_: SQLiteException) {
            attachmentStatus = "Журнал вложений пока недоступен."
        }
    }

    private suspend fun refreshAttachmentDecisions() {
        val (name, deletion) = withContext(Dispatchers.IO) {
            attachments.firstRenameConflict() to attachments.firstDeletionReview()
        }
        attachmentNameConflict = name
        attachmentDeletion = deletion
    }

    fun reviewAttachmentDeletion(shown: AttachmentDeletionReview, keep: Boolean) {
        val connection = pairing ?: return
        if (checking) return
        checking = true
        scope.launch {
            try {
                val resolved = withContext(Dispatchers.IO) { attachments.reviewDeletion(connection, shown, keep) }
                attachmentStatus = when {
                    !resolved -> "Вложение изменилось. Дождитесь следующего обмена."
                    keep -> "Копия сохранена."
                    else -> "Оставшаяся копия удалена."
                }
                if (resolved) refreshAttachmentDecisions()
            } catch (_: IOException) {
                attachmentStatus = "Не удалось подтвердить действие с вложением."
            } catch (_: SQLiteException) {
                attachmentStatus = "Не удалось сохранить решение по вложению."
            } finally {
                checking = false
            }
        }
    }

    fun resolveAttachmentName(shown: AttachmentNameConflict, keepPhone: Boolean) {
        val connection = pairing ?: return
        if (checking) return
        checking = true
        scope.launch {
            try {
                val resolved = withContext(Dispatchers.IO) { attachments.resolveName(connection, shown, keepPhone) }
                if (resolved) {
                    attachmentStatus = "Название вложения согласовано."
                    attachmentNameConflict = withContext(Dispatchers.IO) { attachments.firstRenameConflict() }
                } else attachmentStatus = "Название изменилось. Дождитесь следующего обмена."
            } catch (_: IOException) {
                attachmentStatus = "ПК пока не подтвердил название вложения."
            } catch (_: SQLiteException) {
                attachmentStatus = "Не удалось сохранить название вложения."
            } finally {
                checking = false
            }
        }
    }
}

@Composable
internal fun LanConnectionSettings(state: LanConnectionState) {
    val cache = state.cache
    var code by remember { mutableStateOf("") }
    var scannedCode by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf(cache.pending?.title ?: cache.task?.title.orEmpty()) }
    var base by remember { mutableStateOf<LanTaskSnapshot?>(null) }
    var showConflicts by remember { mutableStateOf(false) }
    var showNoteConflicts by remember { mutableStateOf(false) }
    var confirmAttachmentDeletion by remember { mutableStateOf<AttachmentDeletionReview?>(null) }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { scan -> scannedCode = scan.contents }

    LaunchedEffect(scannedCode, state.checking) {
        val scanned = scannedCode ?: return@LaunchedEffect
        if (!state.checking) {
            scannedCode = null
            state.enroll(scanned)
        }
    }
    LaunchedEffect(cache.task, cache.pending, base) {
        if (base == null) title = cache.pending?.title ?: cache.task?.title.orEmpty()
    }
    LaunchedEffect(state.pairing) {
        if (state.pairing != null) code = ""
    }

    if (state.pairing == null) {
        OutlinedButton(enabled = !state.checking, onClick = {
            scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt("Наведите камеру на QR-код Листамии на ПК").setBeepEnabled(false).setOrientationLocked(false))
        }) { Text("Сканировать QR-код") }
        OutlinedTextField(code, { if (it.length <= 160) code = it },
            label = { Text("Ввести код вручную") }, singleLine = true, enabled = !state.checking,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        OutlinedButton(enabled = code.isNotBlank() && !state.checking, onClick = { state.enroll(code) }) { Text("Подключиться") }
    }
    if (state.pendingEnrollment) OutlinedButton(enabled = !state.checking, onClick = { state.enroll() }) {
        Text("Повторить сопряжение")
    }
    if (state.pairing != null || state.pendingEnrollment) OutlinedButton(enabled = !state.checking, onClick = state::forget) {
        Text("Забыть ПК")
    }
    if (state.pairing != null) OutlinedButton(enabled = !state.checking, onClick = state::enableDiary) {
        Text("Включить обмен дневником")
    }
    if (state.pairing != null) Text("Обмениваются одиночные задачи, категории, заметки и добавленные файлы.")
    OutlinedButton(enabled = !state.checking, onClick = { state.loadConflicts(); showConflicts = true }) {
        Text("Конфликты задач")
    }
    if (showConflicts) DiaryConflictsDialog(state) { showConflicts = false }
    OutlinedButton(enabled = !state.checking, onClick = { state.loadNoteConflicts(); showNoteConflicts = true }) {
        Text("Конфликты заметок")
    }
    if (showNoteConflicts) NoteConflictsDialog(state) { showNoteConflicts = false }
    if (state.noteStatus.isNotEmpty()) Text(state.noteStatus)
    if (state.catalogStatus.isNotEmpty()) Text(state.catalogStatus)
    if (state.attachmentStatus.isNotEmpty()) Text(state.attachmentStatus)
    if (state.pairing != null) state.attachmentNameConflict?.let { conflict ->
        Text("Разные названия одного вложения")
        Text("На телефоне · ${conflict.local}")
        Text("На ПК · ${conflict.remote}")
        OutlinedButton(enabled = !state.checking, onClick = { state.resolveAttachmentName(conflict, keepPhone = true) }) {
            Text("Использовать название с телефона")
        }
        OutlinedButton(enabled = !state.checking, onClick = { state.resolveAttachmentName(conflict, keepPhone = false) }) {
            Text("Использовать название с ПК")
        }
    }
    if (state.pairing != null) state.attachmentDeletion?.let { pending ->
        val deletedOn = if (pending is AttachmentDeletionReview.Phone) "на ПК" else "на телефоне"
        Text("«${pending.name}» удалён $deletedOn. На втором устройстве осталась копия.")
        OutlinedButton(enabled = !state.checking, onClick = { state.reviewAttachmentDeletion(pending, keep = true) }) {
            Text("Оставить копию")
        }
        OutlinedButton(enabled = !state.checking, onClick = { confirmAttachmentDeletion = pending }) {
            Text("Удалить копию")
        }
    }
    confirmAttachmentDeletion?.let { pending ->
        val destination = if (pending is AttachmentDeletionReview.Phone) "с телефона" else "с ПК"
        CompactAlertDialog(
            onDismissRequest = { confirmAttachmentDeletion = null },
            title = { Text("Удалить оставшуюся копию?") },
            text = { Text("«${pending.name}» будет удалён $destination.") },
            confirmButton = {
                TextButton(enabled = !state.checking && state.attachmentDeletion == pending, onClick = {
                    confirmAttachmentDeletion = null
                    state.reviewAttachmentDeletion(pending, keep = false)
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { confirmAttachmentDeletion = null }) { Text("Отмена") } },
        )
    }
    if (state.diaryStatus.isNotEmpty()) Text(state.diaryStatus)
    if (state.status.isNotEmpty()) Text(state.status)
    val task = cache.task
    if (state.testMode && task != null) {
        Text("Тестовая задача · ревизия ${task.revision}")
        OutlinedTextField(title, { value ->
            if (value.length <= 500) {
                if (base == null) base = task
                title = value
            }
        }, enabled = cache.pending == null, label = { Text("Название тестовой задачи") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedButton(enabled = base != null && cache.pending == null && title.isNotBlank(), onClick = {
            base?.let { if (state.queue(it, title)) base = null }
        }) { Text("Сохранить тестовую задачу") }
        if (cache.conflict && cache.pending != null) {
            Text("Версия на ПК: ${task.title}")
            OutlinedButton(onClick = state::keepPcVersion) { Text("Оставить версию ПК") }
            OutlinedButton(onClick = { state.queue(task, cache.pending.title) }) { Text("Применить мою правку") }
        }
    }
}
