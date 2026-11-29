package com.listamia.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.listamia.app.ui.theme.*
import com.listamia.app.ui.today.DiaryGlyph
import com.listamia.app.ui.today.SettingsScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsIconTest {
    @get:Rule val rule=createComposeRule()

    private fun assertInk(tag:String){
        val pixels=rule.onNodeWithTag(tag,useUnmergedTree=true).captureToImage().toPixelMap()
        val bg=pixels[0,0]
        var ink=0
        for(y in 0 until pixels.height) for(x in 0 until pixels.width){
            val p=pixels[x,y]
            val delta=kotlin.math.abs(p.red-bg.red)+kotlin.math.abs(p.green-bg.green)+kotlin.math.abs(p.blue-bg.blue)
            if(delta>.2f)ink++
        }
        assertTrue("Blank or indistinguishable glyph: $tag",ink>3)
    }

    @Test fun everySettingsGlyphDrawsVisibleInkInBothThemes(){
        val appearance=mutableStateOf(Appearance(theme=ThemeChoice.LIGHT))
        val icons=listOf("refresh","backup","file","folder","history","restore","palette","notebook","image","pen","sparkles","bell","chart","chevron")
        rule.setContent{
            ListamiaTheme(appearance.value){
                Column(Modifier.background(MaterialTheme.colorScheme.background)){
                    icons.chunked(4).forEach{row->
                        Row{row.forEach{icon->
                            Box(Modifier.padding(4.dp).size(32.dp).background(MaterialTheme.colorScheme.primaryContainer)){
                                DiaryGlyph(icon,Modifier.size(19.dp).testTag("glyph-$icon"))
                            }
                        }}
                    }
                }
            }
        }
        for(theme in listOf(ThemeChoice.LIGHT,ThemeChoice.DARK)){
            rule.runOnIdle{appearance.value=appearance.value.copy(theme=theme)}
            icons.forEach{assertInk("glyph-$it")}
        }
    }
    @Test fun updateAndBackupEntriesHaveVisibleIcons(){
        val appearance=Appearance(theme=ThemeChoice.LIGHT)
        rule.setContent{ListamiaTheme(appearance){SettingsScreen(appearance,{},{},{})}}
        rule.onNodeWithTag("settings-group-UPDATES").performScrollTo()
        assertInk("settings-group-UPDATES-icon")
        rule.onNodeWithTag("settings-group-UPDATES").performClick()
        assertInk("updates-check-icon")
        assertInk("updates-history-icon")
        rule.onNodeWithTag("settings-back").performClick()
        rule.onNodeWithTag("settings-group-BACKUP").performScrollTo()
        assertInk("settings-group-BACKUP-icon")
        rule.onNodeWithTag("settings-group-BACKUP").performClick()
        rule.onNodeWithTag("backup-create").performScrollTo()
        assertInk("backup-create-icon")
        assertInk("backup-restore-icon")
        rule.onNodeWithTag("backup-folder").performScrollTo()
        assertInk("backup-folder-icon")
    }
}
