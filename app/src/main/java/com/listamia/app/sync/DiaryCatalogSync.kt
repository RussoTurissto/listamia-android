package com.listamia.app.sync

import androidx.room.withTransaction
import com.listamia.app.data.CategoryDefinition
import com.listamia.app.data.ListamiaDatabase
import java.io.IOException
import kotlinx.serialization.json.Json

internal class DiaryCatalogSync(private val database: ListamiaDatabase) {
    private val peers = database.syncJournalDao()
    private val categories = database.categoryDao()

    suspend fun synchronize(connection: LanPairing, editorOpen: () -> Boolean): Boolean? {
        val peer = peers.peer() ?: return null
        if (editorOpen()) return null
        val remote = connection.pullCatalog()
        if (remote.epoch != peer.epoch) return null
        val local = currentCatalog()
        val base = peer.catalogBase?.let { Json.decodeFromString<List<CatalogCategory>>(it) } ?: emptyList()
        val merged = mergeCatalog(base, local, remote.categories) ?: return false
        val confirmed = if (remote.categories == merged) remote else {
            if (editorOpen()) return null
            val reply = connection.pushCatalog(CatalogEdit(peer.epoch, remote.categories, merged))
            if (!reply.accepted || reply.epoch != peer.epoch) return null
            if (reply.categories != merged) throw IOException("ПК не подтвердил список категорий.")
            reply
        }
        return database.withTransaction {
            val current = peers.peer()?.takeIf { it.installation == peer.installation && it.epoch == peer.epoch }
                ?: return@withTransaction null
            if (editorOpen() || currentCatalog() != local) return@withTransaction null
            if (confirmed.categories != local) categories.upsert(confirmed.categories.map {
                CategoryDefinition(it.id, it.title, it.color, it.icon, it.position, it.hidden)
            })
            peers.savePeer(current.copy(catalogBase = Json.encodeToString(confirmed.categories)))
            true
        }
    }

    private suspend fun currentCatalog() = canonicalCatalog(categories.all().map {
        CatalogCategory(it.id, it.title, it.color, it.icon, it.position, it.hidden)
    })
}

internal fun mergeCatalog(
    base: List<CatalogCategory>,
    android: List<CatalogCategory>,
    windows: List<CatalogCategory>,
): List<CatalogCategory>? {
    val baseline = base.associateBy { it.id }
    val phone = android.associateBy { it.id }
    val pc = windows.associateBy { it.id }
    val merged = (baseline.keys + phone.keys + pc.keys).map { id ->
        val old = baseline[id]
        // A category removed on Windows stays hidden on the phone for historical tasks.
        val left = phone[id] ?: old?.copy(hidden = true)
        val right = pc[id] ?: old?.copy(hidden = true)
        when {
            left == right -> left
            old == null -> {
                val default = catalogDefaults.firstOrNull { it.id == id }
                when {
                    left == null || left == default -> right
                    right == null || right == default -> left
                    else -> return null
                }
            }
            left == old -> right
            right == old -> left
            else -> return null
        }
    }.filterNotNull()
    return canonicalCatalog(merged).takeIf(::validCatalog)
}
