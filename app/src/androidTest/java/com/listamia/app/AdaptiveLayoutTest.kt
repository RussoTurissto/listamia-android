package com.listamia.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.listamia.app.ui.task.TaskEditorScreen
import com.listamia.app.ui.theme.*
import com.listamia.app.ui.today.CalendarDialog
import com.listamia.app.ui.today.TaskEntry
import com.listamia.app.ui.today.CompactStatusDialog
import com.listamia.app.ui.today.CompactDeleteDialog
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskCategory
import com.listamia.app.data.TaskStatus
import com.listamia.app.ui.today.WeekNavigation
import com.listamia.app.ui.today.weekStart
import com.listamia.app.ui.today.SettingsScreen
import java.time.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdaptiveLayoutTest {
    @get:Rule val rule = createComposeRule()

    @Test fun editorRemainsReachableAcrossFontScalesAndWidths() {
        val scale = mutableStateOf(1f)
        val theme = mutableStateOf(ThemeChoice.LIGHT)
        val width = mutableStateOf(340.dp)
        val height = mutableStateOf(600.dp)
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, scale.value)) {
                ListamiaTheme(Appearance(theme = theme.value)) {
                    Box(Modifier.width(width.value).height(height.value)) {
                        TaskEditorScreen(null, LocalDate.of(2026, 11, 28), { _, done -> done(null) }, {})
                    }
                }
            }
        }
        for (font in listOf(1f, 1.25f, 1.5f, 2f)) {
            rule.runOnIdle {
                theme.value = if (font >= 1.5f) ThemeChoice.DARK else ThemeChoice.LIGHT
                scale.value = font
                width.value = if (font >= 1.5f) 300.dp else 340.dp
                height.value = if (font >= 1.5f) 420.dp else 600.dp
            }
            rule.onNodeWithText("Шаблоны задач").assertDoesNotExist()
            rule.onNodeWithContentDescription("Шаблоны задач").assertIsDisplayed()
            rule.onNodeWithTag("task-title-input").performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("category-work").performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("category-personal").performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("task-date").performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("task-priority").performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("repeat-menu").performScrollTo().assertIsDisplayed()
            val save = rule.onNodeWithTag("save-task").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val field = rule.onNodeWithTag("repeat-menu").fetchSemanticsNode().boundsInRoot
            assertTrue("Form and save area overlap at font " + font, field.bottom <= save.top + 1f)
        }
        rule.runOnIdle { scale.value = 2f; width.value = 340.dp; height.value = 300.dp }
        rule.onNodeWithTag("task-title-input").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("repeat-menu").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("save-task").assertIsDisplayed()
    }

    @Test fun fourAttachmentActionsFitOneRowAtLargeFont() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                ListamiaTheme {
                    Box(Modifier.width(300.dp)) {
                        com.listamia.app.ui.today.AttachmentScreen("Задача", emptyList(), false, null,
                            onAdd = {}, onRemove = {}, uriFor = { error("No files") }, onClose = {},
                            onCapture = { _, _ -> }, onRename = { _, _ -> })
                    }
                }
            }
        }
        val tags = listOf("add-camera", "add-gallery", "add-attachment", "record-voice")
        val bounds = tags.map { rule.onNodeWithTag(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
        for ((left, right) in bounds.zipWithNext()) {
            assertTrue(left.right <= right.left && left.top == right.top && left.bottom == right.bottom)
            assertTrue(kotlin.math.abs(left.width - right.width) <= 1f)
        }
    }

    @Test fun weekAtLargeFontAllowsAllDaysAndNavigation() {
        val selected = mutableStateOf(LocalDate.of(2026, 11, 28))
        val weekly = mutableStateOf(false)
        val start = weekStart(selected.value)
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                ListamiaTheme {
                    Box(Modifier.width(300.dp)) {
                        WeekNavigation(selected.value, start, emptyMap(), onSelect = { selected.value = it }, onCalendar = {}, onOverview = { weekly.value = !weekly.value })
                    }
                }
            }
        }
        rule.onNodeWithTag("week-day-" + start.plusDays(6)).assertIsDisplayed().performClick()
        rule.runOnIdle { org.junit.Assert.assertEquals(start.plusDays(6), selected.value) }
        rule.onNodeWithTag("next-day").assertIsDisplayed().performClick()
        rule.runOnIdle { org.junit.Assert.assertEquals(start.plusDays(7), selected.value) }
        rule.onNodeWithTag("open-calendar").assertIsDisplayed().performTouchInput { longClick() }
        rule.runOnIdle { assertTrue(weekly.value) }
    }

    @Test fun notebookSettingsDialogPersistsSelectionAtLargeFont() {
        val appearance = mutableStateOf(Appearance())
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                ListamiaTheme(appearance.value) {
                    SettingsScreen(appearance.value, { appearance.value = it }, {}, {})
                }
            }
        }
        rule.onNodeWithTag("settings-group-APPEARANCE").performScrollTo().performClick()
        rule.onNodeWithTag("settings-style").performScrollTo().performClick()
        rule.onNodeWithTag("style-NOTEBOOK").performScrollTo().performClick()
        rule.onNodeWithTag("close-appearance-menu").performClick()
        rule.onNodeWithTag("settings-back").performClick()
        rule.onNodeWithTag("settings-group-FONTS").performScrollTo().performClick()
        rule.onNodeWithTag("settings-font").performScrollTo().performClick()
        rule.onNodeWithTag("font-HANDWRITTEN").performScrollTo().performClick()
        rule.onNodeWithTag("close-appearance-menu").performClick()
        rule.runOnIdle { org.junit.Assert.assertEquals(DiaryStyle.NOTEBOOK, appearance.value.style)
            org.junit.Assert.assertEquals(DiaryFont.HANDWRITTEN, appearance.value.font) }
    }

    @Test fun artworkSettingsAllowIndependentSelectionAtLargeFont() {
        val appearance = mutableStateOf(Appearance())
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                ListamiaTheme(appearance.value) {
                    SettingsScreen(appearance.value, { appearance.value = it }, {}, {})
                }
            }
        }
        org.junit.Assert.assertEquals(10, PaperChoice.entries.size)
        org.junit.Assert.assertEquals(10, HeaderChoice.entries.count { it != HeaderChoice.NONE })
        rule.onNodeWithTag("settings-group-PAPER").performScrollTo().performClick()
        rule.onNodeWithTag("settings-paper").performScrollTo().performClick()
        rule.onNodeWithTag("paper-DOTS").performScrollTo().performClick()
        rule.onNodeWithTag("close-appearance-menu").performClick()
        rule.onNodeWithTag("settings-back").performClick()
        rule.onNodeWithTag("settings-group-HEADER").performScrollTo().performClick()
        rule.onNodeWithTag("settings-header").performScrollTo().performClick()
        rule.onNodeWithTag("header-LAVENDER").performScrollTo().performClick()
        rule.onNodeWithTag("close-appearance-menu").performClick()
        rule.onNodeWithTag("settings-back").performClick()
        rule.onNodeWithTag("settings-group-FONTS").performScrollTo().performClick()
        rule.onNodeWithTag("settings-heading").performScrollTo().performClick()
        rule.onNodeWithTag("heading-HANDWRITTEN").performScrollTo().performClick()
        rule.onNodeWithTag("close-appearance-menu").performClick()
        rule.runOnIdle {
            org.junit.Assert.assertEquals(PaperChoice.DOTS, appearance.value.paper)
            org.junit.Assert.assertEquals(HeaderChoice.LAVENDER, appearance.value.header)
            org.junit.Assert.assertEquals(DiaryFont.HANDWRITTEN, appearance.value.headingFont)
            org.junit.Assert.assertEquals(DiaryFont.PRINT, appearance.value.font)
        }
        rule.onNodeWithTag("settings-back").performClick()
        rule.onNodeWithTag("settings-group-HEADER").performScrollTo().performClick()
        rule.onNodeWithTag("settings-header").performScrollTo().performClick()
        rule.onNodeWithTag("header-NONE").performScrollTo().performClick()
        rule.onNodeWithTag("close-appearance-menu").performClick()
        rule.runOnIdle { org.junit.Assert.assertEquals(HeaderChoice.NONE, appearance.value.header) }
    }

    @Test fun allBannerAndPaperCombinationsRenderInBothThemes() {
        val appearance = mutableStateOf(Appearance(style = DiaryStyle.NOTEBOOK))
        rule.setContent {
            ListamiaTheme(appearance.value) {
                androidx.compose.foundation.layout.Column(Modifier.width(300.dp)) {
                    DiaryBanner(preview = true)
                    NotebookPage(Modifier.width(300.dp)) {
                        NotebookHeading("Приоритетные")
                        NotebookText("Проверка текста / Readable text")
                    }
                }
            }
        }
        val headers = HeaderChoice.entries.filter { it != HeaderChoice.NONE }
        for (header in headers) for (theme in listOf(ThemeChoice.LIGHT, ThemeChoice.DARK)) for (paper in PaperChoice.entries) {
            rule.runOnIdle { appearance.value = appearance.value.copy(header = header, theme = theme, paper = paper) }
            rule.onNodeWithTag("header-preview-" + header.name).assertIsDisplayed()
            rule.onNodeWithText("Проверка текста / Readable text").assertIsDisplayed()
        }
    }

    @Test fun monthSwipeNavigatesAcrossYearAndSelectsDate() {
        val chosen = mutableStateOf<LocalDate?>(null)
        val day = LocalDate.of(2026, 12, 1)
        rule.setContent {
            ListamiaTheme { CalendarDialog(day, emptyList(), day.atStartOfDay(), { chosen.value = it }, {}) }
        }
        val swipe = rule.onNodeWithTag("calendar-month-swipe")
        swipe.performTouchInput { swipeLeft() }
        rule.onNodeWithTag("calendar-month-title").assertTextEquals("Январь 2027")
        swipe.performTouchInput { swipeRight() }
        rule.onNodeWithTag("calendar-month-title").assertTextEquals("Декабрь 2026")
        rule.onNodeWithTag("next-month").performClick()
        val target = LocalDate.of(2027, 1, 1)
        rule.onNodeWithTag("calendar-day-" + target).performScrollTo().performClick()
        rule.runOnIdle { org.junit.Assert.assertEquals(target, chosen.value) }
    }

    @Test fun pageGridSupportsWrappedTextAndAllFontScales() {
        val appearance = mutableStateOf(Appearance(style = DiaryStyle.NOTEBOOK))
        val scale = mutableStateOf(1f)
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, scale.value)) {
                ListamiaTheme(appearance.value) {
                    Column(Modifier.width(300.dp).verticalScroll(rememberScrollState())) {
                        NotebookPage(Modifier.fillMaxWidth().testTag("test-page")) {
                            NotebookHeading("Приоритетные", Modifier.testTag("test-heading"))
                            NotebookText("Очень длинная задача с переносом нескольких слов. Readable text.",
                                Modifier.fillMaxWidth().testTag("test-title"))
                            NotebookMeta("12:00–13:00", Modifier.testTag("test-meta"))
                            NotebookHeading("Заметки дня", Modifier.testTag("test-notes"))
                            NotebookText("Многострочная заметка\nВторая строка.", Modifier.testTag("test-note-text"))
                        }
                    }
                }
            }
        }
        for (paper in PaperChoice.entries) for (font in listOf(DiaryFont.PRINT, DiaryFont.HANDWRITTEN)) {
            for (size in listOf(1f, 2f)) {
                rule.runOnIdle { appearance.value = appearance.value.copy(paper = paper, font = font, headingFont = font); scale.value = size }
                val tags = listOf("test-heading", "test-title", "test-meta", "test-notes", "test-note-text")
                var bottom = -1f
                for (tag in tags) {
                    // layoutInfo coordinates are not clipped by the viewport.
                    val node = rule.onNodeWithTag(tag).fetchSemanticsNode()
                    val y = node.positionInRoot.y
                    assertTrue("$paper $font $size: $tag overlaps preceding content", y >= bottom - 1f)
                    bottom = y + node.size.height
                }
                rule.onNodeWithTag("test-note-text").performScrollTo().assertIsDisplayed()
                rule.onNodeWithTag("test-heading").performScrollTo().assertIsDisplayed()
            }
        }
    }

    @Test fun headingColorsRemainReadableAgainstEveryPaper() {
        val colors = listOf(Color.White, Color.Black, Color(0xFFA43737), Color(0xFF315C91), Color(0xFF36734C), Color(0xFF79509A))
        for (paper in PaperChoice.entries) for (dark in listOf(false,true)) for (preferred in colors) {
            val bg = paperColor(paper,dark)
            val ink = readableHeadingColor(preferred,bg)
            val ratio = (maxOf(ink.luminance(),bg.luminance())+.05f)/(minOf(ink.luminance(),bg.luminance())+.05f)
            assertTrue("Insufficient contrast for $paper", ratio >= 4.49f)
        }
    }

    @Test fun individualHeadingColorsCanBeChosen() {
        val appearance = mutableStateOf(Appearance())
        rule.setContent { ListamiaTheme(appearance.value) { SettingsScreen(appearance.value, { appearance.value = it }, {}, {}) } }
        rule.onNodeWithTag("settings-group-FONTS").performScrollTo().performClick()
        rule.onNodeWithTag("settings-heading-color").performScrollTo().performClick()
        rule.onNodeWithTag("heading-mode-INDIVIDUAL").performScrollTo().performClick()
        rule.onNodeWithTag("heading-color-PRIORITY").performScrollTo().performClick()
        rule.onNodeWithText("Красный", substring = false).performScrollTo().performClick()
        rule.onNodeWithTag("close-heading-color-picker").performClick()
        rule.onNodeWithTag("heading-color-WORK").performScrollTo().performClick()
        rule.onNodeWithText("Синий", substring = false).performScrollTo().performClick()
        rule.onNodeWithTag("close-heading-color-picker").performClick()
        rule.runOnIdle {
            org.junit.Assert.assertEquals(0xFFA43737.toInt(), appearance.value.priorityColor)
            org.junit.Assert.assertEquals(0xFF28558C.toInt(), appearance.value.workColor)
            org.junit.Assert.assertEquals(null, appearance.value.personalColor)
            org.junit.Assert.assertEquals(InkChoice.DEFAULT, appearance.value.ink)
        }
    }

    @Test fun compactPageStartsAtFirstLineAndUsesOneBlankRow() {
        val appearance = mutableStateOf(Appearance(style = DiaryStyle.NOTEBOOK, paper = PaperChoice.LINED))
        var pitch = 0
        rule.setContent {
            ListamiaTheme(appearance.value) {
                pitch = notebookPitch()
                NotebookPage(Modifier.width(340.dp).testTag("compact-page")) {
                    NotebookHeading("Приоритетные", Modifier.testTag("first-heading"))
                    NotebookPlaceholder("Пока нет задач", Modifier.testTag("first-entry"))
                    androidx.compose.foundation.layout.Spacer(Modifier.height(with(LocalDensity.current) { LocalNotebookPitch.current.toDp() }))
                    NotebookHeading("Работа", Modifier.testTag("next-heading"))
                }
            }
        }
        for (font in DiaryFont.entries) {
            rule.runOnIdle { appearance.value = appearance.value.copy(font = font, headingFont = font) }
            val page = rule.onNodeWithTag("compact-page").fetchSemanticsNode()
            val header = rule.onNodeWithTag("first-heading").fetchSemanticsNode()
            val entry = rule.onNodeWithTag("first-entry").fetchSemanticsNode()
            val next = rule.onNodeWithTag("next-heading").fetchSemanticsNode()
            assertTrue("First heading must start on the first row", kotlin.math.abs(header.positionInRoot.y - page.positionInRoot.y) <= 1f)
            assertTrue("Heading should occupy one ruled line", header.size.height <= pitch + 1)
            assertTrue("Entry must follow heading", kotlin.math.abs(entry.positionInRoot.y - header.positionInRoot.y - header.size.height) <= 1f)
            assertTrue("Only one empty ruled row between sections",
                kotlin.math.abs(next.positionInRoot.y - entry.positionInRoot.y - entry.size.height - pitch) <= 1f)
        }
    }

    @Test fun taskTimeRightEdgeAndMarkerMatchFirstTitleLine() {
        val appearance = mutableStateOf(Appearance(style = DiaryStyle.NOTEBOOK, paper = PaperChoice.LINED,
            font = DiaryFont.HANDWRITTEN, headingColorMode = HeadingColorMode.IMPORTANCE))
        val first = TaskEntity("one", 20000, "Тест 1", TaskCategory.WORK, priority = true,
            status = TaskStatus.DONE, startMinute = 360, createdAtEpochMillis = 1, updatedAtEpochMillis = 1)
        val second = first.copy(id = "two", title = "Тест 2", category = TaskCategory.PERSONAL, startMinute = 960)
        rule.setContent {
            ListamiaTheme(appearance.value) {
                NotebookPage(Modifier.width(340.dp)) {
                    TaskEntry(first, {}, {}, {})
                    TaskEntry(second, {}, {}, {})
                }
            }
        }
        for (paper in listOf(PaperChoice.LINED, PaperChoice.GRID, PaperChoice.SPIRAL)) {
            rule.runOnIdle { appearance.value = appearance.value.copy(paper = paper) }
            val a = rule.onNodeWithTag("task-time-Тест 1", useUnmergedTree = true).assertTextEquals("6:00").fetchSemanticsNode()
            val b = rule.onNodeWithTag("task-time-Тест 2", useUnmergedTree = true).assertTextEquals("16:00").fetchSemanticsNode()
            assertTrue("Time right edges differ", kotlin.math.abs(a.positionInRoot.x + a.size.width - b.positionInRoot.x - b.size.width) <= 1f)
            val title = rule.onNodeWithTag("task-title-Тест 1", useUnmergedTree = true).fetchSemanticsNode()
            val glyph = rule.onNodeWithTag("status-glyph-Тест 1", useUnmergedTree = true).fetchSemanticsNode()
            val center = glyph.positionInRoot.y + glyph.size.height / 2f
            assertTrue("Status symbol outside the first title line", center >= title.positionInRoot.y && center <= title.positionInRoot.y + title.size.height)
        }
    }

    @Test fun paperclipTracksAttachmentPresenceAndOpensTheCorrectTask() {
        val attached=mutableStateOf(false)
        val appearance=mutableStateOf(Appearance(style=DiaryStyle.NOTEBOOK,paper=PaperChoice.SPIRAL))
        val scale=mutableStateOf(1f)
        val task=TaskEntity("attachment-example",20000,"Подготовить документы для предстоящего совещания",TaskCategory.WORK,
            startMinute=840,endMinute=870,createdAtEpochMillis=1,updatedAtEpochMillis=1)
        var opened:String?=null
        rule.setContent {
            val density=LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density,scale.value)) {
                ListamiaTheme(appearance.value) {
                    NotebookPage(Modifier.width(340.dp)) {
                        NotebookHeading("Работа",Modifier.testTag("attachment-heading"))
                        TaskEntry(task,{},{},{},hasAttachments=attached.value,onAttachments={ opened=it.id })
                    }
                }
            }
        }
        val tag="task-attachment-${task.title}"
        rule.onNodeWithTag(tag,useUnmergedTree=true).assertDoesNotExist()
        rule.runOnIdle { attached.value=true }
        for (font in DiaryFont.entries) {
            for (theme in listOf(ThemeChoice.LIGHT,ThemeChoice.DARK)) {
                for (size in listOf(1f,2f)) {
                    rule.runOnIdle { appearance.value=appearance.value.copy(font=font,theme=theme); scale.value=size }
                    val clip=rule.onNodeWithTag(tag,useUnmergedTree=true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                    val title=rule.onNodeWithTag("task-title-${task.title}",useUnmergedTree=true)
                        .assertTextEquals(task.title).fetchSemanticsNode().boundsInRoot
                    val time=rule.onNodeWithTag("task-time-${task.title}",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
                    val heading=rule.onNodeWithTag("attachment-heading",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
                    val glyph=rule.onNodeWithTag("status-glyph-${task.title}",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
                    assertTrue("Status must align to heading",kotlin.math.abs(heading.left-glyph.left)<=2f)
                    assertTrue("Clip stays within writing area",clip.left>=title.left-1f && clip.right<=title.right+1f)
                    assertTrue("Clip and time must not overlap",clip.right<=time.left+1f || clip.left>=time.right-1f ||
                        clip.bottom<=time.top+1f || clip.top>=time.bottom-1f)
                }
            }
        }
        rule.onNodeWithTag(tag,useUnmergedTree=true).performClick()
        rule.runOnIdle { assertTrue(opened==task.id); attached.value=false }
        rule.onNodeWithTag(tag,useUnmergedTree=true).assertDoesNotExist()
    }

    @Test fun settingsFooterRemainsAtBottomAndGroupsAreReachable() {
        val appearance = mutableStateOf(Appearance())
        val scale = mutableStateOf(1f)
        var stats = false
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, scale.value)) {
                ListamiaTheme(appearance.value) {
                    Box(Modifier.width(340.dp).height(560.dp)) {
                        SettingsScreen(appearance.value, { appearance.value = it }, {}, { stats = true })
                    }
                }
            }
        }
        for (font in listOf(1f, 2f)) {
            rule.runOnIdle { scale.value = font }
            val initial = rule.onNodeWithTag("settings-footer").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            rule.onNodeWithTag("settings-version", useUnmergedTree = true).assertIsDisplayed()
            rule.onNodeWithTag("open-statistics").performScrollTo().assertIsDisplayed()
            val after = rule.onNodeWithTag("settings-footer").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue("Footer moved while scrolling", kotlin.math.abs(initial.bottom - after.bottom) <= 1f)
            assertTrue("Footer overlaps settings", rule.onNodeWithTag("open-statistics").fetchSemanticsNode().boundsInRoot.bottom <= after.top + 1f)
            rule.onNodeWithTag("settings-group-ANIMATIONS").performScrollTo().performClick()
            rule.onNodeWithTag("appearance-animations").performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("appearance-animations").performClick()
            rule.onNodeWithTag("settings-back").performClick()
            rule.onNodeWithTag("settings-group-PAPER").performScrollTo().performClick()
            rule.onNodeWithTag("paper-texture").performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("settings-back").performClick()
        }
        rule.onNodeWithTag("open-statistics").performScrollTo().performClick()
        rule.runOnIdle { assertTrue(stats) }
    }

    @Test fun compactDialogsKeepSelectionAndDestructiveActionsExplicit() {
        val chosen = mutableStateOf(TaskStatus.DONE)
        val dialog = mutableStateOf("status")
        var deleted = false
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                ListamiaTheme(Appearance(theme = ThemeChoice.DARK)) {
                    when (dialog.value) {
                        "status" -> CompactStatusDialog(chosen.value, { dialog.value = "" }, { it.name },
                            { Color(0xFFA9C8AD) }) { chosen.value = it; dialog.value = "delete" }
                        "delete" -> CompactDeleteDialog("Удалить задачу?", "Задача будет удалена без возможности восстановления.",
                            "test-delete-confirm", { dialog.value = "" }, { deleted = true; dialog.value = "" })
                    }
                }
            }
        }
        rule.onNodeWithTag("choose-status-DONE").performScrollTo().assertIsSelected()
        rule.onNodeWithTag("choose-status-PLANNED").performScrollTo().performClick()
        rule.runOnIdle { org.junit.Assert.assertEquals(TaskStatus.PLANNED, chosen.value); assertTrue(!deleted) }
        rule.onNodeWithText("Отмена").assertIsDisplayed().performClick()
        rule.runOnIdle { assertTrue(!deleted); dialog.value = "delete" }
        rule.onNodeWithTag("test-delete-confirm").assertIsDisplayed().performClick()
        rule.runOnIdle { assertTrue(deleted) }
    }

    @Test fun customRecurrenceDialogAppliesMonthlyRuleAtLargeFont() {
        val anchor = LocalDate.of(2026, 11, 29)
        var saved: com.listamia.app.domain.TaskDraft? = null
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 1.5f)) {
                ListamiaTheme { TaskEditorScreen(null, anchor, { draft, done -> saved=draft; done(null) }, {}) }
            }
        }
        rule.onNodeWithTag("repeat-menu").performScrollTo().performClick()
        rule.onNodeWithTag("repeat-CUSTOM").assertDoesNotExist()
        rule.onNodeWithTag("repeat-menu").performClick()
        rule.onNodeWithTag("repeat-CUSTOM").performClick()
        rule.onNodeWithTag("custom-period").performScrollTo().performClick()
        rule.onNodeWithTag("custom-unit-MONTHLY").performClick()
        rule.onNodeWithTag("custom-month-last").performScrollTo().performClick()
        rule.onNodeWithTag("custom-repeat-preview").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("apply-custom-repeat").assertIsDisplayed().performClick()
        rule.onNodeWithTag("custom-repeat-summary").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("task-title-input").performScrollTo().performTextInput("Проверка серии")
        rule.onNodeWithTag("category-work").performScrollTo().performClick()
        rule.onNodeWithTag("save-task").performClick()
        rule.runOnIdle { org.junit.Assert.assertEquals("MONTHLY_LAST", saved?.repeatRule) }
    }

    @Test fun customWeekdaysShareOneRowAndFooterIsFixed() {
        val appearance = mutableStateOf(Appearance(theme = ThemeChoice.LIGHT))
        val scale = mutableStateOf(1f)
        var applied = 0
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, scale.value)) {
                ListamiaTheme(appearance.value) {
                    com.listamia.app.ui.task.CustomRepeatDialog(LocalDate.of(2026,11,29),"WEEKLY","1",1,
                        "NEVER",LocalDate.of(2026,11,29).toEpochDay(),"10",{}) { _,_,days,_,_,_ -> applied=days }
                }
            }
        }
        for(theme in listOf(ThemeChoice.LIGHT,ThemeChoice.DARK)) {
            rule.runOnIdle { appearance.value=appearance.value.copy(theme=theme) }
            rule.onNodeWithTag("custom-weekday-0").performScrollTo()
            val bounds=(0..6).map { rule.onNodeWithTag("custom-weekday-"+it).fetchSemanticsNode().boundsInRoot }
            assertTrue("Weekday cells do not share a row", bounds.all { kotlin.math.abs(it.top-bounds.first().top)<=1f })
            assertTrue("Weekday cells overlap",bounds.zipWithNext().all { (left,right) -> left.right<=right.left+1f })
            rule.onNodeWithTag("apply-custom-repeat").assertIsDisplayed()
        }
        rule.onNodeWithTag("custom-weekday-6").performClick()
        rule.onNodeWithTag("apply-custom-repeat").performClick()
        rule.runOnIdle { assertTrue(applied and 64 != 0); scale.value=2f }
        rule.onNodeWithTag("apply-custom-repeat").assertIsDisplayed()
    }

    @Test fun compactTimeRejectsInvalidAndAcceptsValidInput() {
        var result: Int? = null
        rule.setContent {
            ListamiaTheme {
                com.listamia.app.ui.today.CompactTimeDialog("Начало задачи",540,{}) { result=it }
            }
        }
        rule.onNodeWithTag("time-hours").performTextClearance()
        rule.onNodeWithTag("time-hours").performTextInput("24")
        rule.onNodeWithTag("apply-time").assertIsNotEnabled()
        rule.onNodeWithTag("time-hours").performTextClearance()
        rule.onNodeWithTag("time-hours").performTextInput("23")
        rule.onNodeWithTag("time-minutes").performTextClearance()
        rule.onNodeWithTag("time-minutes").performTextInput("59")
        rule.onNodeWithTag("apply-time").assertIsEnabled().performClick()
        rule.runOnIdle { org.junit.Assert.assertEquals(1439,result) }
    }

    @Test fun calendarAtLargeFontStillSelectsDate() {
        val chosen = mutableStateOf<LocalDate?>(null)
        val day = LocalDate.of(2026, 11, 1)
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                ListamiaTheme { CalendarDialog(day, emptyList(), day.atStartOfDay(), { chosen.value = it }, {}) }
            }
        }
        rule.onNodeWithTag("calendar-day-" + day).performScrollTo().assertIsDisplayed().performClick()
        rule.runOnIdle { org.junit.Assert.assertEquals(day, chosen.value) }
    }
}
