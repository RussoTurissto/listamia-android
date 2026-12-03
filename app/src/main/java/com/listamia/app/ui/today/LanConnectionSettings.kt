package com.listamia.app.ui.today

import android.database.sqlite.SQLiteException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.listamia.app.sync.LanSyncRuntime
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.withLock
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
    val database = remember(context) { ListamiaStore.get(context) }
    val state = remember(context, scope) {
        val diary = DiaryTaskSync(database) {
            ReminderScheduler.kick(context)
            DiaryWidget.refresh(context)
        }
        LanConnectionState(LanTaskCacheStorage(context), LanPairingStorage(context), diary, DiaryNoteSync(database),
            DiaryCatalogSync(database), DiaryAttachmentSync(database, File(context.filesDir, "attachments")), scope,
            testMode = context.resources.getBoolean(R.bool.listamia_lan_demo_mode), context = context)
    }
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            LanSyncRuntime.foreground.set(true)
            try {
                state.restore()
                launch {
                    database.invalidationTracker.createFlow("sync_task_changes", "sync_task_conflicts", "sync_task_peer").collect {
                        val journal = database.syncJournalDao()
                        state.updateQueue(journal.pendingCount(), journal.conflicts(), journal.peer() != null)
                    }
                }
                launch {
                    database.invalidationTracker.createFlow("tasks", "daily_notes", "attachments", "task_categories",
                        emitInitialState = false).collect {
                        if (!state.editorOpen) state.reconnect()
                    }
                }
                while (true) {
                    state.reconnect()
                    delay(if (state.pairing == null) 8000L else if (state.reachable) 4000L else 12000L)
                }
            } finally {
                LanSyncRuntime.foreground.set(false)
                LanSyncRuntime.request(context)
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
    private val context: android.content.Context,
) {
    var cache by mutableStateOf(storage.read())
        private set
    var pairing by mutableStateOf<LanPairing?>(null)
        private set
    var reachable by mutableStateOf(false)
        private set
    var lastExchange by mutableStateOf(0L)
        private set
    var pendingTasks by mutableStateOf(0)
        private set
    var taskConflicts by mutableStateOf(0)
        private set
    var diaryEnabled by mutableStateOf(false)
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
        set(value) {
            val wasOpen = field
            field = value
            if (wasOpen && !value) reconnect()
        }
    private var restored = false

    private fun launchSync(block: suspend CoroutineScope.() -> Unit) = scope.launch {
        LanSyncRuntime.mutex.withLock { block() }
    }

    private fun resetConnectionStatus() {
        reachable = false
        lastExchange = 0L
        diaryEnabled = false
        diaryStatus = ""
        noteStatus = ""
        catalogStatus = ""
        attachmentStatus = ""
        attachmentNameConflict = null
        attachmentDeletion = null
    }

    fun updateQueue(pending: Int, conflicts: Int, enabled: Boolean) {
        pendingTasks = pending
        taskConflicts = conflicts
        diaryEnabled = enabled && pairing != null
    }

    suspend fun restore() {
        if (restored) {
            if (pairing != null) lastExchange = LanSyncRuntime.lastExchange(context)
            reachable = false
            return
        }
        checking = true
        try {
            val saved = withContext(Dispatchers.IO) { credentials.active() to (credentials.pending() != null) }
            pairing = saved.first
            pendingEnrollment = saved.second
            lastExchange = if (pairing != null) LanSyncRuntime.lastExchange(context) else 0L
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
        launchSync {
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
        launchSync {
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
        launchSync {
            try {
                withContext(Dispatchers.IO) { diary.enable(connection) }
                diaryEnabled = true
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
        launchSync {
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
        launchSync {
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
        launchSync {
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
                resetConnectionStatus()
                LanSyncRuntime.clearLastExchange(context)
                pairing = enrollment.phone
                reachable = true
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
        launchSync {
            try {
                withContext(Dispatchers.IO) { credentials.clear() }
                pairing = null
                pendingEnrollment = false
                resetConnectionStatus()
                LanSyncRuntime.clearLastExchange(context)
                status = "Подключение удалено с телефона. Локальные данные сохранены."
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
        launchSync {
            try {
                val sent = cache.pending.takeUnless { cache.conflict }
                val result = withContext(Dispatchers.IO) {
                    if (testMode) connection.exchange(sent) else {
                        connection.checkConnection()
                        null
                    }
                }
                if (result != null) applyResult(result, sent)
                reachable = true
                status = when {
                    cache.conflict -> "ПК уже изменил задачу. Ваша правка сохранена на телефоне."
                    cache.pending != null -> "Правка в очереди."
                    result != null -> "ПК доступен. Ревизия ${result.task.revision}."
                    else -> "ПК доступен."
                }
                val catalogOk = synchronizeCatalog(connection)
                val tasksOk = synchronizeDiary(connection)
                val notesOk = synchronizeNotes(connection)
                val attachmentsOk = synchronizeAttachments(connection)
                if (catalogOk && tasksOk && notesOk && attachmentsOk) {
                    lastExchange = LanSyncRuntime.recordExchange(context)
                }
            } catch (_: LanUnpairedException) {
                pairing = null
                resetConnectionStatus()
                status = "ПК отклонил сохранённое подключение. Сопрягите телефон заново."
            } catch (_: SSLException) {
                pairing = null
                resetConnectionStatus()
                status = "Сертификат ПК не подтверждён. Сопрягите телефон заново."
            } catch (error: IOException) {
                reachable = false
                status = if (cache.pending != null) "Правка в очереди. ${error.message.orEmpty()}"
                    else "Не удалось подключиться к ПК. ${error.message.orEmpty()}"
            } finally {
                checking = false
            }
        }
    }

    private suspend fun synchronizeDiary(connection: LanPairing): Boolean {
        try {
            val result = withContext(Dispatchers.IO) { diary.synchronize(connection) { editorOpen } }
            diaryEnabled = result != null || diaryEnabled
            if (result != null) diaryStatus = when {
                result.conflicts > 0 -> "Конфликты задач: ${result.conflicts}. Обе версии сохранены."
                result.pending > 0 -> "Задач в очереди: ${result.pending}."
                else -> "Задачи дневника обновлены."
            }
            return result != null
        } catch (error: IOException) {
            diaryStatus = error.message ?: "Изменения дневника ожидают обмена."
        } catch (_: SQLiteException) {
            diaryStatus = "Изменения дневника ожидают обмена. Журнал пока недоступен."
        }
        return false
    }

    private suspend fun synchronizeNotes(connection: LanPairing): Boolean {
        try {
            val result = withContext(Dispatchers.IO) { notes.synchronize(connection) { editorOpen } }
            if (result != null) noteStatus = when {
                result.conflicts > 0 -> "Конфликты заметок: ${result.conflicts}."
                result.pending -> "Заметки ожидают обмена."
                else -> "Обмен заметками завершён."
            }
            return result != null
        } catch (_: java.io.EOFException) {
            noteStatus = "ПК не подтвердил обмен заметками."
        } catch (error: IOException) {
            noteStatus = error.message ?: "Заметки ожидают обмена."
        } catch (_: SQLiteException) {
            noteStatus = "Журнал обмена заметками пока недоступен."
        }
        return false
    }

    private suspend fun synchronizeCatalog(connection: LanPairing): Boolean {
        try {
            val result = withContext(Dispatchers.IO) { catalog.synchronize(connection) { editorOpen } }
            when (result) {
                true -> catalogStatus = ""
                false -> catalogStatus = "Конфликт категорий. Изменения сохранены на обоих устройствах."
                null -> Unit
            }
            return result == true
        } catch (_: IOException) {
            catalogStatus = "ПК пока не подтвердил обмен категориями."
        } catch (_: SQLiteException) {
            catalogStatus = "Журнал категорий пока недоступен."
        }
        return false
    }

    private suspend fun synchronizeAttachments(connection: LanPairing): Boolean {
        try {
            val update = withContext(Dispatchers.IO) { attachments.synchronize(connection) { editorOpen } }
            if (update != null) attachmentStatus = update
            refreshAttachmentDecisions()
            return update != null
        } catch (_: IOException) {
            attachmentStatus = "Вложения ожидают обмена."
        } catch (_: SQLiteException) {
            attachmentStatus = "Журнал вложений пока недоступен."
        }
        return false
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
        launchSync {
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
        launchSync {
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
    var showPairing by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var confirmDisconnect by remember { mutableStateOf(false) }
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
        if (state.pairing != null) { code = ""; showPairing = false }
    }

    SyncScreenLayout(
        footer = {
            SyncMenuAction("Отключить ПК", "unlink",
                (state.pairing != null || state.pendingEnrollment) && !state.checking,
                modifier = Modifier.testTag("lan-disconnect"), chevron = false, centered = true) {
                confirmDisconnect = true
            }
        }
    ) {
    SyncStatusCard(
        title = when {
            state.pairing == null -> "ПК не подключён"
            state.reachable -> "ПК доступен"
            state.checking -> "Проверка подключения…"
            else -> "Нет связи с ПК"
        },
        reachable = state.reachable && state.pairing != null,
        pending = state.pendingTasks, conflicts = state.taskConflicts,
        detail = when {
            state.pairing == null -> "Изменения сохраняются локально"
            !state.reachable -> "Обмен продолжится после восстановления связи"
            state.lastExchange > 0 -> "Последний сеанс: " +
                java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                    .format(java.util.Date(state.lastExchange))
            else -> "Ожидание обмена"
        }
    )
    if (state.pairing == null) {
        SyncMenuAction("Подключить ПК", "refresh", !state.checking) { showPairing = true }
    } else {
        SyncMenuAction("Синхронизировать", "refresh", !state.checking, chevron = false) { state.reconnect() }
        if (!state.diaryEnabled) SyncMenuAction("Включить обмен дневником", "notebook", !state.checking, chevron = false) { state.enableDiary() }
    }
    if (showPairing) CompactDialog(onDismiss = { showPairing = false },
        header = { CompactTitle("Подключение к ПК") },
        footer = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SyncMenuAction("Закрыть", "close", true, modifier = Modifier.weight(1f), chevron = false, centered = true) {
                    showPairing = false
                }
                SyncMenuAction("Подключиться", "refresh", code.isNotBlank() && !state.checking,
                    modifier = Modifier.weight(1f), chevron = false, centered = true, filled = true) { state.enroll(code) }
            }
        }) {
        Text("Выберите способ подключения", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        SyncMenuAction("Сканировать QR-код", "qr", !state.checking, chevron = false) {
            scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt("Наведите камеру на QR-код Листамии на ПК").setBeepEnabled(false).setOrientationLocked(false))
        }
        OutlinedTextField(code, { if (it.length <= 160) code = it },
            label = { Text("Код сопряжения") }, singleLine = true, enabled = !state.checking,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp))
        if (state.pendingEnrollment) SyncMenuAction("Повторить сопряжение", "refresh", !state.checking, chevron = false) { state.enroll() }
        if (state.status.isNotEmpty()) Text(state.status, style = MaterialTheme.typography.bodySmall)
    }
    SyncMenuAction("Состояние обмена", "list", true) { showDetails = true }
    SyncMenuAction("Конфликты задач", "warning", !state.checking) { state.loadConflicts(); showConflicts = true }
    SyncMenuAction("Конфликты заметок", "file", !state.checking) { state.loadNoteConflicts(); showNoteConflicts = true }
    if (showDetails) CompactDialog(onDismiss = { showDetails = false }, header = { CompactTitle("Состояние обмена") }) {
        Text("Задач в очереди: ${state.pendingTasks} · Конфликты: ${state.taskConflicts}")
        if (state.pairing == null) Text("Нет активного подключения. Локальные данные и очередь сохранены.")
        else {
            listOf(state.diaryStatus, state.noteStatus, state.catalogStatus, state.attachmentStatus)
                .filter { it.isNotBlank() }.forEach { Text(it) }
            if (!state.reachable) Text("Ожидание подключения. Показаны результаты предыдущего сеанса.")
        }
        SyncMenuAction("Закрыть", "close", true, chevron = false) { showDetails = false }
    }
    if (showConflicts) DiaryConflictsDialog(state) { showConflicts = false }
    if (showNoteConflicts) NoteConflictsDialog(state) { showNoteConflicts = false }
    if (confirmDisconnect) CompactAlertDialog(
        onDismissRequest = { confirmDisconnect = false },
        title = { Text("Отключить ПК?") },
        text = { Text("Локальные данные и неподтверждённые изменения останутся на телефоне.") },
        confirmButton = { TextButton(onClick = { confirmDisconnect = false; state.forget() }, enabled = !state.checking) { Text("Отключить") } },
        dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { Text("Отмена") } },
    )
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
    if (state.status.isNotEmpty() && !showPairing) Text(state.status, style = MaterialTheme.typography.bodySmall)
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
}

/** Scrollable body with an independently anchored disconnect action. */
@Composable
internal fun SyncScreenLayout(footer: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().testTag("settings-scroll")
            .verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp)) { footer() }
    }
}

@Composable
internal fun SyncStatusCard(title: String, reachable: Boolean, pending: Int, conflicts: Int, detail: String) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth().testTag("lan-status"), shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceContainer, border = BorderStroke(1.dp, scheme.outlineVariant)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DiaryGlyph(if (reachable) "pc-online" else "pc-offline", Modifier.size(42.dp))
            Box(Modifier.width(1.dp).height(48.dp)) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { drawRect(scheme.outlineVariant) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Задач в очереди: $pending · Конфликты: $conflicts", style = MaterialTheme.typography.bodySmall)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun SyncMenuAction(label: String, glyph: String, enabled: Boolean,
    modifier: Modifier = Modifier, chevron: Boolean = true, centered: Boolean = false,
    filled: Boolean = false, action: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val padding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    val ink = if (!enabled) scheme.onSurface.copy(alpha = .38f) else if (filled) scheme.onPrimary else scheme.primary
    val body: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.spacedBy(9.dp)) {
            DiaryGlyph(glyph, Modifier.size(20.dp), tint = ink)
            if (centered) {
                Spacer(Modifier.width(7.dp))
                Text(label, color = ink, style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Start, modifier = Modifier.weight(1f, fill = false))
            } else {
                Text(label, modifier = Modifier.weight(1f).testTag("lan-menu-label-$label"),
                    color = ink, textAlign = TextAlign.Start, style = MaterialTheme.typography.labelLarge)
                if (chevron) DiaryGlyph("chevron", Modifier.size(16.dp), tint = ink)
            }
        }
    }
    val bounds = modifier.fillMaxWidth().heightIn(min = 48.dp)
    if (filled) Button(onClick = action, enabled = enabled, modifier = bounds, shape = shape, contentPadding = padding) { body() }
    else OutlinedButton(onClick = action, enabled = enabled, modifier = bounds, shape = shape,
        contentPadding = padding, border = BorderStroke(1.dp, if (enabled) scheme.outline else scheme.outlineVariant)) { body() }
}
