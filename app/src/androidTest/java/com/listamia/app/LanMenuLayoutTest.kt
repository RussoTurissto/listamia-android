package com.listamia.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.listamia.app.ui.today.SyncScreenLayout
import com.listamia.app.ui.today.SyncStatusCard
import com.listamia.app.ui.today.SyncMenuAction
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue

class LanMenuLayoutTest {
    @get:Rule val rule = createComposeRule()

    @Test fun selectedLayoutKeepsDisconnectAtBottomAndActionsUsableInBothThemes() {
        var dark by mutableStateOf(false)
        var connected by mutableStateOf(false)
        rule.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Box(Modifier.fillMaxSize()) {
                    SyncScreenLayout(footer = {
                        SyncMenuAction("Отключить ПК", "unlink", connected, Modifier.testTag("disconnect"), chevron = false) { connected = false }
                    }) {
                        SyncStatusCard(if (connected) "ПК доступен" else "ПК не подключён", connected, 2, 0, "Изменения сохраняются локально")
                        SyncMenuAction("Подключить ПК", "refresh", !connected) { connected = true }
                        SyncMenuAction("Состояние обмена", "list", true) { dark = !dark }
                        SyncMenuAction("Конфликты задач", "warning", true) {}
                        SyncMenuAction("Конфликты заметок", "file", true) {}
                    }
                }
            }
        }
        rule.onNodeWithTag("lan-status").assertIsDisplayed()
        rule.onNodeWithTag("disconnect").assertIsNotEnabled()
        rule.onNodeWithText("Задач в очереди: 2 · Конфликты: 0").assertExists()
        val footer = rule.onNodeWithTag("disconnect").fetchSemanticsNode().boundsInRoot
        val body = rule.onNodeWithTag("settings-scroll").fetchSemanticsNode().boundsInRoot
        assertTrue(footer.top >= body.bottom)
        rule.onNodeWithText("Подключить ПК").performClick()
        rule.onNodeWithText("ПК доступен").assertIsDisplayed()
        rule.onNodeWithTag("disconnect").assertIsEnabled()
        rule.onNodeWithText("Состояние обмена").performClick()
        rule.onNodeWithTag("disconnect").performClick()
        rule.onNodeWithText("ПК не подключён").assertIsDisplayed()
        rule.onNodeWithTag("disconnect").assertIsNotEnabled()
    }
}
