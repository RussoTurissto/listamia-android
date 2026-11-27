package com.listamia.app.domain

import com.listamia.app.data.TaskCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskValidatorTest {
    @Test
    fun requiredFieldsReportedTogether() {
        assertEquals(
            listOf(TaskField.TITLE, TaskField.CATEGORY, TaskField.DATE),
            TaskValidator.check("   ", null, null).map { it.field },
        )
    }

    @Test
    fun aTaskWithoutExecutionTimeIsValid() {
        assertTrue(TaskValidator.check("Позвонить", TaskCategory.PERSONAL, 20_000).isEmpty())
    }

    @Test
    fun validSameDayIntervalIsAccepted() {
        assertTrue(TaskValidator.check("Встреча", TaskCategory.WORK, 20_000, 540, 600).isEmpty())
    }

    @Test
    fun endBeforeStartIsRejected() {
        val errors = TaskValidator.check("Встреча", TaskCategory.WORK, 20_000, 600, 540)
        assertEquals(listOf(TaskField.END_TIME), errors.map { it.field })
    }

    @Test
    fun endWithoutStartIsRejected() {
        val errors = TaskValidator.check("Встреча", TaskCategory.WORK, 20_000, null, 540)
        assertEquals(listOf(TaskField.START_TIME), errors.map { it.field })
    }

    @Test
    fun invalidClockValuesAreReported() {
        val errors = TaskValidator.check("Встреча", TaskCategory.WORK, 20_000, -1, 1500)
        assertEquals(listOf(TaskField.START_TIME, TaskField.END_TIME), errors.map { it.field }.take(2))
    }
}
