package com.listamia.app.ui.today

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.room.withTransaction
import com.listamia.app.data.ListamiaDatabase
import com.listamia.app.data.MIGRATION_1_2
import com.listamia.app.data.MIGRATION_2_3
import com.listamia.app.data.MIGRATION_3_4
import com.listamia.app.data.AttachmentEntity
import com.listamia.app.data.AttachmentStorage
import com.listamia.app.data.taskAttachmentOwner
import android.net.Uri
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.DailyNoteEntity
import com.listamia.app.data.TaskStatus
import com.listamia.app.domain.Recurrence
import com.listamia.app.domain.TaskDraft
import com.listamia.app.notifications.ReminderScheduler
import com.listamia.app.notifications.ReminderPolicy
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReminderNavigation(val day: Long, val task: TaskEntity?, val overdue: Boolean = false)

data class NoteEdit(val text: String, val saving: Boolean = true, val error: String? = null)

class TodayViewModel(application: Application) : AndroidViewModel(application) {
    private val database = com.listamia.app.data.ListamiaStore.get(application)
    private val dao = database.taskDao()
    private val templateDao=database.templateDao()
    val templates=templateDao.observeAll().stateIn(viewModelScope,SharingStarted.Eagerly,emptyList())
    fun saveTemplate(draft:TaskDraft,name:String,onComplete:(String?)->Unit){
        viewModelScope.launch {
            try{
                val template=com.listamia.app.data.TaskTemplate.from(draft,name)
                attachmentLock.withLock { database.withTransaction{
                    val old=templateDao.all()
                    require(old.size<com.listamia.app.data.TaskTemplate.MAX){"Слишком много шаблонов"}
                    require(old.none{it.name.equals(template.name,true)}){"Шаблон с таким названием уже существует"}
                    require(template.customCategoryId==null||categoryDao.all().any{it.id==template.customCategoryId}){"Категория больше не существует"}
                    templateDao.upsert(template)
                }}
                onComplete(null)
            }catch(e:CancellationException){throw e}
            catch(e:Exception){onComplete(e.localizedMessage?:"Не удалось сохранить шаблон")}
        }
    }
    fun deleteTemplate(id:String,onComplete:(String?)->Unit){
        viewModelScope.launch{
            try{attachmentLock.withLock{templateDao.delete(id)};onComplete(null)}
            catch(e:CancellationException){throw e}
            catch(e:Exception){onComplete(e.localizedMessage?:"Не удалось удалить шаблон")}
        }
    }
    private val categoryDao=database.categoryDao()
    val categories=categoryDao.observeAll().stateIn(viewModelScope,SharingStarted.Eagerly,emptyList())
    fun saveCategories(items:List<com.listamia.app.data.CategoryDefinition>,onComplete:(String?)->Unit){
        viewModelScope.launch {
            try {
                require(com.listamia.app.data.CategoryCatalog.valid(items)){"Проверьте названия и параметры категорий"}
                attachmentLock.withLock { database.withTransaction {
                    val old=categoryDao.all().map{it.id}.toSet()
                    require(items.map{it.id}.toSet().containsAll(old)){"Нельзя удалить категорию с записями"}
                    categoryDao.upsert(items)
                } }
                onComplete(null)
            } catch(e:CancellationException){throw e}
            catch(e:Exception){onComplete(e.localizedMessage ?: "Не удалось сохранить категории")}
        }
    }
    private val noteDao = database.dailyNoteDao()
    private val attachmentDao = database.attachmentDao()
    private val storage = AttachmentStorage(application)
    private val attachmentLock = com.listamia.app.backup.BackupEngine.storageLock
    val attachments = attachmentDao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val attachmentBusy = MutableStateFlow(false)
    val attachmentMessage = MutableStateFlow<String?>(null)

    fun clearAttachmentMessage() { attachmentMessage.value = null }

