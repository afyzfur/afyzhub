package com.afyzfur.afyzhub.ui.chat

import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import com.afyzfur.afyzhub.ui.components.glassSource
import com.afyzfur.afyzhub.ui.components.condensedGlass
import com.afyzfur.afyzhub.ui.components.LocalGlassEnabled
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.DialogWindowProvider

val LocalPanelAppearance = staticCompositionLocalOf { com.afyzfur.afyzhub.data.settings.ChatAppearance() }
val LocalInputSurfaceBounds = staticCompositionLocalOf<(androidx.compose.ui.geometry.Rect?) -> Unit> { {} }
internal val ScrimOpacity = SemanticsPropertyKey<Float>("ScrimOpacity")
val LocalFloatingPress = staticCompositionLocalOf { Offset.Unspecified }
val LocalDismissFloatingPanel = staticCompositionLocalOf<() -> Unit> { {} }
internal val PanelOpacity = SemanticsPropertyKey<Float>("PanelOpacity")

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

/** Start the fade in the popup's own composition, after its window is placed.
 * A frame-based short fade also remains visible when system animator scale is zero.
 */
@Composable
fun FloatingPanel(onDismiss: () -> Unit, bottom: Boolean = false, wide: Boolean = false,
    tag: String = "floating-panel", contentPadding: Dp = 8.dp,
    onOpacityChanged: (Float) -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val touch = LocalFloatingPress.current.let { current -> remember { current } }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val margin = with(density) { 24.dp.roundToPx() }
    val gap = with(density) { 12.dp.roundToPx() }
    val safeBottom = WindowInsets.navigationBars.getBottom(density)
    val provider = remember(touch, margin, gap, bottom, safeBottom) {
        FloatingPanelPosition(touch, margin, gap, bottom, safeBottom)
    }
    val glass = bottom && LocalGlassEnabled.current
    val appearance = LocalPanelAppearance.current
    val transparency = when (tag) {
        "model-picker-popup" -> appearance.modelPanelSeeThrough
        "thinking-sheet" -> appearance.thinkingPanelSeeThrough
        else -> 0.35f
    }
    val panelShape = RoundedCornerShape(24.dp)

    @Composable fun Panel(alpha: Float) {
        SideEffect { onOpacityChanged(alpha) }
        Box(Modifier
            .width(if (wide) (config.screenWidthDp.dp - 48.dp).coerceAtMost(440.dp) else 268.dp.coerceAtMost(config.screenWidthDp.dp - 48.dp))
            .heightIn(max = (config.screenHeightDp.dp - 128.dp).coerceAtLeast(180.dp))
            .testTag(tag)
            .semantics { this[PanelOpacity] = alpha }
            .graphicsLayer {
                this.alpha = alpha
                if (glass) { scaleX = 0.97f + 0.03f * alpha; scaleY = scaleX }
            }) {
            if (glass) {
                Box {
                    Box(Modifier.matchParentSize().drawWithCache {
                        val outline = panelShape.createOutline(size, layoutDirection, this)
                        val path = Path().apply {
                            when (outline) {
                                is Outline.Rounded -> addRoundRect(outline.roundRect)
                                is Outline.Rectangle -> addRect(outline.rect)
                                is Outline.Generic -> addPath(outline.path)
                            }
                        }
                        onDrawWithContent { clipPath(path, ClipOp.Difference) { this@onDrawWithContent.drawContent() } }
                    }.shadow(8.dp, panelShape, clip = false))
                    Box(Modifier.condensedGlass(panelShape, transparency, adjustable = true)) {
                        CompositionLocalProvider(
                            androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                            LocalDismissFloatingPanel provides { }
                        ) { Column(Modifier.fillMaxWidth().padding(vertical = contentPadding), content = content) }
                    }
                }
            } else {
                Surface(shape = panelShape,
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (bottom) 1f - transparency else 1f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    shadowElevation = 8.dp) {
                    CompositionLocalProvider(LocalDismissFloatingPanel provides { }) {
                        Column(Modifier.fillMaxWidth().padding(vertical = contentPadding), content = content)
                    }
                }
            }
        }
    }

    if (bottom) {
        GlassPanelWindow(onDismiss = onDismiss, glass = glass, content = { alpha -> Panel(alpha) })
    } else {
        var closing by remember { mutableStateOf(false) }
        var placed by remember { mutableStateOf(false) }
        var alpha by remember { mutableFloatStateOf(0f) }
        val close = { closing = true }
        val latestDismiss by rememberUpdatedState(onDismiss)
        LaunchedEffect(placed, closing) {
            if (!placed) return@LaunchedEffect
            val from = alpha
            val target = if (closing) 0f else 1f
            val started = withFrameNanos { it }
            val duration = (if (closing) 140L else 180L) * 1_000_000L
            var fraction: Float
            do {
                fraction = withFrameNanos { ((it - started).toFloat() / duration).coerceIn(0f, 1f) }
                val eased = fraction * fraction * (3f - 2f * fraction)
                alpha = from + (target - from) * eased
            } while (fraction < 1f)
            if (closing) latestDismiss()
        }
        Popup(popupPositionProvider = provider, onDismissRequest = close,
            properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true)) {
            Box(Modifier.onGloballyPositioned { placed = true }) { Panel(alpha) }
        }
    }
}

/** The surface and scrim share one frame clock inside the Dialog window. */
@Composable
private fun GlassPanelWindow(
    onDismiss: () -> Unit,
    glass: Boolean,
    content: @Composable (Float) -> Unit
) {
    var closing by remember { mutableStateOf(false) }
    var opacity by remember { mutableFloatStateOf(0f) }
    val latestDismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(Unit) {
        val started = withFrameNanos { it }
        var fraction: Float
        do {
            fraction = withFrameNanos { ((it - started).toFloat() / 180_000_000L).coerceIn(0f, 1f) }
            val eased = fraction * fraction * (3f - 2f * fraction)
            opacity = eased
        } while (fraction < 1f)
    }
    LaunchedEffect(closing) {
        if (!closing) return@LaunchedEffect
        val from = opacity
        val started = withFrameNanos { it }
        var fraction: Float
        do {
            fraction = withFrameNanos { ((it - started).toFloat() / 140_000_000L).coerceIn(0f, 1f) }
            val eased = fraction * fraction * (3f - 2f * fraction)
            opacity = from * (1f - eased)
        } while (fraction < 1f)
        latestDismiss()
    }
    val dismiss = { if (!closing) closing = true }
    val state = com.afyzfur.afyzhub.ui.components.LocalGlassState.current
    val properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false)
    val dialogContent: @Composable () -> Unit = {
        val view = androidx.compose.ui.platform.LocalView.current
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
            window?.setWindowAnimations(0)
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            onDispose { }
        }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = opacity * 0.32f)))
            Box(Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                .navigationBarsPadding().imePadding().padding(bottom = 24.dp)) { content(opacity) }
            // Keep the native dim amount zero: Compose draws the alpha scrim above with this same clock.
        }
    }
    if (glass && state != null) dev.chrisbanes.haze.HazeDialog(state, dismiss, properties, dialogContent)
    else androidx.compose.ui.window.Dialog(dismiss, properties, dialogContent)
}
