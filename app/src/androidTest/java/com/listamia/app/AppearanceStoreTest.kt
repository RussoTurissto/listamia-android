package com.listamia.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.listamia.app.ui.theme.*
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppearanceStoreTest {
    @Test fun appearancePersists() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = AppearanceStore(context)
        val original = store.read()
        try {
            for (theme in ThemeChoice.entries) {
                val value = Appearance(theme, DensityChoice.COMFORTABLE)
                store.write(value)
                assertEquals(value, AppearanceStore(context).read())
            }
            for (paper in PaperChoice.entries) for (ink in InkChoice.entries) {
                val value = Appearance(ThemeChoice.DARK, DensityChoice.COMFORTABLE, DiaryStyle.NOTEBOOK,
                    paper, ink, paperTexture = false, animations = false, font = DiaryFont.HANDWRITTEN)
                store.write(value)
                assertEquals(value, AppearanceStore(context).read())
            }
            for (header in HeaderChoice.entries) for (height in HeaderHeight.entries) {
                val value = Appearance(header = header, headerHeight = height, headingFont = DiaryFont.HANDWRITTEN)
                store.write(value)
                assertEquals(value, AppearanceStore(context).read())
            }
            val colors = Appearance(headingColorMode = HeadingColorMode.INDIVIDUAL, headingColor = 0xFF123456.toInt(),
                priorityColor = 0xFFA43737.toInt(), workColor = 0xFF315C91.toInt(),
                personalColor = 0xFF36734C.toInt(), notesColor = 0xFF79509A.toInt())
            store.write(colors)
            assertEquals(colors, AppearanceStore(context).read())
            val reset = colors.withSectionColor(HeadingSection.PRIORITY, null)
            store.write(reset)
            assertEquals(reset, AppearanceStore(context).read())
            store.write(Appearance(ThemeChoice.LIGHT, DensityChoice.COMPACT))
            assertEquals(Appearance(), AppearanceStore(context).read())
        } finally { store.write(original) }
    }
}
