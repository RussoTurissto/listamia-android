package com.listamia.app.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class AttachmentNameMergeTest {
    @Test fun oneDeviceCanRenameWithoutReplacingTheOtherDevicesIndependentEdit() {
        assertEquals(AttachmentNameMerge.APPLY_PC, mergeAttachmentName("old", "old", "pc"))
        assertEquals(AttachmentNameMerge.APPLY_PHONE, mergeAttachmentName("old", "phone", "old"))
        assertEquals(AttachmentNameMerge.CONFLICT, mergeAttachmentName("old", "phone", "pc"))
        assertEquals(AttachmentNameMerge.CONFLICT, mergeAttachmentName(null, "phone", "pc"))
        assertEquals(AttachmentNameMerge.AGREED, mergeAttachmentName("old", "new", "new"))
    }
}
