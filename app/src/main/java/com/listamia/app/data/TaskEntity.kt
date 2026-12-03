package com.listamia.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
enum class TaskCategory { WORK, PERSONAL }
@Serializable
enum class TaskStatus { PLANNED, NOT_DONE, MISSED, DONE }

@Entity(
    tableName = "tasks",
    indices = [Index(value = ["date_epoch_day"])],
)
@Serializable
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
    @ColumnInfo(defaultValue = "'NONE'") val repeatRule: String = "NONE",
    @ColumnInfo(defaultValue = "1") val repeatInterval: Int = 1,
    @ColumnInfo(defaultValue = "0") val repeatDays: Int = 0,
    val seriesId: String? = null,
    val occurrenceDay: Long? = null,
    @ColumnInfo(defaultValue = "0") val cancelled: Boolean = false,
    val repeatUntilDay: Long? = null,
    val repeatCount: Int? = null,
    val reminderOffsets: String? = null, // null: defaults; empty: disabled; CSV: minutes before
    val reminderMinute: Int? = null, // optional local time independent of start time
    @ColumnInfo(defaultValue = "''") val checklistData: String = "",
    val customCategoryId: String? = null,
    @ColumnInfo(defaultValue = "0") val durationDays:Int=0,
    @ColumnInfo(defaultValue = "''") val moveHistory:String="",
){
    fun endDay():Long=dateEpochDay+durationDays
    fun categoryKey():String=customCategoryId?:category.name
}
