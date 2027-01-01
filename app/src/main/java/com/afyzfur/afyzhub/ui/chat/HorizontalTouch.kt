package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

internal class HorizontalTouch { var reserved = false }
internal val LocalHorizontalTouch = staticCompositionLocalOf<HorizontalTouch?> { null }

// Only descendants on the actual hit path see this down. Don't consume it: taps,
// vertical list scrolling and a horizontal drag at either end must still work.
@Composable
internal fun Modifier.reserveHorizontalTouch(): Modifier {
    val owner = LocalHorizontalTouch.current ?: return this
    return pointerInput(owner) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            owner.reserved = true
        }
    }
}

internal suspend fun AwaitPointerEventScope.awaitHorizontalOwner(owner: HorizontalTouch): androidx.compose.ui.input.pointer.PointerInputChange {
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    owner.reserved = false
    awaitPointerEvent(PointerEventPass.Final)
    return down
}
