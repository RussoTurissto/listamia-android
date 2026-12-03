package com.listamia.app.sync

import com.listamia.app.data.SyncTaskConflict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiaryConflictOperationTest {
    @Test fun sameChoiceCanBeRetriedAndChangesUseDifferentOperations() {
        val installation = "6a4e2813-cdf9-4c81-a28c-b01cb1f9a230"
        val conflict = SyncTaskConflict("task", "phone version", null, 24, false)
        val operation = conflictOperation(installation, conflict)
        assertEquals(operation, conflictOperation(installation, conflict.copy()))
        assertTrue(operation.length <= 100)
        assertNotEquals(operation, conflictOperation(installation, conflict.copy(revision = 25)))
        assertNotEquals(operation, conflictOperation(installation, conflict.copy(local = null)))
        assertNotEquals(operation, conflictOperation(installation, conflict.copy(taskId = "other")))
    }
}
