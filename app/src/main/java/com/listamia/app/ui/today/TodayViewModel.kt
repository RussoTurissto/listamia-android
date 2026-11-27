package com.listamia.app.ui.today

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.listamia.app.data.ListamiaDatabase
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import com.listamia.app.domain.TaskDraft
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TodayViewModel(application: Application) : AndroidViewModel(application) {
    private val database = Room.databaseBuilder(
        application, ListamiaDatabase::class.java, "listamia.db"
    ).build()
    private val dao = database.taskDao()

    val selectedDate = MutableStateFlow(LocalDate.now())
    val tasks = selectedDate.flatMapLatest { dao.observeByDay(it.toEpochDay()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val overdue = selectedDate.flatMapLatest {
        dao.observeOverdue(LocalDate.now().toEpochDay())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        refreshOverdue()
    }

    fun chooseDate(date: LocalDate) {
        selectedDate.value = date
        refreshOverdue()
    }

    fun refreshOverdue() {
        viewModelScope.launch {
            val now = LocalDateTime.now()
            dao.markOverdue(
                now.toLocalDate().toEpochDay(),
                now.hour * 60 + now.minute,
                System.currentTimeMillis(),
            )
        }
    }

    fun save(draft: TaskDraft, onComplete: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                require(draft.validate().isEmpty()) { "Проверьте поля задачи" }
                val original = draft.id?.let { dao.findById(it) }
                if (draft.id != null && original == null) {
                    onComplete("Задача больше не существует")
                    return@launch
                }
                dao.upsert(draft.toEntity(original, System.currentTimeMillis()))
                onComplete(null)
                refreshOverdue()
            } catch (exception: Exception) {
                onComplete(exception.localizedMessage ?: "Не удалось сохранить задачу")
            }
        }
    }

    fun changeStatus(task: TaskEntity, status: TaskStatus, onError: (String) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val latest = dao.findById(task.id) ?: return@launch
                dao.upsert(latest.copy(status = status, updatedAtEpochMillis = System.currentTimeMillis()))
            } catch (exception: Exception) {
                onError(exception.localizedMessage ?: "Не удалось изменить статус")
            }
        }
    }

    fun delete(task: TaskEntity, onComplete: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                dao.deleteById(task.id)
                onComplete(null)
            } catch (exception: Exception) {
                onComplete(exception.localizedMessage ?: "Не удалось удалить задачу")
            }
        }
    }

    override fun onCleared() {
        database.close()
        super.onCleared()
    }
}
