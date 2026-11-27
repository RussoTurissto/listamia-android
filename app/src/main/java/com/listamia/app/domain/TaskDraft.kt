package com.listamia.app.domain

import com.listamia.app.data.TaskCategory
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import java.util.UUID

data class TaskDraft(
    val id: String?,
    val title: String,
    val category: TaskCategory?,
    val dateEpochDay: Long,
    val priority: Boolean,
    val startMinute: Int?,
    val endMinute: Int?,
    val description: String,
    val repeatRule: String = "NONE",
    val repeatInterval: Int = 1,
    val repeatDays: Int = 0,
) {
    fun validate() = TaskValidator.check(title, category, dateEpochDay, startMinute, endMinute) +
        if (RepeatRule.entries.none { it.name == repeatRule } || repeatInterval !in 1..999 ||
            (repeatRule == "WEEKLY" && repeatDays !in 1..127))
            listOf(TaskFieldError(TaskField.DATE, "Проверьте настройки повторения")) else emptyList()

    fun toEntity(original: TaskEntity?, now: Long): TaskEntity {
        require(validate().isEmpty()) { "Недопустимые поля задачи" }
        val taskCategory = requireNotNull(category)
        return TaskEntity(
            id = original?.id ?: id ?: UUID.randomUUID().toString(),
            dateEpochDay = dateEpochDay,
            title = title.trim(),
            category = taskCategory,
            priority = priority,
            status = original?.status ?: TaskStatus.PLANNED,
            startMinute = startMinute,
            endMinute = endMinute,
            description = description,
            createdAtEpochMillis = original?.createdAtEpochMillis ?: now,
            updatedAtEpochMillis = now,
            repeatRule = repeatRule,
            repeatInterval = repeatInterval,
            repeatDays = repeatDays,
            seriesId = original?.seriesId,
            occurrenceDay = original?.occurrenceDay,
        )
    }

    companion object {
        fun from(task: TaskEntity) = TaskDraft(
            id = task.id,
            title = task.title,
            category = task.category,
            dateEpochDay = task.dateEpochDay,
            priority = task.priority,
            startMinute = task.startMinute,
            endMinute = task.endMinute,
            description = task.description,
            repeatRule = task.repeatRule,
            repeatInterval = task.repeatInterval,
            repeatDays = task.repeatDays,
        )
    }
}
