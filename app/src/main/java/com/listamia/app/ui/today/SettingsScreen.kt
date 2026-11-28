package com.listamia.app.ui.today

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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

@Composable
fun SettingsScreen(appearance: Appearance, onChange: (Appearance) -> Unit, onClose: () -> Unit, onStatistics: () -> Unit) {
    BackHandler(onBack = onClose)
    Scaffold(topBar = { DiaryHeader("Настройки", back = {
        TextButton(onClick = onClose, modifier = Modifier.testTag("close-settings")) { Text("‹ Назад") }
    }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState()).padding(LocalDiarySpacing.current.horizontal),
            verticalArrangement = Arrangement.spacedBy(LocalDiarySpacing.current.gap)) {
            Text("Тема", style = MaterialTheme.typography.titleMedium)
            ThemeChoice.entries.forEach { choice ->
                SettingChoice(when(choice) { ThemeChoice.LIGHT -> "Светлая"; ThemeChoice.DARK -> "Тёмная"; ThemeChoice.SYSTEM -> "Как в системе" },
                    appearance.theme == choice, "theme-" + choice.name) { onChange(appearance.copy(theme = choice)) }
            }
            HorizontalDivider()
            Text("Плотность интерфейса", style = MaterialTheme.typography.titleMedium)
            DensityChoice.entries.forEach { choice ->
                SettingChoice(if (choice == DensityChoice.COMPACT) "Компактная" else "Комфортная",
                    appearance.density == choice, "density-" + choice.name) { onChange(appearance.copy(density = choice)) }
            }
            Text("Размер текста определяется настройками Android.", style = MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            OutlinedButton(onClick = onStatistics, modifier = Modifier.fillMaxWidth().testTag("open-statistics")) { Text("Статистика задач") }
        }
    }
}
