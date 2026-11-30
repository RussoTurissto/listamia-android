package com.listamia.app

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.listamia.app.data.AttachmentEntity
import com.listamia.app.ui.theme.Appearance
import com.listamia.app.ui.theme.ListamiaTheme
import com.listamia.app.ui.today.PhotoPreview
import com.listamia.app.ui.today.AudioPreview
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AttachmentPreviewTest {
    @get:Rule val rule = createComposeRule()

    @Test fun photoViewerLoadsAndChangesSelectedImage() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val files = List(2) { File.createTempFile("photo-preview", ".png", c.cacheDir) }
        val items = files.mapIndexed { i, file ->
            val image = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            image.eraseColor(if(i == 0) 0xFF553322.toInt() else 0xFF336655.toInt())
            file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            image.recycle()
            AttachmentEntity(UUID.randomUUID().toString(), "day:20000", "Фото ${i+1}", "image/png", file.length(), 1)
        }
        val visible = mutableStateOf(true)
        try {
            rule.setContent {
                ListamiaTheme(Appearance()) {
                    if (visible.value) PhotoPreview(items, items.first().id,
                        { item -> Uri.fromFile(files[items.indexOf(item)]) }, {}, { visible.value = false })
                }
            }
            rule.waitUntil(15000) { rule.onAllNodesWithTag("photo-image").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("1 из 2").assertIsDisplayed()
            rule.onNodeWithTag("photo-next").performClick()
            rule.waitUntil(15000) { rule.onAllNodesWithTag("photo-image").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("2 из 2").assertIsDisplayed()
            rule.onNodeWithTag("photo-close").performClick()
            rule.onNodeWithTag("photo-close").assertDoesNotExist()
        } finally { files.forEach { it.delete() } }
    }

    @Test fun audioPlayerPreparesSeekableLocalFile() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val file = File.createTempFile("audio-preview", ".wav", c.cacheDir)
        try {
            // One second of PCM silence; exercises local decoding without a real microphone.
            val bytes = 16000
            val b = ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN)
            b.put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray())
                .putInt(16).putShort(1.toShort()).putShort(1.toShort())
                .putInt(8000).putInt(16000).putShort(2.toShort()).putShort(16.toShort())
                .put("data".toByteArray()).putInt(bytes)
            file.writeBytes(b.array())
            val visible = mutableStateOf(true)
            rule.setContent {
                ListamiaTheme(Appearance()) { if(visible.value) AudioPreview(Uri.fromFile(file)) }
            }
            rule.waitUntil(15000) { rule.onAllNodesWithTag("audio-seek").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithTag("audio-play-pause").assertIsDisplayed()
            rule.runOnIdle { visible.value = false }
            rule.waitForIdle()
        } finally { file.delete() }
    }
}
