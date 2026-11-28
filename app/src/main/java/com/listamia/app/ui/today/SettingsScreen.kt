package com.listamia.app.ui.today

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.listamia.app.ui.theme.*

@Composable
private fun SettingChoice(label: String, selected: Boolean, tag: String, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect).testTag(tag),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(horizontal = 12.dp))
        Text(label, Modifier.weight(1f).padding(vertical = 4.dp))
    }
}

private fun ThemeChoice.label() = when(this) {
    ThemeChoice.LIGHT -> "Светлая"; ThemeChoice.DARK -> "Тёмная"; ThemeChoice.SYSTEM -> "Как в системе"
}
private fun DensityChoice.label() = if (this == DensityChoice.COMPACT) "Компактная" else "Комфортная"
private fun DiaryStyle.label() = if (this == DiaryStyle.CLASSIC) "Классический" else "Блокнот"
private fun PaperChoice.label() = when(this) {
    PaperChoice.LINED -> "Классическая в линейку"; PaperChoice.VINTAGE -> "Винтажная"; PaperChoice.MARGIN -> "Линейка с красным полем"
    PaperChoice.GRID -> "В клетку"; PaperChoice.DOTS -> "В точку"; PaperChoice.WATERCOLOR -> "Отрывной блокнот"
    PaperChoice.SPIRAL -> "На пружине"; PaperChoice.BOTANICAL -> "Плотная бумага"; PaperChoice.PARCHMENT -> "Лист ежедневника"; PaperChoice.PLAIN -> "Кремовая без разметки"
}
private fun HeaderChoice.label() = when(this) {
    HeaderChoice.NONE -> "Без заставки"; HeaderChoice.MOUNTAINS -> "Горный пейзаж"; HeaderChoice.LAKE -> "Лесное озеро"
    HeaderChoice.LAVENDER -> "Лавандовое поле"; HeaderChoice.SAKURA -> "Цветущая сакура"; HeaderChoice.COAST -> "Морское побережье"
    HeaderChoice.STARS -> "Звёздное небо"; HeaderChoice.AUTUMN -> "Осенний парк"; HeaderChoice.LIBRARY -> "Уютная библиотека"
    HeaderChoice.JAPANESE -> "Японский сад"; HeaderChoice.GOLD -> "Винтажный интерьер"
}
private fun HeaderHeight.label() = when(this) {
    HeaderHeight.COMPACT -> "Компактная"; HeaderHeight.STANDARD -> "Стандартная"; HeaderHeight.LARGE -> "Увеличенная"
}
private fun InkChoice.label() = when(this) {
    InkChoice.DEFAULT -> "По умолчанию"; InkChoice.BLUE -> "Синий"; InkChoice.GREEN -> "Зелёный";
    InkChoice.BURGUNDY -> "Бордовый"; InkChoice.VIOLET -> "Фиолетовый"
}
private fun DiaryFont.label() = if (this == DiaryFont.PRINT) "Печатный" else "Рукописный (русский и английский)"