    // Materialize a recurring instance only if a file is successfully attached to it.
    private suspend fun ensureAttachmentOwner(owner: String) {
        if (owner.startsWith("draft:")) {
            java.util.UUID.fromString(owner.removePrefix("draft:"))
            return
        }
        if (owner.startsWith("day:")) {
            LocalDate.ofEpochDay(owner.removePrefix("day:").toLong())
            return
        }
        require(owner.startsWith("task:"))
        val id = owner.removePrefix("task:")
        val existing = dao.findById(id)
        if (existing != null) {
            require(!existing.cancelled && existing.repeatRule == "NONE") { "Задача больше не существует" }
            return
        }
        val seriesId = id.substringBeforeLast(':', "")
        val day = id.substringAfterLast(':').toLongOrNull() ?: error("Задача больше не существует")
        val series = dao.findById(seriesId) ?: error("Серия больше не существует")
        require(Recurrence.matches(series, LocalDate.ofEpochDay(day))) { "Задача больше не существует" }
        dao.upsert(Recurrence.instance(series, day))
    }

    fun addAttachments(owner: String, uris: List<Uri>, captured: java.io.File? = null) {
        if (uris.isEmpty() || attachmentBusy.value) { captured?.delete(); return }
        attachmentBusy.value = true
        attachmentMessage.value = null
        viewModelScope.launch {
            val errors = mutableListOf<String>()
            try {
                attachmentLock.withLock {
                    uris.forEach { uri ->
                        var copied: AttachmentEntity? = null
                        try {
                            val item = storage.copy(owner, uri)
                            copied = item
                            database.withTransaction {
                                ensureAttachmentOwner(owner)
                                attachmentDao.insert(item)
                            }
                            copied = null
                        } catch (error: Exception) {
                            copied?.let { withContext(NonCancellable) { runCatching { storage.remove(it) } } }
                            if (error is CancellationException) throw error
                            errors += error.localizedMessage ?: "Не удалось прикрепить файл"
                        }
                    }
                }
                attachmentMessage.value = if (errors.isEmpty()) "Файлы добавлены" else errors.joinToString("\n")
            } finally {
                captured?.delete()
                attachmentBusy.value = false
            }
        }
    }

