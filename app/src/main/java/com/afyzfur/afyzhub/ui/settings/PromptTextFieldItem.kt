package com.afyzfur.afyzhub.ui.settings

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged

/** Keep the IME composing region/cursor local; DataStore acknowledgements never drive typing. */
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
    // 丢弃已退出编辑器的迟到输入法回调，避免它们再次提交文字。
    key(profileId, groupId, field) {
        var attached by remember { mutableStateOf(true) }
        var draft by remember { mutableStateOf(value) }
        var focused by remember { mutableStateOf(false) }
        var dirty by remember { mutableStateOf(false) }
        LaunchedEffect(value) {
            if (value == draft) dirty = false
            else if (!dirty && !focused) draft = value
        }
        DisposableEffect(Unit) {
            onDispose {
                attached = false
                viewModel.flushPromptText()
            }
        }
        SettingsTextFieldItem(
            identityKey = listOf(profileId, groupId, field), title = title, value = draft,
            onValueChange = { text ->
                // 光标和输入法组合区变化不应重新写入旧文本。
                if (attached && text != draft) {
                    draft = text
                    dirty = text != value
                    viewModel.editPromptText(profileId, groupId, field, text)
                }
            },
            modifier = Modifier.onFocusChanged {
                focused = it.hasFocus
                if (!it.hasFocus) {
                    viewModel.flushPromptText()
                    if (!dirty) draft = value
                }
            },
            placeholder = placeholder, subtitle = subtitle, singleLine = singleLine, maxLines = 10
        )
    }
}
