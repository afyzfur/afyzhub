package com.afyzfur.afyzhub.ui.chat

import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/** Window-local press coordinates. Updated by the host's non-consuming Initial-pass observer. */
val LocalFloatingPress = staticCompositionLocalOf { Offset.Unspecified }
val LocalDismissFloatingPanel = staticCompositionLocalOf<() -> Unit> { {} }

internal class FloatingPanelPosition(private val touch: Offset, private val margin: Int, private val gap: Int,
    private val bottom: Boolean, private val bottomInset: Int = 0) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection,
        popupContentSize: IntSize): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        val maxY = (windowSize.height - popupContentSize.height - margin - bottomInset).coerceAtLeast(margin)
        if (bottom || !touch.isSpecified) return IntOffset(((windowSize.width - popupContentSize.width) / 2).coerceIn(margin, maxX), maxY)
        val right = touch.x.toInt() + gap
        val x = if (right + popupContentSize.width <= windowSize.width - margin) right else touch.x.toInt() - popupContentSize.width - gap
        val below = touch.y.toInt() + gap
        val y = if (below + popupContentSize.height <= windowSize.height - margin) below else touch.y.toInt() - popupContentSize.height - gap
        return IntOffset(x.coerceIn(margin, maxX), y.coerceIn(margin, maxY))
    }
}

/** A detached rounded panel: the underlying page stays visible around all four edges. */
@Composable
fun FloatingPanel(onDismiss: () -> Unit, bottom: Boolean = false, wide: Boolean = false,
    tag: String = "floating-panel", contentPadding: Dp = 8.dp, content: @Composable ColumnScope.() -> Unit) {
    var visible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val latestDismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(Unit) { visible = true }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(if (closing) 120 else 150), label = "floating-panel-alpha",
        finishedListener = { if (closing && it == 0f) latestDismiss() }
    )
    val dismiss: () -> Unit = {
        if (!closing) { closing = true; visible = false }
    }
    val currentTouch = LocalFloatingPress.current
    val touch = remember { currentTouch }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val margin = with(density) { 16.dp.roundToPx() }
    val gap = with(density) { 10.dp.roundToPx() }
    val safeBottom = WindowInsets.navigationBars.getBottom(density)
    val provider = remember(touch, margin, gap, bottom, safeBottom) { FloatingPanelPosition(touch, margin, gap, bottom, if (bottom) safeBottom else 0) }
    Popup(popupPositionProvider = provider, onDismissRequest = dismiss,
        properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true)) {
        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.97f),
            shadowElevation = 10.dp,
            modifier = Modifier.width(if (wide) (config.screenWidthDp.dp - 32.dp).coerceAtMost(440.dp) else 280.dp)
                .heightIn(max = (config.screenHeightDp.dp - 128.dp).coerceAtLeast(180.dp))
                .testTag(tag).graphicsLayer { this.alpha = alpha }) {
            CompositionLocalProvider(LocalDismissFloatingPanel provides dismiss) {
                Column(Modifier.fillMaxWidth().padding(vertical = contentPadding), content = content)
            }
        }
    }
}