    fun renameAttachment(item: AttachmentEntity, name: String) {
        if (attachmentBusy.value) return
        val clean = name.trim()
        if (clean.isBlank() || clean.length > 200 || clean.any { it == '/' || it == '\\' || it.isISOControl() }) {
            attachmentMessage.value = "Недопустимое имя файла"
            return
        }
        attachmentBusy.value = true
        viewModelScope.launch {
            try {
                attachmentLock.withLock { attachmentDao.rename(item.id, clean) }
                attachmentMessage.value = "Вложение переименовано"
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { attachmentMessage.value = error.localizedMessage ?: "Не удалось переименовать вложение" }
            finally { attachmentBusy.value = false }
        }
    }

    fun attachmentUri(item: AttachmentEntity): Uri = storage.openUri(item)

    fun removeAttachment(item: AttachmentEntity) {
        if (attachmentBusy.value) return
        attachmentBusy.value = true
        attachmentMessage.value = null
        viewModelScope.launch {
            try {
                attachmentLock.withLock {
                    // Delete metadata only after removing the copy; on failure allow retry.
                    storage.remove(item)
                    attachmentDao.delete(item.id)
                }
                attachmentMessage.value = "Вложение удалено"
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { attachmentMessage.value = error.localizedMessage ?: "Не удалось удалить вложение" }
            finally { attachmentBusy.value = false }
        }
    }

    val notes = noteDao.observeAll()
        .stateIn<List<DailyNoteEntity>?>(viewModelScope, SharingStarted.Eagerly, null)
    private val _noteEdits = MutableStateFlow<Map<Long, NoteEdit>>(emptyMap())
    val noteEdits: kotlinx.coroutines.flow.StateFlow<Map<Long, NoteEdit>> = _noteEdits
    private val writingDays = mutableSetOf<Long>()

    // One writer per day; changes arriving during a write replace the pending text.
    // Writes start immediately and survive closing the editor / Activity recreation.
    fun saveNote(day: Long, text: String) {
        _noteEdits.value = _noteEdits.value + (day to NoteEdit(text))
        if (!writingDays.add(day)) return
        viewModelScope.launch {
            try {
                while (true) {
                    val edit = _noteEdits.value[day] ?: break
                    try {
                        attachmentLock.withLock {
                            if (_noteEdits.value[day] != edit) return@withLock
                            if (edit.text.isBlank()) noteDao.deleteByDay(day)
                            else noteDao.upsert(DailyNoteEntity(day, edit.text, System.currentTimeMillis()))
                        }
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        if (_noteEdits.value[day] != edit) continue
                        _noteEdits.value = _noteEdits.value + (day to edit.copy(
                            saving = false, error = exception.localizedMessage ?: "Не удалось сохранить заметку"))
                        break
                    }
                    if (_noteEdits.value[day] == edit) {
                        _noteEdits.value = _noteEdits.value + (day to edit.copy(saving = false))
                        break
                    }
                }
            } finally {
                writingDays.remove(day)
            }
        }
    }

    fun onBackupRestored() { taskUndo.value=null; _noteEdits.value=emptyMap(); reminderNavigation.value=null; refreshOverdue() }
    val reminderNavigation = MutableStateFlow<ReminderNavigation?>(null)
    fun openReminder(id: String?, day: Long) {
        viewModelScope.launch {
            val task=id?.let { ReminderPolicy.resolve(dao.all(),it,day,LocalDateTime.now()) }
            reminderNavigation.value=ReminderNavigation(day,task)
        }
    }
    fun openOverdueReminder() {
        refreshOverdue()
        reminderNavigation.value=ReminderNavigation(LocalDate.now().toEpochDay(),null,overdue=true)
    }
    fun consumeReminderNavigation() { reminderNavigation.value=null }
    private fun refreshAfterTaskChange() {
        val app = getApplication<Application>()
        ReminderScheduler.kick(app)
        com.listamia.app.widget.DiaryWidget.refresh(app)
    }

    val selectedDate = MutableStateFlow(LocalDate.now())
    val clock = MutableStateFlow(LocalDateTime.now())
    val rows = dao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val tasks = combine(selectedDate, rows, clock) { day, all, now -> Recurrence.tasksOn(all, day, now) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val overdue = combine(rows, clock) { all, now -> Recurrence.unfinished(all, now) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init { refreshOverdue() }

    fun chooseDate(date: LocalDate) {
        selectedDate.value = date
        refreshOverdue()
    }

    fun refreshOverdue() {
        viewModelScope.launch {
            val now = LocalDateTime.now()
            clock.value = now
            attachmentLock.withLock {
                dao.markOverdue(now.toLocalDate().toEpochDay(), now.hour * 60 + now.minute, System.currentTimeMillis())
            }
        }
    }

    fun seriesFor(task: TaskEntity): TaskEntity? = rows.value.firstOrNull { it.id == task.seriesId && it.repeatRule != "NONE" }

    private suspend fun resolve(task: TaskEntity): TaskEntity? {
        val stored = dao.findById(task.id)
        if (stored != null) return stored.takeUnless { it.cancelled }
        val series = task.seriesId?.let { dao.findById(it) } ?: return null
        val day = task.occurrenceDay ?: return null
        if (!Recurrence.matches(series, LocalDate.ofEpochDay(day))) return null
        return Recurrence.effectiveStatus(Recurrence.instance(series, day), LocalDateTime.now())
    }

    private suspend fun removeDraftCopies(items: List<AttachmentEntity>) {
        for (item in items) {
            storage.remove(item)
            attachmentDao.delete(item.id)
        }
    }

    suspend fun discardDraftAttachments(owner: String) {
        require(owner.startsWith("draft:"))
        attachmentLock.withLock { removeDraftCopies(attachmentDao.forOwner(owner)) }
    }

    suspend fun cleanAbandonedDrafts(active: String) {
        attachmentLock.withLock {
            removeDraftCopies(attachmentDao.abandoned(active, System.currentTimeMillis() - 7 * 86400000L))
        }
    }

    fun save(draft: TaskDraft, hint: TaskEntity?, draftOwner: String? = null, onComplete: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                require(draft.validate().isEmpty()) { "Проверьте поля задачи" }
                val destination = attachmentLock.withLock { database.withTransaction {
                    val original = if (draft.id == null) null else
                        (hint?.let { resolve(it) } ?: dao.findById(draft.id))
                            ?: error("Задача больше не существует")
                    if (hint != null && original != null && hint.seriesId == null && database.syncJournalDao().peer() != null) {
                        val overdueOnly = hint.status == TaskStatus.PLANNED && original.status == TaskStatus.NOT_DONE &&
                            original.copy(status = hint.status, updatedAtEpochMillis = hint.updatedAtEpochMillis) == hint
                        val overdueDisplay = hint.status == TaskStatus.NOT_DONE && original.status == TaskStatus.PLANNED &&
                            original.copy(status = hint.status) == hint
                        require(hint == original || overdueOnly || overdueDisplay) { "Задача изменилась на другом устройстве. Откройте её заново." }
                    }
                    val entity = draft.toEntity(original, System.currentTimeMillis())
                    entity.customCategoryId?.let { id ->
                        require(categoryDao.all().any{it.id==id}){"Категория больше не существует"}
                    }
                    if (original?.seriesId != null) {
                        require(entity.repeatRule == "NONE")
                        dao.upsert(entity)
                    } else if (original != null && original.repeatRule != "NONE" && entity.repeatRule == "NONE") {
                        val overrides = dao.all().filter { it.seriesId == original.id && !it.cancelled }
                        dao.deleteSeries(original.id)
                        overrides.forEach { dao.upsert(it.copy(seriesId = null, occurrenceDay = null)) }
                        if (overrides.none { it.dateEpochDay == entity.dateEpochDay && it.occurrenceDay == original.dateEpochDay })
                            dao.upsert(entity)
                    } else {
                        dao.upsert(entity)
                        if (original != null && original.repeatRule != "NONE" && entity.repeatRule != "NONE") {
                            // Propagate inherited fields; preserve individual edits, moved dates and statuses.
                            dao.all().filter { it.seriesId == original.id && !it.cancelled }.forEach { item ->
                                dao.upsert(item.copy(
                                    title = if (item.title == original.title) entity.title else item.title,
                                    category = if (item.categoryKey() == original.categoryKey()) entity.category else item.category,
                                    customCategoryId = if(item.categoryKey()==original.categoryKey())entity.customCategoryId else item.customCategoryId,
                                    priority = if (item.priority == original.priority) entity.priority else item.priority,
                                    startMinute = if (item.startMinute == original.startMinute && item.endMinute == original.endMinute) entity.startMinute else item.startMinute,
                                    endMinute = if (item.startMinute == original.startMinute && item.endMinute == original.endMinute) entity.endMinute else item.endMinute,
                                    durationDays=if(item.durationDays==original.durationDays)entity.durationDays else item.durationDays,
                                    description = if (item.description == original.description) entity.description else item.description,
                                    checklistData = if (item.checklistData == com.listamia.app.domain.TaskChecklist.reset(original.checklistData)) entity.checklistData else item.checklistData,
                                    reminderOffsets = if (item.reminderOffsets == original.reminderOffsets) entity.reminderOffsets else item.reminderOffsets,
                                    reminderMinute = if (item.reminderMinute == original.reminderMinute) entity.reminderMinute else item.reminderMinute,
                                    updatedAtEpochMillis = entity.updatedAtEpochMillis,
                                ))
                            }
                        }
                        if (entity.repeatRule != "NONE" && original != null &&
                            original.repeatRule == "NONE" && (original.status != TaskStatus.PLANNED ||
                                com.listamia.app.domain.TaskChecklist.decode(draft.checklistData).any{it.done})) {
                            val first = Recurrence.nextDates(entity.repeatRule, entity.repeatInterval, entity.repeatDays,
                                LocalDate.ofEpochDay(entity.dateEpochDay), entity.repeatUntilDay, entity.repeatCount, 1).first()
                            dao.upsert(Recurrence.instance(entity, first.toEpochDay()).copy(status = original.status,checklistData=draft.checklistData))
                        }
                    }
                    val day = LocalDate.ofEpochDay(entity.dateEpochDay)
                    val destinationDay = if (entity.repeatRule == "NONE") day else
                        Recurrence.nextDates(entity.repeatRule, entity.repeatInterval, entity.repeatDays, day,
                            entity.repeatUntilDay, entity.repeatCount, 1).first()
                    if (original != null && original.repeatRule == "NONE" && entity.repeatRule != "NONE") {
                        val owner = taskAttachmentOwner(original.id)
                        if (attachmentDao.forOwner(owner).isNotEmpty()) {
                            val first = Recurrence.instance(entity, destinationDay.toEpochDay())
                            if (dao.findById(first.id) == null)
                                dao.upsert(first.copy(status = original.status))
                            attachmentDao.moveOwner(owner, taskAttachmentOwner(first.id))
                        }
                    }
                    if (draftOwner != null) {
                        require(original == null && draftOwner.startsWith("draft:"))
                        if (attachmentDao.forOwner(draftOwner).isNotEmpty()) {
                            val taskId = if (entity.repeatRule == "NONE") entity.id else {
                                val first = Recurrence.instance(entity, destinationDay.toEpochDay())
                                dao.upsert(first)
                                first.id
                            }
                            attachmentDao.moveOwner(draftOwner, taskAttachmentOwner(taskId))
                        }
                    }
                    destinationDay
                } }
                chooseDate(destination)
                refreshAfterTaskChange()
                onComplete(null)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                onComplete(exception.localizedMessage ?: "Не удалось сохранить задачу")
            }
        }
    }

    fun moveTasks(tasks:List<TaskEntity>,day:Long,onComplete:(String?)->Unit)=
        moveTasksInternal(tasks,day,true,onComplete)

    fun moveOverdueTasks(tasks:List<TaskEntity>,day:Long,onComplete:(String?)->Unit)=
        moveTasksInternal(tasks,day,false,onComplete)

    private fun moveTasksInternal(tasks:List<TaskEntity>,day:Long,navigate:Boolean,onComplete:(String?)->Unit){
        viewModelScope.launch{
            try{
                require(tasks.isNotEmpty()&&day>=LocalDate.now().toEpochDay()){"Выберите задачи и дату"}
                val returnDay=selectedDate.value
                val changes=attachmentLock.withLock{database.withTransaction{
                    val now=System.currentTimeMillis()
                    val currentOverdue = if(navigate) null else Recurrence.unfinished(dao.all(), LocalDateTime.now()).map { it.id }.toSet()
                    tasks.distinctBy{it.id}.filter{it.dateEpochDay!=day}.also {
                        require(it.isNotEmpty()){"Выберите другую дату"}
                    }.map{task->
                        val latest=resolve(task)?:error("Задача больше не существует")
                        require(latest.dateEpochDay==task.dateEpochDay && (currentOverdue==null || latest.id in currentOverdue)){"Задача уже изменилась"}
                        val stored=dao.findById(latest.id)!=null
                        val next=com.listamia.app.domain.TaskMove.moved(latest,day,now)
                        dao.upsert(next)
                        UndoChange(latest,next,stored)
                    }
                }}
                taskUndo.value=TaskUndo(changes,if(navigate) returnDay else null)
                if(navigate) chooseDate(LocalDate.ofEpochDay(day))
                refreshAfterTaskChange();onComplete(null)
            }catch(e:CancellationException){throw e}
            catch(e:Exception){onComplete(e.localizedMessage?:"Не удалось перенести задачи")}
        }
    }

    fun changeChecklist(task: TaskEntity,itemId:String,done:Boolean,onError:(String)->Unit={}){
        viewModelScope.launch {
            try {
                attachmentLock.withLock { database.withTransaction {
                    val latest=resolve(task) ?: error("Задача больше не существует")
                    dao.upsert(latest.copy(checklistData=com.listamia.app.domain.TaskChecklist.toggle(latest.checklistData,itemId,done),
                        updatedAtEpochMillis=System.currentTimeMillis()))
                } }
            } catch(exception:CancellationException){throw exception}
            catch(exception:Exception){onError(exception.localizedMessage ?: "Не удалось сохранить подзадачу")}
        }
    }

    data class UndoChange(val before: TaskEntity, val after: TaskEntity, val wasStored: Boolean)
    data class TaskUndo(val changes: List<UndoChange>, val returnDay: LocalDate? = null)
    val taskUndo = MutableStateFlow<TaskUndo?>(null)

    fun changeStatus(task: TaskEntity, status: TaskStatus, onError: (String) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val undo = attachmentLock.withLock { database.withTransaction {
                    val latest = resolve(task) ?: error("Задача больше не существует")
                    val stored = dao.findById(latest.id) != null
                    val next = latest.copy(status = status, updatedAtEpochMillis = System.currentTimeMillis())
                    dao.upsert(next)
                    TaskUndo(listOf(UndoChange(latest, next, stored)))
                } }
                taskUndo.value = undo
                refreshAfterTaskChange()
            } catch (exception: CancellationException) { throw exception }
            catch (exception: Exception) { onError(exception.localizedMessage ?: "Не удалось изменить статус") }
        }
    }

