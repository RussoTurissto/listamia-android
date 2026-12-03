package com.listamia.app.sync

import com.listamia.app.data.SyncTaskConflict
import java.security.MessageDigest

internal fun conflictOperation(installation: String, conflict: SyncTaskConflict): String {
    val identity = "${conflict.taskId}\n${conflict.revision}\n${conflict.local.orEmpty()}"
    val hash = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray()).take(24)
        .joinToString("") { "%02x".format(it.toInt() and 255) }
    return "resolve:$installation:$hash"
}
