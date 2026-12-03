package com.listamia.app.ui.today

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.listamia.app.R
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.listamia.app.ui.theme.*

@Composable
private fun SettingChoice(label: String, selected: Boolean, tag: String, onSelect: () -> Unit) {
    CompactOption(label,selected,tag,onClick=onSelect)
}

@Composable
private fun FontSettingChoice(choice: DiaryFont, selected: Boolean, tag: String,
    heading: Boolean = false, onSelect: () -> Unit) {
    val scheme=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clip(RoundedCornerShape(8.dp))
        .background(if(selected) scheme.primaryContainer.copy(alpha=.4f) else Color.Transparent)
        .selectable(selected=selected,role=Role.RadioButton,onClick=onSelect).testTag(tag)
        .padding(horizontal=6.dp,vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),
        verticalAlignment=Alignment.CenterVertically) {
        DiaryGlyph(if(selected) "DONE" else "PLANNED",Modifier.size(18.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(1.dp)) {
            Text(if(choice==DiaryFont.PRINT) "Печатный" else if(heading) "Жирный рукописный" else "Рукописный",
                style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.Medium)
            Text("Пример записи / Sample text",
                fontFamily=if(choice==DiaryFont.HANDWRITTEN) FontFamily(Font(R.font.caveat)) else FontFamily.Default,
                fontWeight=if(heading) FontWeight.Bold else FontWeight.Normal,
                fontSize=if(choice==DiaryFont.HANDWRITTEN) 18.sp else 13.sp,color=scheme.onSurfaceVariant)
        }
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
private fun HeadingColorMode.label() = when(this) {
    HeadingColorMode.UNIFORM -> "Единый цвет"; HeadingColorMode.IMPORTANCE -> "По значимости"
    HeadingColorMode.INDIVIDUAL -> "Индивидуальный"
}
private val headingPalette = listOf("Автоматический" to null, "Чёрный" to 0xFF292929.toInt(),
    "Коричневый" to 0xFF79513B.toInt(), "Синий" to 0xFF28558C.toInt(), "Зелёный" to 0xFF326B45.toInt(),
    "Красный" to 0xFFA43737.toInt(), "Бордовый" to 0xFF8C3448.toInt(), "Фиолетовый" to 0xFF7950A0.toInt(),
    "Графитовый" to 0xFF63656D.toInt(), "Золотистый" to 0xFFA17A32.toInt())
private fun colorLabel(color: Int?): String = headingPalette.firstOrNull { it.second == color }?.first
    ?: String.format(java.util.Locale.ROOT, "#%06X", (color ?: 0) and 0xFFFFFF)

@Composable
private fun HeadingColorPicker(selected: Int?, onSelect: (Int?) -> Unit) {
    var hex by rememberSaveable(selected) { mutableStateOf(String.format(java.util.Locale.ROOT, "%06X", (selected ?: 0xFF332B28.toInt()) and 0xFFFFFF)) }
    val parsed = hex.toIntOrNull(16)?.takeIf { hex.length == 6 }?.or(0xFF000000.toInt())
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns=if(maxWidth>=220.dp && androidx.compose.ui.platform.LocalDensity.current.fontScale<=1.3f) 2 else 1
        Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
            headingPalette.withIndex().chunked(columns).forEach { chunk ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    chunk.forEach { (index,entry) ->
                        val (name,color)=entry
                        val active=selected==color
                        Row(Modifier.weight(1f).heightIn(min=48.dp).clip(RoundedCornerShape(8.dp))
                            .background(if(active) MaterialTheme.colorScheme.primaryContainer.copy(alpha=.4f) else Color.Transparent)
                            .selectable(active,role=Role.RadioButton,onClick={ onSelect(color) }).testTag("heading-swatch-"+index)
                            .padding(horizontal=4.dp,vertical=3.dp),verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp))
                                .background(color?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurface)
                                .then(if(active) Modifier.border(2.dp,MaterialTheme.colorScheme.primary,RoundedCornerShape(6.dp)) else Modifier))
                            Text(name,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,
                                fontWeight=if(active) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                    repeat(columns-chunk.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    Text("Собственный цвет", style = MaterialTheme.typography.titleMedium)
    val rgb = parsed ?: selected ?: 0xFF332B28.toInt()
    for ((label, shift) in listOf("Красный" to 16, "Зелёный" to 8, "Синий" to 0)) {
        val channel = (rgb shr shift) and 255
        Text("$label: $channel")
        Slider(value = channel.toFloat(), onValueChange = {
            val changed = (rgb and (255 shl shift).inv()) or (it.roundToInt().coerceIn(0,255) shl shift)
            hex = String.format(java.util.Locale.ROOT, "%06X", changed and 0xFFFFFF)
        }, valueRange = 0f..255f)
    }
    CompactNumber(hex,{ hex=it.uppercase().filter { c -> c in "0123456789ABCDEF" }.take(6) },
        Modifier.fillMaxWidth(),"HEX (RGB)",error=parsed==null,numeric=false,fieldTag="heading-hex")
    if (parsed != null) Box(Modifier.fillMaxWidth().height(32.dp).background(Color(parsed), RoundedCornerShape(4.dp)))
    TextButton(onClick = { parsed?.let(onSelect) }, enabled = parsed != null, modifier = Modifier.testTag("apply-heading-color")) {
        Text("Применить цвет")
    }
}

private fun DiaryFont.label() = if (this == DiaryFont.PRINT) "Печатный" else "Рукописный (русский и английский)"

private enum class SettingsGroup(val title: String, val description: String, val icon: String) {
    APPEARANCE("Внешний вид", "Стиль, тема, плотность", "palette"),
    PAPER("Бумага и блокнот", "Листы и текстура", "notebook"),
    HEADER("Заставка", "Изображение и высота", "image"),
    FONTS("Шрифты и цвета", "Почерк, чернила, заголовки", "pen"),
    ANIMATIONS("Анимации", "Плавность интерфейса", "sparkles"),
    CATEGORIES("Категории задач","Названия, цвета, значки и порядок","folder"),
    NOTIFICATIONS("Уведомления", "Напоминания, сводки, звуки и вибрация", "bell"),
    UPDATES("Обновления приложения", "Проверка, загрузка и история версий", "refresh"),
    BACKUP("Резервное копирование", "Копии, восстановление и перенос данных", "backup"),
    LAN("Подключение к ПК", "Проверка соединения в локальной сети", "refresh")
}

@Composable
internal fun SettingsPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(content = content)
    }
}

@Composable
internal fun SettingsSeparator() {
    HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun SettingMenu(title: String, value: String, tag: String, icon: String? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).testTag(tag)
        .heightIn(min = 50.dp).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (icon != null) Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            DiaryGlyph(icon, Modifier.size(19.dp).testTag("$tag-icon"))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DiaryGlyph("chevron", Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SettingsSwitch(title: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked, onChange, Modifier.testTag(tag))
    }
}

@Composable
private fun AppearancePreview() {
    SettingsPanel {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Предпросмотр записи", style = MaterialTheme.typography.labelMedium)
            DiaryBanner(preview = true)
            NotebookPage(Modifier.fillMaxWidth()) {
                NotebookHeading("Приоритетные")
                NotebookText("Запланировать день\nMake time for what matters.", style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().testTag("appearance-preview"))
            }
        }
    }
}

@Composable
private fun SettingsFooter() {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    Surface(Modifier.fillMaxWidth().testTag("settings-footer"), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Листамия", fontFamily = FontFamily(Font(R.font.caveat)), fontSize = 24.sp,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
            Text("Версия " + version, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("settings-version"))
        }
    }
}

