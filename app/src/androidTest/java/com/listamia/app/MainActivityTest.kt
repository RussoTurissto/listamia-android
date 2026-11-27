package com.listamia.app

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun todayScreenShowsAllFourSections() {
        rule.onNodeWithText("Сегодня").assertExists()
        rule.onNodeWithText("Приоритетные").assertExists()
        rule.onNodeWithText("Работа").assertExists()
        rule.onNodeWithText("Личные").assertExists()
        rule.onNodeWithText("Заметки дня").assertExists()
    }
}