    // All selected occurrences change in a single transaction, with one undo token.
    fun changeOverdueStatus(tasks:List<TaskEntity>,status:TaskStatus,onComplete:(String?)->Unit) {
        viewModelScope.launch {
            try {
                require(tasks.isNotEmpty() && status in listOf(TaskStatus.DONE,TaskStatus.MISSED))
                val undo=attachmentLock.withLock { database.withTransaction {
                    val current=Recurrence.unfinished(dao.all(),LocalDateTime.now()).associateBy{it.id}
                    val now=System.currentTimeMillis()
                    val changes=tasks.distinctBy{it.id}.map { task ->
                        val latest=current[task.id]?.takeIf{it.dateEpochDay==task.dateEpochDay}
                            ?: error("Задача уже изменилась")
                        val stored=dao.findById(latest.id)
                        val before=stored ?: latest
                        val next=latest.copy(status=status,updatedAtEpochMillis=now)
                        dao.upsert(next)
                        UndoChange(before,next,stored!=null)
                    }
                    TaskUndo(changes)
                } }
                taskUndo.value=undo
                refreshAfterTaskChange()
                onComplete(null)
            } catch(e:CancellationException){throw e}
            catch(e:Exception){onComplete(e.localizedMessage?:"Не удалось изменить задачи")}
        }
    }

