package com.listamia.app.sync

import android.content.Context

internal data class LanTaskSnapshot(val storeId: String, val revision: Long, val title: String)
internal data class LanTaskEdit(val storeId: String, val id: String, val base: Long, val title: String)
internal data class LanTaskResult(val task: LanTaskSnapshot, val conflict: Boolean)

internal data class LanTaskCache(
    val task: LanTaskSnapshot? = null,
    val pending: LanTaskEdit? = null,
    val conflict: Boolean = false,
)

internal class LanTaskCacheStorage(context: Context) {
    private val preferences = context.getSharedPreferences("lan_test_task", Context.MODE_PRIVATE)

    fun read(): LanTaskCache {
        val task = preferences.getString("store", null)?.let { store ->
            LanTaskSnapshot(store, preferences.getLong("revision", 0), preferences.getString("title", "").orEmpty())
        }
        val pending = preferences.getString("pending_id", null)?.let { id ->
            LanTaskEdit(preferences.getString("pending_store", "").orEmpty(), id,
                preferences.getLong("pending_base", 0), preferences.getString("pending_title", "").orEmpty())
        }
        return LanTaskCache(task, pending, preferences.getBoolean("conflict", false))
    }

    fun save(cache: LanTaskCache): Boolean = preferences.edit()
        .putString("store", cache.task?.storeId)
        .putLong("revision", cache.task?.revision ?: 0)
        .putString("title", cache.task?.title)
        .putString("pending_id", cache.pending?.id)
        .putString("pending_store", cache.pending?.storeId)
        .putLong("pending_base", cache.pending?.base ?: 0)
        .putString("pending_title", cache.pending?.title)
        .putBoolean("conflict", cache.conflict)
        .commit()
}
