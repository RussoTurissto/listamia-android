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
    val repeatUntilDay: Long? = null,
    val repeatCount: Int? = null,
) {
    fun validate() = TaskValidator.check(title, category, dateEpochDay, startMinute, endMinute) +
        if (RepeatRule.entries.none { it.name == repeatRule } || repeatInterval !in 1..999 ||
            (repeatRule == "WEEKLY" && repeatDays !in 1..127) ||
            (repeatCount != null && repeatCount !in 1..99999) ||
            (repeatUntilDay != null && repeatCount != null) ||
            (repeatRule == "NONE" && (repeatUntilDay != null || repeatCount != null)) ||
            (repeatUntilDay != null && repeatUntilDay < dateEpochDay) ||
            (repeatUntilDay != null && repeatRule == "WEEKLY" && repeatInterval in 1..999 &&
                repeatDays in 1..127 && (0L..(repeatInterval * 7L + 7)).none { offset ->
                    val date = java.time.LocalDate.ofEpochDay(dateEpochDay).plusDays(offset)
                    val week = (offset + java.time.LocalDate.ofEpochDay(dateEpochDay).dayOfWeek.value - 1) / 7
                    date.toEpochDay() <= repeatUntilDay && week % repeatInterval == 0L &&
                        (repeatDays and (1 shl (date.dayOfWeek.value - 1))) != 0
                }))
            listOf(TaskFieldError(TaskField.DATE, "Проверьте интервал, дни и окончание повторения")) else emptyList()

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
            repeatUntilDay = repeatUntilDay,
            repeatCount = repeatCount,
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
            repeatUntilDay = task.repeatUntilDay,
            repeatCount = task.repeatCount,
        )
    }
}