    fun clearTaskUndo(token: TaskUndo) {
        if (taskUndo.value == token) taskUndo.value = null
    }

    fun undoTaskAction(token: TaskUndo, onComplete: (String?) -> Unit) {
        if (taskUndo.value != token) { onComplete("Действие уже недоступно для отмены"); return }
        taskUndo.value = null
        viewModelScope.launch {
            try {
                attachmentLock.withLock { database.withTransaction {
                    // Validate all changed rows before reverting the group. Never overwrite later edits.
                    token.changes.forEach { change ->
                        require(dao.findById(change.after.id) == change.after) { "Задача уже изменилась" }
                    }
                    token.changes.forEach { change ->
                        if (!change.wasStored && attachmentDao.forOwner(taskAttachmentOwner(change.after.id)).isEmpty()) {
                            val series = change.before.seriesId?.let { dao.findById(it) }
                            require(series != null && Recurrence.matches(series, LocalDate.ofEpochDay(requireNotNull(change.before.occurrenceDay)))) { "Серия уже изменилась" }
                            dao.deleteById(change.after.id)
                        } else dao.upsert(change.before.copy(updatedAtEpochMillis = System.currentTimeMillis()))
                    }
                } }
                token.returnDay?.let(::chooseDate)
                refreshAfterTaskChange()
                onComplete(null)
            } catch (exception: CancellationException) { throw exception }
            catch (exception: Exception) { onComplete(exception.localizedMessage ?: "Не удалось отменить изменение") }
        }
    }

