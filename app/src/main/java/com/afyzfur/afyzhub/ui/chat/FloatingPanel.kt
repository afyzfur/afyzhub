package com.afyzfur.afyzhub.ui.chat

import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.foundation.background
import androidx.compose.ui.window.DialogWindowProvider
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
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

val LocalPanelAppearance = staticCompositionLocalOf { com.afyzfur.afyzhub.data.settings.ChatAppearance() }
val LocalInputSurfaceBounds = staticCompositionLocalOf<(androidx.compose.ui.geometry.Rect?) -> Unit> { {} }
val LocalFloatingPress = staticCompositionLocalOf { Offset.Unspecified }
val LocalDismissFloatingPanel = staticCompositionLocalOf<() -> Unit> { {} }
internal val ScrimOpacity = SemanticsPropertyKey<Float>("ScrimOpacity")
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
    tag: String = "floating-panel", contentPadding: Dp = 8.dp, content: @Composable ColumnScope.() -> Unit) {
    val touch = LocalFloatingPress.current.let { current -> remember { current } }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val margin = with(density) { 24.dp.roundToPx() }
    val gap = with(density) { 12.dp.roundToPx() }
    val safeBottom = WindowInsets.navigationBars.getBottom(density)
    val provider = remember(touch, margin, gap, bottom, safeBottom) {
        FloatingPanelPosition(touch, margin, gap, bottom, safeBottom)
    }
    var closing by remember { mutableStateOf(false) }
    val dismiss: () -> Unit = { closing = true }
    val latestDismiss by rememberUpdatedState(onDismiss)
    val glass = bottom && LocalGlassEnabled.current
    val appearance = LocalPanelAppearance.current
    val transparency = when (tag) {
        "model-picker-popup" -> appearance.modelPanelSeeThrough
        "thinking-sheet" -> appearance.thinkingPanelSeeThrough
        else -> 0.35f
    }
    val progress = remember { mutableFloatStateOf(0f) }
    GlassPanelWindow(provider, dismiss, glass, bottom, progress) {
        var placed by remember { mutableStateOf(false) }
        var opacity by progress
        LaunchedEffect(placed, closing) {
            if (!placed) return@LaunchedEffect
            val from = opacity
            val target = if (closing) 0f else 1f
            // Leave one placed, transparent frame before the first visible change.
            val started = withFrameNanos { it }
            val duration = (if (closing) 140L else 180L) * 1_000_000L
            do {
                val fraction = withFrameNanos { ((it - started).toFloat() / duration).coerceIn(0f, 1f) }
                val eased = fraction * fraction * (3f - 2f * fraction)
                opacity = from + (target - from) * eased
            } while (fraction < 1f)
            if (closing) latestDismiss()
        }
        Box(Modifier
            .width(if (wide) (config.screenWidthDp.dp - 48.dp).coerceAtMost(440.dp) else 268.dp.coerceAtMost(config.screenWidthDp.dp - 48.dp))
            .heightIn(max = (config.screenHeightDp.dp - 128.dp).coerceAtLeast(180.dp))
            .onGloballyPositioned { placed = true }
            .testTag(tag)
            .semantics { this[PanelOpacity] = opacity }
            .graphicsLayer {
                alpha = opacity
                if (glass) { scaleX = 0.97f + 0.03f * opacity; scaleY = scaleX }
            }) {
            CompositionLocalProvider(LocalDismissFloatingPanel provides dismiss) {
                FloatingPanelPlate(glass, if (bottom) transparency else 0f, contentPadding = contentPadding, content = content)
            }
        }
    }
}

/** Keep animation inside the window composition; background and plate share its progress. */
@Composable
private fun GlassPanelWindow(provider: PopupPositionProvider, dismiss: () -> Unit,
    glass: Boolean, bottom: Boolean, progress: MutableFloatState, content: @Composable () -> Unit) {
    val state = com.afyzfur.afyzhub.ui.components.LocalGlassState.current
    if (bottom) {
        val properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false)
        val dialogContent: @Composable () -> Unit = {
            val view = androidx.compose.ui.platform.LocalView.current
            DisposableEffect(view) {
                val window = (view.parent as? DialogWindowProvider)?.window
                window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                window?.setDimAmount(0f)
                window?.setWindowAnimations(0)
                onDispose { }
            }
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.matchParentSize().testTag("floating-panel-scrim")
                    .semantics { this[ScrimOpacity] = progress.floatValue * 0.32f }.background(
                    androidx.compose.ui.graphics.Color.Black.copy(alpha = progress.floatValue * 0.32f))
                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null, onClick = dismiss))
                Box(Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                    .navigationBarsPadding().imePadding().padding(bottom = 24.dp)) { content() }
            }
        }
        if (glass && state != null) dev.chrisbanes.haze.HazeDialog(state, dismiss, properties, dialogContent)
        else androidx.compose.ui.window.Dialog(dismiss, properties, dialogContent)
    } else {
        Popup(popupPositionProvider = provider, onDismissRequest = dismiss,
            properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true)) { content() }
    }
}

/** Shared plate used by live settings preview and real floating windows. */
@Composable
internal fun FloatingPanelPlate(glass: Boolean, transparency: Float, modifier: Modifier = Modifier,
    contentPadding: Dp = 8.dp, content: @Composable ColumnScope.() -> Unit) {
    var childContact by remember { mutableStateOf(false) }
    Box(modifier) {
            val panelShape = RoundedCornerShape(24.dp)
            if (glass) {
                // The material must own the OUTER panel bounds. Do not attach haze to
                // Surface's content node: Surface adds its own clipped/shadow graphics layer,
                // which can expose an inset rectangular render-target boundary on device GPUs.
                // A transparent glass plate must not show the rectangular/inner part of
                // Android's elevation shadow. Draw that shadow outside the outline only.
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
                    Box(Modifier.condensedGlass(panelShape, transparency, adjustable = true, dragSuppressed = childContact)) {
                    CompositionLocalProvider(
                        androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                        com.afyzfur.afyzhub.ui.components.LocalGlassChildContact provides { childContact = it },
                        LocalDismissFloatingPanel provides LocalDismissFloatingPanel.current
                    ) {
                        Column(Modifier.fillMaxWidth().padding(vertical = contentPadding), content = content)
                    }
                    }
                }
            } else {
                Surface(shape = panelShape,
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 1f - transparency),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    shadowElevation = 8.dp) {
                    CompositionLocalProvider(LocalDismissFloatingPanel provides LocalDismissFloatingPanel.current) {
                        Column(Modifier.fillMaxWidth().padding(vertical = contentPadding), content = content)
                    }
                }
            }
    }
}

/** Shared sequencing: never launch a focusable window on the keyboard collapse frame. */
@Composable
internal fun InputPanelLaunchEffect(pending: String?, imeVisible: Boolean,
    hideKeyboard: () -> Unit, onReady: (String) -> Unit) {
    val hide by rememberUpdatedState(hideKeyboard)
    val ready by rememberUpdatedState(onReady)
    LaunchedEffect(pending, imeVisible) {
        val target = pending ?: return@LaunchedEffect
        if (imeVisible) hide()
        else {
            withFrameNanos { }
            ready(target)
        }
    }
}
