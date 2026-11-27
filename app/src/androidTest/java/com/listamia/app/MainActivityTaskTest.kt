package com.listamia.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.semantics.SemanticsProperties
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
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
            rule.waitUntil(25_000) { rule.onAllNodesWithTag("task-row-$title").fetchSemanticsNodes().isNotEmpty() }
        } catch (error: Throwable) {
            throw AssertionError("Задача не отображается: $phase", error)
        }
    }

    @Test
    fun createTaskAndRetainAfterRecreate() {
        val title = "Тестовая задача " + UUID.randomUUID()
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextInput(title)
        rule.onNodeWithTag("category-work").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("save-task").performSemanticsAction(SemanticsActions.OnClick)
        waitForTitle(title, "после сохранения")
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        waitForTitle(title, "после пересоздания Activity")
    }

    @Test
    fun editAndDeleteTask() {
        val title = "Задача " + UUID.randomUUID()
        val updated = "Обновлена " + UUID.randomUUID()
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextInput(title)
        rule.onNodeWithTag("category-personal").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("save-task").performSemanticsAction(SemanticsActions.OnClick)
        waitForTitle(title, "перед редактированием")

        rule.onNodeWithTag("task-row-$title").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("edit-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextClearance()
        rule.onNodeWithTag("task-title-input").performTextInput(updated)
        rule.onNodeWithTag("save-task").performSemanticsAction(SemanticsActions.OnClick)
        waitForTitle(updated, "после редактирования")

        rule.onNodeWithTag("task-row-$updated").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("delete-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("confirm-delete-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(15_000) { rule.onAllNodesWithText(updated).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun keyboardKeepsEditorHeaderAndSaveButtonVisible() {
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextInput("набрать текст")
        rule.waitForIdle()
        rule.onNodeWithText("Новая задача").assertIsDisplayed()
        rule.onNodeWithTag("task-title-input").assertIsDisplayed()
        rule.onNodeWithTag("save-task").assertIsDisplayed()
    }

    @Test
    fun textStartsWithUppercaseIncludingPastedInput() {
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextInput("купить продукты")
        assertEquals("Купить продукты", rule.onNodeWithTag("task-title-input").fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        rule.onNodeWithTag("task-title-input").performTextClearance()
        rule.onNodeWithTag("task-title-input").performTextInput("https://example.com")
        assertEquals("https://example.com", rule.onNodeWithTag("task-title-input").fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test
    fun editorRejectsMissingCategoryAndTitle() {
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("save-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("Введите название задачи").assertExists()
        rule.onNodeWithText("Выберите категорию").assertExists()
    }
}
