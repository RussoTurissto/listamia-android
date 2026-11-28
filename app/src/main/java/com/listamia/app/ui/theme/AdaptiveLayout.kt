package com.listamia.app.ui.theme

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// Natural height, unlike a fixed-height app bar: labels can wrap at large system font sizes.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiaryHeader(title: String, back: (@Composable () -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = LocalDiarySpacing.current.horizontal, vertical = 2.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                back?.invoke()
                Text(title, style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.align(androidx.compose.ui.Alignment.CenterVertically).padding(vertical = 6.dp))
                actions()
            }
        }
    }
}
