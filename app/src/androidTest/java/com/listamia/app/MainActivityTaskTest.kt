package com.listamia.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTaskTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitForTitle(title: String, phase: String) {
        try {
            rule.waitUntil(20_000) { rule.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
        } catch (error: Exception) {
            throw AssertionError("Задача не отображается: $phase", error)
        }
    }

    @Test
    fun createTaskAndRetainAfterRecreate() {
        val title = "Тестовая задача " + UUID.randomUUID()
        rule.onNodeWithTag("create-task").performClick()
        rule.onNodeWithTag("task-title-input").performTextInput(title)
        rule.onNodeWithTag("category-work").performClick()
        rule.onNodeWithTag("save-task").performClick()
        waitForTitle(title, "после сохранения")
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        waitForTitle(title, "после пересоздания Activity")
    }

    @Test
    fun editAndDeleteTask() {
        val title = "Задача " + UUID.randomUUID()
        val updated = "Обновлена " + UUID.randomUUID()
        rule.onNodeWithTag("create-task").performClick()
        rule.onNodeWithTag("task-title-input").performTextInput(title)
        rule.onNodeWithTag("category-personal").performClick()
        rule.onNodeWithTag("save-task").performClick()
        waitForTitle(title, "перед редактированием")

        rule.onNodeWithText(title).performClick()
        rule.onNodeWithTag("edit-task").performClick()
        rule.onNodeWithTag("task-title-input").performTextClearance()
        rule.onNodeWithTag("task-title-input").performTextInput(updated)
        rule.onNodeWithTag("save-task").performClick()
        waitForTitle(updated, "после редактирования")

        rule.onNodeWithText(updated).performClick()
        rule.onNodeWithTag("delete-task").performClick()
        rule.onNodeWithTag("confirm-delete-task").performClick()
        rule.waitUntil(15_000) { rule.onAllNodesWithText(updated).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun editorRejectsMissingCategoryAndTitle() {
        rule.onNodeWithTag("create-task").performClick()
        rule.onNodeWithTag("save-task").performClick()
        rule.onNodeWithText("Введите название задачи").assertExists()
        rule.onNodeWithText("Выберите категорию").assertExists()
    }
}