@Composable
private fun SettingMenu(title: String, value: String, tag: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
        Text("›", modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
fun SettingsScreen(appearance: Appearance, onChange: (Appearance) -> Unit, onClose: () -> Unit, onStatistics: () -> Unit) {
    var menu by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler { if (menu != null) menu = null else onClose() }
    Scaffold(topBar = { DiaryHeader("Настройки", back = {
        TextButton(onClick = onClose, modifier = Modifier.testTag("close-settings")) { Text("‹ Назад") }
    }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState()).padding(LocalDiarySpacing.current.horizontal),
            verticalArrangement = Arrangement.spacedBy(LocalDiarySpacing.current.gap)) {
            Text("Оформление", style = MaterialTheme.typography.titleLarge)
            SettingMenu("Стиль ежедневника", appearance.style.label(), "settings-style") { menu = "style" }
            SettingMenu("Тема", appearance.theme.label(), "settings-theme") { menu = "theme" }
            SettingMenu("Плотность интерфейса", appearance.density.label(), "settings-density") { menu = "density" }
            SettingMenu("Лист блокнота", appearance.paper.label(), "settings-paper") { menu = "paper" }
            SettingMenu("Верхняя заставка", appearance.header.label(), "settings-header") { menu = "header" }
            SettingMenu("Высота заставки", appearance.headerHeight.label(), "settings-header-height") { menu = "header-height" }
            SettingMenu("Цвет чернил", appearance.ink.label(), "settings-ink") { menu = "ink" }
            SettingMenu("Шрифт записей", appearance.font.label(), "settings-font") { menu = "font" }
            SettingMenu("Шрифт заголовков", appearance.headingFont.label(), "settings-heading") { menu = "heading" }
            SettingMenu("Дополнительное оформление", "Текстура и анимации", "settings-extra") { menu = "extra" }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Предпросмотр записи", style = MaterialTheme.typography.labelMedium)
                    Column(Modifier.fillMaxWidth().diarySheet(preview = true).padding(8.dp)) {
                        DiaryBanner(preview = true)
                        NotebookHeading("Приоритетные")
                    }
                    NotebookText("Запланировать день\nMake time for what matters.", style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().testTag("appearance-preview"))
                }
            }
            Text("Размер текста определяется настройками Android.", style = MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            OutlinedButton(onClick = onStatistics, modifier = Modifier.fillMaxWidth().testTag("open-statistics")) { Text("Статистика задач") }
        }
    }
    val active = menu ?: return
    AlertDialog(onDismissRequest = { menu = null },
        title = { Text(when(active) {
            "style" -> "Стиль ежедневника"; "theme" -> "Тема"; "density" -> "Плотность интерфейса";
            "paper" -> "Лист блокнота"; "ink" -> "Цвет чернил"; "font" -> "Шрифт записей"
            "header" -> "Верхняя заставка"; "header-height" -> "Высота заставки"; "heading" -> "Шрифт заголовков"
            else -> "Дополнительное оформление"
        }) },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                when(active) {
                    "style" -> DiaryStyle.entries.forEach { choice ->
                        SettingChoice(choice.label(), appearance.style == choice, "style-" + choice.name) { onChange(appearance.copy(style = choice)) }
                    }
                    "theme" -> ThemeChoice.entries.forEach { choice ->
                        SettingChoice(choice.label(), appearance.theme == choice, "theme-" + choice.name) { onChange(appearance.copy(theme = choice)) }
                    }
                    "density" -> DensityChoice.entries.forEach { choice ->
                        SettingChoice(choice.label(), appearance.density == choice, "density-" + choice.name) { onChange(appearance.copy(density = choice)) }
                    }
                    "paper" -> {
                        Text("Выбор листа включает стиль блокнота.", style = MaterialTheme.typography.bodySmall)
                        PaperChoice.entries.forEach { choice ->
                            SettingChoice(choice.label(), appearance.paper == choice, "paper-" + choice.name) { onChange(appearance.copy(paper = choice, style = DiaryStyle.NOTEBOOK)) }
                            Box(Modifier.fillMaxWidth().height(76.dp).diarySheet(choice, preview = true).testTag("paper-preview-" + choice.name))
                        }
                    }
                    "header" -> HeaderChoice.entries.forEach { choice ->
                        SettingChoice(choice.label(), appearance.header == choice, "header-" + choice.name) { onChange(appearance.copy(header = choice)) }
                        DiaryBanner(choice, preview = true)
                    }
                    "header-height" -> HeaderHeight.entries.forEach { choice ->
                        SettingChoice(choice.label(), appearance.headerHeight == choice, "header-height-" + choice.name) { onChange(appearance.copy(headerHeight = choice)) }
                    }
                    "heading" -> {
                        DiaryFont.entries.forEach { choice ->
                            SettingChoice(if (choice == DiaryFont.PRINT) "Печатный" else "Жирный рукописный", appearance.headingFont == choice, "heading-" + choice.name) { onChange(appearance.copy(headingFont = choice)) }
                        }
                        NotebookHeading("Приоритетные · Work")
                    }
                    "ink" -> InkChoice.entries.forEach { choice ->
                        SettingChoice(choice.label(), appearance.ink == choice, "ink-" + choice.name) { onChange(appearance.copy(ink = choice)) }
                    }
                    "font" -> DiaryFont.entries.forEach { choice ->
                        SettingChoice(choice.label(), appearance.font == choice, "font-" + choice.name) { onChange(appearance.copy(font = choice)) }
                    }
                    else -> {
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Текстура бумаги", Modifier.weight(1f))
                            Switch(appearance.paperTexture, { onChange(appearance.copy(paperTexture = it)) }, Modifier.testTag("paper-texture"))
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Плавные анимации", Modifier.weight(1f))
                            Switch(appearance.animations, { onChange(appearance.copy(animations = it)) }, Modifier.testTag("appearance-animations"))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { menu = null }, modifier = Modifier.testTag("close-appearance-menu")) { Text("Готово") } })
}
