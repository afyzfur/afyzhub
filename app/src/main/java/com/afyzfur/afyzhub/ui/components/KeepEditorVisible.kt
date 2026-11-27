package com.afyzfur.afyzhub.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity

/** Request relocation on focus AND keyboard/viewport changes, without arbitrary timing delays. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.keepEditorVisible(): Modifier = composed {
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    var editorHeight by remember { mutableIntStateOf(0) }
    val keyboardBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused, keyboardBottom, editorHeight) {
        if (focused) requester.bringIntoView()
    }
    this.bringIntoViewRequester(requester)
        .onFocusChanged { focused = it.isFocused }
        .onGloballyPositioned { editorHeight = it.size.height }
}
