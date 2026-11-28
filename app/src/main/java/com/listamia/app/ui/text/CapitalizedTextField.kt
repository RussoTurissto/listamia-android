package com.listamia.app.ui.text

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import com.listamia.app.ui.theme.notebookTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.delay

/** Reusable input: initial capital, keyboard suggestions and focus-visible scrolling. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CapitalizedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: String? = null,
    minLines: Int = 1,
    maxLines: Int = Int.MAX_VALUE,
) {
    val bringIntoView = remember { BringIntoViewRequester() }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(isFocused) {
        if (isFocused) {
            delay(250) // Let the keyboard finish resizing the content first.
            bringIntoView.bringIntoView()
        }
    }

    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(TextInputRules.capitalizeFirstLetter(it)) },
        label = { Text(label) },
        modifier = modifier.bringIntoViewRequester(bringIntoView).onFocusChanged { isFocused = it.isFocused },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        textStyle = notebookTextStyle(MaterialTheme.typography.bodyLarge),
        isError = isError,
        supportingText = supportingText?.let { message -> { Text(message) } },
        minLines = minLines,
        maxLines = maxLines,
    )
}