    fun delete(task: TaskEntity, entireSeries: Boolean = false, onComplete: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                attachmentLock.withLock {
                val removed = database.withTransaction {
                    val files = if (entireSeries && task.seriesId != null)
                        attachmentDao.forSeries(taskAttachmentOwner(task.seriesId))
                    else attachmentDao.forOwner(taskAttachmentOwner(task.id))
                    files.forEach { attachmentDao.delete(it.id) }
                    if (entireSeries && task.seriesId != null) dao.deleteSeries(task.seriesId)
                    else if (task.seriesId != null) {
                        val latest = resolve(task) ?: error("Задача больше не существует")
                        dao.upsert(latest.copy(cancelled = true, updatedAtEpochMillis = System.currentTimeMillis()))
                    } else dao.deleteById(task.id)
                    files
                }
                // Metadata and task deletion are atomic. A failed physical cleanup is reported.
                refreshAfterTaskChange()
                removed.forEach { storage.remove(it) }
                }
                onComplete(null)
            } catch (exception: CancellationException) { throw exception }
            catch (exception: Exception) { onComplete(exception.localizedMessage ?: "Не удалось удалить задачу") }
        }
    }

    // The process-wide database also serves the alarm receiver and worker.
    override fun onCleared() { super.onCleared() }
}
