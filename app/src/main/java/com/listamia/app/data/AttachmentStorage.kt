package com.listamia.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.coroutineContext

class AttachmentStorage(private val context: Context) {
    private val directory get() = File(context.filesDir, "attachments")
    companion object {
        const val MAX_BYTES = 50L * 1024 * 1024
    }

    private fun file(id: String): File {
        require(UUID.fromString(id).toString() == id)
        return File(directory, id)
    }

    suspend fun copy(owner: String, uri: Uri): AttachmentEntity = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        require(uri.scheme == "content") { "Выберите файл через системный проводник" }
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }?.replace(Regex("[\\\\/\\p{Cntrl}]"), "_")?.take(200)?.takeIf { it.isNotBlank() } ?: "Файл"
        val mime = resolver.getType(uri)?.takeIf { it.contains('/') } ?: "application/octet-stream"
        copyStream(owner, name, mime) { resolver.openInputStream(uri) ?: throw IOException("Не удалось открыть файл") }
    }

    internal suspend fun copyStream(owner: String, name: String, mime: String, open: () -> java.io.InputStream): AttachmentEntity =
        withContext(Dispatchers.IO) {
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Не удалось создать папку вложений")
            val id = UUID.randomUUID().toString()
            val target = file(id)
            val partial = File(directory, id + ".part")
            try {
                var count = 0L
                open().use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val size = input.read(buffer)
                            if (size < 0) break
                            count += size
                            if (count > MAX_BYTES) throw IOException("Размер файла превышает 50 МБ")
                            output.write(buffer, 0, size)
                        }
                    }
                }
                if (!partial.renameTo(target)) throw IOException("Не удалось сохранить файл")
                AttachmentEntity(id, owner, name, mime, count, System.currentTimeMillis())
            } catch (error: Throwable) {
                partial.delete()
                target.delete()
                throw error
            }
        }

    fun openUri(item: AttachmentEntity): Uri {
        val local = file(item.id)
        if (!local.isFile || local.length() != item.bytes) throw IOException("Локальная копия недоступна")
        return FileProvider.getUriForFile(context, context.packageName + ".attachments", local, item.name)
    }

    suspend fun remove(item: AttachmentEntity) = withContext(Dispatchers.IO) {
        val local = file(item.id)
        if (local.exists() && !local.delete()) throw IOException("Не удалось удалить локальный файл")
    }
}
