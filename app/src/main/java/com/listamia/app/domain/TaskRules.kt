package com.listamia.app.domain

import com.listamia.app.data.TaskCategory
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus

enum class DaySection { PRIORITY, WORK, PERSONAL, CUSTOM }

object TaskRules {
    fun sectionFor(task: TaskEntity): DaySection = when {
        task.priority -> DaySection.PRIORITY
        task.customCategoryId!=null -> DaySection.CUSTOM
        task.category == TaskCategory.WORK -> DaySection.WORK
        else -> DaySection.PERSONAL
    }

    fun forSection(tasks: List<TaskEntity>, section: DaySection): List<TaskEntity> =
        sorted(tasks.filter { sectionFor(it) == section })

    fun forCategory(tasks:List<TaskEntity>,id:String)=sorted(tasks.filter{!it.priority && it.categoryKey()==id})

    private fun sorted(tasks:List<TaskEntity>)=tasks.asSequence()
            .sortedWith(
                compareBy<TaskEntity> { statusRank(it.status) }
                    .thenBy { it.startMinute == null }
                    .thenBy { it.startMinute ?: Int.MAX_VALUE }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id },
            )
            .toList()

    private fun statusRank(status: TaskStatus): Int = when (status) {
        TaskStatus.PLANNED, TaskStatus.NOT_DONE -> 0
        TaskStatus.MISSED -> 1
        TaskStatus.DONE -> 2
    }
}
