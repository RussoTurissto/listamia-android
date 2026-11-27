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
    fun invalidClockValuesAreReported() {
        val errors = TaskValidator.check("Встреча", TaskCategory.WORK, 20_000, -1, 1500)
        assertEquals(listOf(TaskField.START_TIME, TaskField.END_TIME), errors.map { it.field })
    }
}
