package com.listamia.app.domain

import com.listamia.app.data.*
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class TaskUrgencyTest {
    private val now=LocalDateTime.of(2026,11,29,15,57)
    private val task=TaskEntity("test",now.toLocalDate().toEpochDay(),"Встреча",TaskCategory.WORK,
        startMinute=16*60+57,createdAtEpochMillis=1,updatedAtEpochMillis=1)
    @Test fun boundariesAndCompletion(){
        assertTrue(TaskUrgency.startsWithinHour(task,now))
        assertFalse(TaskUrgency.startsWithinHour(task,now.minusMinutes(1)))
        assertTrue(TaskUrgency.startsWithinHour(task,now.plusMinutes(60)))
        assertFalse(TaskUrgency.startsWithinHour(task,now.plusMinutes(61)))
        assertFalse(TaskUrgency.startsWithinHour(task.copy(startMinute=null),now))
        assertFalse(TaskUrgency.startsWithinHour(task.copy(status=TaskStatus.DONE),now))
        assertFalse(TaskUrgency.startsWithinHour(task.copy(dateEpochDay=task.dateEpochDay+1),now))
        assertTrue(TaskUrgency.startsWithinHour(task.copy(dateEpochDay=task.dateEpochDay+1,startMinute=15),
            now.withHour(23).withMinute(30)))
    }
}
