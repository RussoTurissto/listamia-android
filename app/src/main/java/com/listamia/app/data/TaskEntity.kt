package com.listamia.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TaskCategory { WORK, PERSONAL }
enum class TaskStatus { PLANNED, NOT_DONE, MISSED, DONE }

@Entity(
    tableName = "tasks",
    indices = [Index(value = ["date_epoch_day"])],
)
data class TaskEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "date_epoch_day") val dateEpochDay: Long,
    val title: String,
    val category: TaskCategory,
    val priority: Boolean = false,
    val status: TaskStatus = TaskStatus.PLANNED,
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val description: String = "",
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)