@Composable
fun SettingsScreen(appearance: Appearance, onChange: (Appearance) -> Unit, onClose: () -> Unit, onStatistics: () -> Unit,
    categories:List<com.listamia.app.data.CategoryDefinition> = com.listamia.app.data.CategoryCatalog.defaults,
    onSaveCategories:(List<com.listamia.app.data.CategoryDefinition>,(String?)->Unit)->Unit={_,done->done("Недоступно")},
    lanSettings: (@Composable () -> Unit)? = null) {
    var group by rememberSaveable { mutableStateOf<SettingsGroup?>(null) }
    var menu by rememberSaveable { mutableStateOf<String?>(null) }
    var colorTarget by rememberSaveable { mutableStateOf<String?>(null) }
    fun goBack() {
        if(com.listamia.app.backup.BackupEngine.busy.value) return
        if (colorTarget != null) colorTarget = null
        else if (menu != null) menu = null
        else if (group != null) group = null
        else onClose()
    }
    BackHandler { goBack() }
    Scaffold(topBar = { DiaryHeader(group?.title ?: "Настройки", back = {
        TextButton(onClick = ::goBack, modifier = Modifier.testTag(if (group == null) "close-settings" else "settings-back")) { Text("‹ Назад") }
    }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            key(group) {
                if (group == SettingsGroup.LAN && lanSettings != null) {
                    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
                        lanSettings()
                    }
                } else Column(Modifier.weight(1f).fillMaxWidth().testTag("settings-scroll")
                    .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when(group) {
                        null -> {
                            Text("ОФОРМЛЕНИЕ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            SettingsPanel {
                                SettingsGroup.entries.filter { it in listOf(SettingsGroup.APPEARANCE,SettingsGroup.PAPER,SettingsGroup.HEADER,SettingsGroup.FONTS,SettingsGroup.ANIMATIONS) }.forEachIndexed { index, section ->
                                    if (index > 0) SettingsSeparator()
                                    SettingMenu(section.title, section.description, "settings-group-" + section.name, section.icon) { group = section }
                                }
                            }
                            Text("ЕЖЕДНЕВНИК", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            SettingsPanel {
                                SettingMenu(SettingsGroup.NOTIFICATIONS.title,SettingsGroup.NOTIFICATIONS.description,"settings-group-NOTIFICATIONS","bell") { group=SettingsGroup.NOTIFICATIONS }
                                SettingsSeparator()
                                SettingMenu(SettingsGroup.CATEGORIES.title,SettingsGroup.CATEGORIES.description,"settings-group-CATEGORIES","folder"){group=SettingsGroup.CATEGORIES}
                                SettingsSeparator()
                                SettingMenu("Статистика", "Задачи и продуктивность", "open-statistics", "chart", onClick = onStatistics)
                            }
                            Text("ПРИЛОЖЕНИЕ",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            SettingsPanel {
                                SettingMenu(SettingsGroup.UPDATES.title,SettingsGroup.UPDATES.description,"settings-group-UPDATES",SettingsGroup.UPDATES.icon) { group=SettingsGroup.UPDATES }
                                SettingsSeparator()
                                SettingMenu(SettingsGroup.BACKUP.title,SettingsGroup.BACKUP.description,"settings-group-BACKUP",SettingsGroup.BACKUP.icon) { group=SettingsGroup.BACKUP }
                                if (lanSettings != null) {
                                    SettingsSeparator()
                                    val section = SettingsGroup.LAN
                                    SettingMenu(section.title, section.description, "settings-group-LAN", section.icon) { group = section }
                                }
                            }
                        }
                        SettingsGroup.APPEARANCE -> {
                            SettingsPanel {
                                SettingMenu("Стиль ежедневника", appearance.style.label(), "settings-style") { menu = "style" }
                                SettingsSeparator()
                                SettingMenu("Тема", appearance.theme.label(), "settings-theme") { menu = "theme" }
                                SettingsSeparator()
                                SettingMenu("Плотность интерфейса", appearance.density.label(), "settings-density") { menu = "density" }
                            }
                            AppearancePreview()
                        }
                        SettingsGroup.PAPER -> {
                            SettingsPanel {
                                SettingMenu("Лист блокнота", appearance.paper.label(), "settings-paper") { menu = "paper" }
                                SettingsSeparator()
                                SettingsSwitch("Текстура бумаги", appearance.paperTexture, "paper-texture") { onChange(appearance.copy(paperTexture = it)) }
                            }
                            AppearancePreview()
                        }
                        SettingsGroup.HEADER -> {
                            SettingsPanel {
                                SettingMenu("Верхняя заставка", appearance.header.label(), "settings-header") { menu = "header" }
                                SettingsSeparator()
                                SettingMenu("Высота заставки", appearance.headerHeight.label(), "settings-header-height") { menu = "header-height" }
                            }
                            AppearancePreview()
                        }
                        SettingsGroup.FONTS -> {
                            SettingsPanel {
                                SettingMenu("Шрифт записей", appearance.font.label(), "settings-font") { menu = "font" }
                                SettingsSeparator()
                                SettingMenu("Цвет чернил", appearance.ink.label(), "settings-ink") { menu = "ink" }
                                SettingsSeparator()
                                SettingMenu("Шрифт заголовков", appearance.headingFont.label(), "settings-heading") { menu = "heading" }
                                SettingsSeparator()
                                SettingMenu("Цвет заголовков", appearance.headingColorMode.label(), "settings-heading-color") { menu = "heading-color" }
                            }
                            AppearancePreview()
                            Text("Размер текста определяется настройками Android.", style = MaterialTheme.typography.bodySmall)
                        }
                        SettingsGroup.CATEGORIES -> CategorySettings(categories,onSaveCategories)
                        SettingsGroup.NOTIFICATIONS -> NotificationSettingsContent()
                        SettingsGroup.UPDATES -> com.listamia.app.updates.UpdateSettings()
                        SettingsGroup.BACKUP -> com.listamia.app.backup.BackupSettings()
                        SettingsGroup.LAN -> lanSettings?.invoke()
                        SettingsGroup.ANIMATIONS -> SettingsPanel {
                            SettingsSwitch("Плавные анимации", appearance.animations, "appearance-animations") { onChange(appearance.copy(animations = it)) }
                        }
                    }
                }
            }
            if (group == null) SettingsFooter()
        }
    }
    val active = menu ?: return
    val target = colorTarget
    if (target != null) {
        val section = HeadingSection.entries.firstOrNull { it.name == target }
        val selected = if (section == null) appearance.headingColor else appearance.sectionColor(section)
        CompactAlertDialog(onDismissRequest = { colorTarget = null },
            title = { Text(section?.label ?: "Общий цвет") },
            text = { Column {
                HeadingColorPicker(selected) { color ->
                    onChange(if (section == null) appearance.copy(headingColor = color) else appearance.withSectionColor(section, color))
                }
                NotebookHeading(section?.label ?: "Приоритетные", section = section ?: HeadingSection.PRIORITY)
            } },
            confirmButton = { CompactAction("Готово",{ colorTarget=null },Modifier.fillMaxWidth().testTag("close-heading-color-picker"),filled=true) })
        return
    }
    CompactAlertDialog(onDismissRequest = { menu = null },
        title = { Text(when(active) {
            "style" -> "Стиль ежедневника"; "theme" -> "Тема"; "density" -> "Плотность интерфейса";
            "paper" -> "Лист блокнота"; "ink" -> "Цвет чернил"; "font" -> "Шрифт записей"
            "header" -> "Верхняя заставка"; "header-height" -> "Высота заставки"; "heading" -> "Шрифт заголовков"
            "heading-color" -> "Цвет заголовков"
            else -> "Дополнительное оформление"
        }) },
        text = {
            Column {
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
                            Box(Modifier.fillMaxWidth().height(56.dp).diarySheet(choice, preview = true).testTag("paper-preview-" + choice.name))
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
                            FontSettingChoice(choice,appearance.headingFont==choice,"heading-"+choice.name,heading=true) { onChange(appearance.copy(headingFont=choice)) }
                        }
                        NotebookHeading("Приоритетные · Work")
                    }
                    "heading-color" -> {
                        HeadingColorMode.entries.forEach { mode ->
                            SettingChoice(mode.label(), appearance.headingColorMode == mode, "heading-mode-" + mode.name) {
                                onChange(appearance.copy(headingColorMode = mode))
                            }
                        }
                        when (appearance.headingColorMode) {
                            HeadingColorMode.UNIFORM -> SettingMenu("Общий цвет", colorLabel(appearance.headingColor), "heading-color-uniform") { colorTarget = "UNIFORM" }
                            HeadingColorMode.INDIVIDUAL -> HeadingSection.entries.forEach { section ->
                                SettingMenu(section.label, colorLabel(appearance.sectionColor(section)), "heading-color-" + section.name) { colorTarget = section.name }
                            }
                            else -> Text("Красный — приоритеты, синий — работа, зелёный — личные, фиолетовый — заметки.")
                        }
                        Text("Предпросмотр", style = MaterialTheme.typography.labelMedium)
                        Column(Modifier.fillMaxWidth().diarySheet(preview = true).padding(12.dp)) {
                            HeadingSection.entries.forEach { NotebookHeading(it.label, section = it) }
                        }
                    }
                    "ink" -> InkChoice.entries.forEach { choice ->
                        SettingChoice(choice.label(), appearance.ink == choice, "ink-" + choice.name) { onChange(appearance.copy(ink = choice)) }
                    }
                    "font" -> DiaryFont.entries.forEach { choice ->
                        FontSettingChoice(choice,appearance.font==choice,"font-"+choice.name) { onChange(appearance.copy(font=choice)) }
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
        confirmButton = { CompactAction("Готово",{ menu=null },Modifier.fillMaxWidth().testTag("close-appearance-menu"),filled=true) })
}
