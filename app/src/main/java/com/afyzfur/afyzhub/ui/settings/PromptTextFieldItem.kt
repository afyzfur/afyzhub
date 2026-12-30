package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.ui.components.keepEditorVisible

/** A single local TextFieldValue owns cursor, selection and IME composition for this preset. */
@Composable
fun PromptTextFieldItem(
    profileId: String,
    groupId: String,
    field: String,
    title: String,
    value: String,
    viewModel: ApiProfilesViewModel,
    placeholder: String = "",
    subtitle: String? = null,
    singleLine: Boolean = false
) {
    key(profileId, groupId, field) {
        var attached by remember { mutableStateOf(true) }
        var draft by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
        var focused by remember { mutableStateOf(false) }
        var dirty by remember { mutableStateOf(false) }
        LaunchedEffect(value, focused) {
            if (draft.text == value) dirty = false
            else if (!dirty && !focused) draft = TextFieldValue(value, TextRange(value.length))
        }
        DisposableEffect(Unit) {
            onDispose {
                attached = false
                viewModel.flushPromptText()
            }
        }
        val colors = MaterialTheme.colorScheme
        val style = if (singleLine) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge
        Column(Modifier.padding(horizontal = 16.dp, vertical = if (singleLine) 16.dp else 10.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge,
                color = if (focused) colors.primary else colors.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            BasicTextField(
                value = draft,
                onValueChange = { next ->
                    if (attached) {
                        if (next.text != draft.text) {
                            dirty = next.text != value
                            viewModel.editPromptText(profileId, groupId, field, next.text)
                        }
                        draft = next
                    }
                },
                singleLine = singleLine,
                minLines = when { singleLine -> 1; field == "role" -> 3; else -> 2 },
                maxLines = if (singleLine) 1 else 10,
                textStyle = style.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier.fillMaxWidth().onFocusChanged {
                    if (focused && !it.isFocused) viewModel.flushPromptText()
                    focused = it.isFocused
                }.keepEditorVisible(),
                decorationBox = { inner ->
                    val background = if (singleLine) Modifier else Modifier
                        .background(if (focused) colors.surfaceContainer else colors.surfaceContainerLow, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                    Box(Modifier.fillMaxWidth().then(background)) {
                        if (draft.text.isEmpty()) Text(placeholder, style = style, color = colors.onSurfaceVariant)
                        inner()
                    }
                }
            )
            if (!subtitle.isNullOrBlank()) Text(subtitle, Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}
