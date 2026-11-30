package com.listamia.app

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.listamia.app.data.AttachmentStorage
import com.listamia.app.data.ListamiaStore
import com.listamia.app.ui.today.GalleryPicker
import androidx.core.content.FileProvider
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GalleryPickerTest {
    @Test fun singleMultipleAndCancelledPhotoSelection() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val folder = File(context.cacheDir, "attachment-camera").apply { mkdirs() }
        val files = List(2) { File.createTempFile("gallery", ".jpg", folder).apply { writeBytes(byteArrayOf(1, 2)) } }
        val owner = "draft:" + UUID.randomUUID()
        val dao = ListamiaStore.get(context).attachmentDao()
        val storage = AttachmentStorage(context)
        try {
            val uris = files.map { FileProvider.getUriForFile(context, context.packageName + ".attachments", it) }
            val reply = Intent().setData(uris.first())
            assertEquals(uris.take(1), GalleryPicker.selectedPhotos(Activity.RESULT_OK, reply))
            reply.clipData = ClipData.newRawUri("photos", uris.first()).apply { addItem(ClipData.Item(uris.last())) }
            assertTrue(GalleryPicker.selectedPhotos(Activity.RESULT_CANCELED, reply).isEmpty())
            GalleryPicker.selectedPhotos(Activity.RESULT_OK, reply).forEach { dao.insert(storage.copy(owner, it)) }
            assertEquals(files.map { it.name }.toSet(), dao.forOwner(owner).map { it.name }.toSet())
            assertTrue(GalleryPicker.selectedPhotos(Activity.RESULT_OK, null).isEmpty())
            val native = GalleryPicker.installedGallery(context)
            if (native != null) {
                assertEquals(Intent.ACTION_PICK, native.action)
                assertNotNull(native.component)
                assertTrue(native.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))
            }
            assertNotNull(GalleryPicker.systemPicker(context).action)
        } finally {
            dao.forOwner(owner).forEach { storage.remove(it); dao.delete(it.id) }
            files.forEach { it.delete() }
        }
    }
}
