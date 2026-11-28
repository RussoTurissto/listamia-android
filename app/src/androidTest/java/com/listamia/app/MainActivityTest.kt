package com.listamia.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import java.time.LocalDate
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun todayScreenShowsAllFourSections() {
        // The compact weekly navigation replaces the old standalone heading.
        // Verify that the actual current date and daily mode are selected at launch.
        val today = LocalDate.now()
        rule.onNodeWithTag("week-day-$today").assertIsSelected()
        rule.onNodeWithTag("week-overview").assertDoesNotExist()
        rule.onNodeWithTag("edge-to-edge-diary-header").assertExists()
        rule.onNodeWithTag("open-calendar").assertExists()
        rule.onNodeWithText(today.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale("ru")))).assertExists()
        rule.onNodeWithTag("mode-day").assertDoesNotExist()
        rule.onNodeWithTag("mode-week").assertDoesNotExist()
        rule.onNodeWithTag("open-calendar").assertExists()
        rule.onNodeWithTag("today-button").assertDoesNotExist()
        rule.onNodeWithText("Приоритетные").assertExists()
        rule.onNodeWithText("Работа").assertExists()
        rule.onNodeWithText("Личные").assertExists()
        rule.onNodeWithText("Заметки дня").assertExists()
        val page = rule.onNodeWithTag("notebook-page").fetchSemanticsNode()
        val date = rule.onNodeWithTag("open-calendar").fetchSemanticsNode()
        val note = rule.onNodeWithText("Заметки дня").fetchSemanticsNode()
        org.junit.Assert.assertTrue(date.positionInRoot.y + date.size.height <= page.positionInRoot.y + 1f)
        org.junit.Assert.assertTrue(note.positionInRoot.y >= page.positionInRoot.y)
    }
}
