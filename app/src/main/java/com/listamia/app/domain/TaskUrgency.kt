package com.listamia.app.domain

import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import java.time.LocalDateTime
import java.time.LocalDate
import java.time.temporal.ChronoUnit

object TaskUrgency {
    fun startsWithinHour(task:TaskEntity,now:LocalDateTime):Boolean {
        val minute=task.startMinute ?: return false
        if(minute !in 0..1439 || task.status !in setOf(TaskStatus.PLANNED,TaskStatus.NOT_DONE)) return false
        val start=LocalDate.ofEpochDay(task.dateEpochDay).atStartOfDay().plusMinutes(minute.toLong())
        val remaining=ChronoUnit.MINUTES.between(now.truncatedTo(ChronoUnit.MINUTES),start)
        return remaining in 0..60
    }
}
