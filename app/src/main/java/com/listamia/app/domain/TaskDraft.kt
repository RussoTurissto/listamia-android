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
    val reminderOffsets: String? = null,
    val reminderMinute: Int? = null,
    val checklistData: String = "",
    val customCategoryId:String?=null,
    val durationDays:Int=0,
) {
    fun validate() = TaskValidator.check(title, category, dateEpochDay, startMinute, endMinute,durationDays) +
        (if (customCategoryId!=null && (category!=TaskCategory.PERSONAL || !com.listamia.app.data.CategoryCatalog.validId(customCategoryId))) listOf(TaskFieldError(TaskField.CATEGORY,"Некорректная категория")) else emptyList()) +
        (if (!TaskChecklist.valid(checklistData)) listOf(TaskFieldError(TaskField.TITLE, "Проверьте подзадачи")) else emptyList()) +
        (if (!com.listamia.app.notifications.ReminderPolicy.validOffsets(reminderOffsets) ||
            (reminderMinute != null && reminderMinute !in 0..1439))
            listOf(TaskFieldError(TaskField.DATE, "Проверьте настройки напоминаний")) else emptyList()) +
        if (!Recurrence.validPattern(repeatRule, repeatInterval, repeatDays) ||
            (repeatCount != null && repeatCount !in 1..99999) ||
            (repeatUntilDay != null && repeatCount != null) ||
            (repeatRule == "NONE" && (repeatUntilDay != null || repeatCount != null)) ||
            (repeatUntilDay != null && repeatUntilDay < dateEpochDay) ||
            (repeatRule != "NONE" && Recurrence.nextDates(repeatRule, repeatInterval, repeatDays,
                java.time.LocalDate.ofEpochDay(dateEpochDay), repeatUntilDay, repeatCount, 1).isEmpty()))
            listOf(TaskFieldError(TaskField.DATE, "Проверьте интервал, дни и окончание повторения")) else emptyList()

    fun toEntity(original: TaskEntity?, now: Long): TaskEntity {
        require(validate().isEmpty()) { "Недопустимые поля задачи" }
        val taskCategory = requireNotNull(category)
        return TaskEntity(
            id = original?.id ?: id ?: UUID.randomUUID().toString(),
            dateEpochDay = dateEpochDay,
            title = title.trim(),
            category = taskCategory,
            customCategoryId=customCategoryId,
            durationDays=durationDays,
            moveHistory=original?.moveHistory.orEmpty(),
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
            reminderOffsets = reminderOffsets,
            reminderMinute = reminderMinute,
            checklistData = if(repeatRule=="NONE") checklistData else TaskChecklist.reset(checklistData),
            seriesId = original?.seriesId,
            occurrenceDay = original?.occurrenceDay,
        )
    }

    companion object {
        // A copy is a new independent draft; never inherit a series identity or completion state.
        fun copySource(task: TaskEntity, day: Long): TaskEntity = task.copy(
            id = UUID.randomUUID().toString(), dateEpochDay = day, status = TaskStatus.PLANNED,
            repeatRule = "NONE", repeatInterval = 1, repeatDays = 0, repeatUntilDay = null,
            repeatCount = null, seriesId = null, occurrenceDay = null, cancelled = false,
            checklistData = TaskChecklist.reset(task.checklistData), moveHistory = "")

        fun from(task: TaskEntity) = TaskDraft(
            id = task.id,
            title = task.title,
            category = task.category,
            customCategoryId=task.customCategoryId,
            durationDays=task.durationDays,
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
            reminderOffsets = task.reminderOffsets,
            reminderMinute = task.reminderMinute,
            checklistData = task.checklistData,
        )
    }
}
