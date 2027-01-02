package com.afyzfur.afyzhub.ui.chat

import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens
import com.afyzfur.afyzhub.ui.components.GlassPlate
import com.afyzfur.afyzhub.ui.components.LocalGlassEnabled
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

val LocalPanelAppearance = androidx.compose.runtime.compositionLocalOf { com.afyzfur.afyzhub.data.settings.ChatAppearance() }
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
        val y = if (below <= maxY) below else touch.y.toInt() - popupContentSize.height - gap
        return IntOffset(x.coerceIn(margin, maxX), y.coerceIn(margin, maxY))
    }
}

/** Start the fade in the popup's own composition, after its window is placed.
 * The frame clock follows the system duration scale and the selected motion speed.
 */
@Composable
fun FloatingPanel(onDismiss: () -> Unit, bottom: Boolean = false, wide: Boolean = false,
    tag: String = "floating-panel", contentPadding: Dp = 8.dp, content: @Composable ColumnScope.() -> Unit) {
    val touch = LocalFloatingPress.current.let { current -> remember { current } }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val margin = with(density) { 24.dp.roundToPx() }
    val gap = with(density) { 12.dp.roundToPx() }
    val messageMenu = tag == "message-action-popup"
    val safeBottom = WindowInsets.navigationBars.getBottom(density)
    val provider = remember(touch, margin, gap, bottom, safeBottom) {
        FloatingPanelPosition(touch, margin, gap, bottom, safeBottom)
    }
    var closing by remember { mutableStateOf(false) }
    val dismiss: () -> Unit = { closing = true }
    val latestDismiss by rememberUpdatedState(onDismiss)
    val glass = bottom && LocalGlassEnabled.current
    val appearance = LocalPanelAppearance.current
    val selector = tag == "model-picker-popup" || tag == "thinking-sheet"
    val panelWidth = if (selector) config.screenWidthDp.dp - 24.dp else config.screenWidthDp.dp - 48.dp
    val transparency = when (tag) {
        "model-picker-popup" -> appearance.modelPanelSeeThrough
        "thinking-sheet" -> appearance.thinkingPanelSeeThrough
        else -> 0.35f
    }
    val progress = remember { mutableFloatStateOf(0f) }
    // The explicit frame clock keeps panel and scrim in lockstep. Compose-driven
    // transitions already apply the system duration scale themselves.
    val enterMs = com.afyzfur.afyzhub.ui.motionMillis(240)
    val exitMs = com.afyzfur.afyzhub.ui.motionMillis(180)
    GlassPanelWindow(provider, dismiss, glass, bottom, progress, if(messageMenu) touch else null) {
        var placed by remember { mutableStateOf(false) }
        var opacity by progress
        var navigating by remember { mutableStateOf(false) }
        // While the IME is open the default activity callback runs *after* the
        // keyboard. Give this transient overlay first refusal on system back.
        if (messageMenu && android.os.Build.VERSION.SDK_INT >= 34 && !closing) {
            PopupBack(progress, dismiss, overlay = true)
        }
        if(bottom || messageMenu) androidx.activity.compose.PredictiveBackHandler(enabled = !closing) { events ->
            val start=opacity
            navigating=true
            try {
                events.collect { if(exitMs>0) opacity=start*(1f-it.progress.coerceIn(0f,1f)) }
                dismiss()
            } finally { navigating=false }
        }
        LaunchedEffect(placed, closing, navigating) {
            if (!placed || navigating) return@LaunchedEffect
            val exiting = closing
            val from = opacity
            val target = if (exiting) 0f else 1f
            // Leave one placed, transparent frame before the first visible change.
            val started = withFrameNanos { it }
            val distance = kotlin.math.abs(target - from)
            val scale = coroutineContext[androidx.compose.ui.MotionDurationScale]?.scaleFactor ?: 1f
            val millis = ((if (closing) exitMs else enterMs) * scale).toInt()
            if (millis == 0 || distance < .001f) {
                opacity = target
                if (exiting) latestDismiss()
                return@LaunchedEffect
            }
            val duration = (millis * distance).toLong().coerceAtLeast(32L) * 1_000_000L
            do {
                val fraction = withFrameNanos { ((it - started).toFloat() / duration).coerceIn(0f, 1f) }
                // A new close request can arrive before effect cancellation is dispatched.
                if (closing != exiting || navigating) return@LaunchedEffect
                val eased = fraction * fraction * (3f - 2f * fraction)
                opacity = from + (target - from) * eased
            } while (fraction < 1f)
            if (exiting) latestDismiss()
        }
        Box(Modifier
            .width(if (wide) panelWidth.coerceAtMost(440.dp) else 268.dp.coerceAtMost(panelWidth))
            .heightIn(max = (config.screenHeightDp.dp - 128.dp).coerceAtLeast(180.dp))
            .onGloballyPositioned { placed = true }
            .testTag(tag)
            .semantics { this[PanelOpacity] = opacity }
            .graphicsLayer {
                alpha = opacity
                if (glass) {
                    scaleX = 0.985f + 0.015f * opacity
                    scaleY = scaleX
                    translationY = with(density) { 10.dp.toPx() } * (1f - opacity)
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                }
            }) {
            CompositionLocalProvider(LocalDismissFloatingPanel provides dismiss) {
                FloatingPanelPlate(glass, if (bottom) transparency else 0f, contentPadding = contentPadding,
                    selector = selector, content = content)
            }
        }
    }
}

/** Keep animation inside the window composition; background and plate share its progress. */
@Composable
private fun GlassPanelWindow(provider: PopupPositionProvider, dismiss: () -> Unit,
    glass: Boolean, bottom: Boolean, progress: MutableFloatState, messageTouch: Offset?, content: @Composable () -> Unit) {
    // A focusable Popup transfers window focus away from the editor. Keep message
    // actions in the activity window and measure against its live IME-safe area.
    if (messageTouch != null) {
        var origin by remember { mutableStateOf(Offset.Zero) }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.matchParentSize().pointerInput(Unit) {
                detectTapGestures { dismiss() }
            })
            androidx.compose.ui.layout.Layout(content=content,modifier=Modifier.fillMaxSize()
                .systemBarsPadding().imePadding().onGloballyPositioned { origin=it.positionOnScreen() }) { children,c ->
                val margin=minOf(16.dp.roundToPx(),c.maxHeight/6,c.maxWidth/6)
                val panel=children.single().measure(c.copy(minWidth=0,minHeight=0,
                    maxWidth=c.maxWidth-2*margin,maxHeight=c.maxHeight-2*margin))
                layout(c.maxWidth,c.maxHeight) {
                    val point=if(messageTouch.isSpecified) messageTouch-origin else Offset.Unspecified
                    val pos=FloatingPanelPosition(point,margin,10.dp.roundToPx(),false).calculatePosition(
                        IntRect.Zero,IntSize(c.maxWidth,c.maxHeight),layoutDirection,IntSize(panel.width,panel.height))
                    panel.place(pos.x,pos.y)
                }
            }
        }
        return
    }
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
            properties = PopupProperties(focusable = true, dismissOnBackPress = android.os.Build.VERSION.SDK_INT < 34, dismissOnClickOutside = true)) {
            if (android.os.Build.VERSION.SDK_INT >= 34) PopupBack(progress, dismiss)
            content()
        }
    }
}

/** Only protect exposed glyphs on images, never change a chosen ink or backing opacity. */
@Composable
internal fun wallpaperShadow(ink: Color, exposure: Float): Shadow {
    if (exposure <= 0f || !LocalPanelAppearance.current.hasBackgroundImage) return Shadow.None
    val opposite = if (ink.luminance() > .45f) Color.Black else Color.White
    return Shadow(opposite.copy(alpha = .66f * exposure.coerceAtMost(1f)), Offset.Zero,
        with(LocalDensity.current) { 1.6.dp.toPx().coerceAtLeast(1f) })
}

/** On busy backgrounds separate the glyphs from the wallpaper without tinting the plate. */
@Composable
internal fun chatTextShadow(transmission: Float): Shadow {
    if (transmission <= 0f) return Shadow.None
    val contrast = if (MaterialTheme.colorScheme.onSurface.luminance() > 0.5f) Color.Black else Color.White
    return Shadow(
        color = contrast.copy(alpha = 0.32f + 0.68f * transmission.coerceIn(0f, 1f)),
        offset = Offset.Zero, blurRadius = with(LocalDensity.current) { 1.dp.toPx() }
    )
}

@Composable
internal fun ChatSelectorHeader(icon: ImageVector?, title: String, shadow: Shadow, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
        }
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(shadow = shadow),
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        trailing()
    }
}

/** Shared plate used by live settings preview and real floating windows. */
@Composable
internal fun FloatingPanelPlate(glass: Boolean, transparency: Float, modifier: Modifier = Modifier,
    contentPadding: Dp = 8.dp, selector: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var childContact by remember { mutableStateOf(false) }
    val shape = if (selector) AppShapeTokens.FloatingInputContainer else AppShapeTokens.ActionPanel
    val colors = MaterialTheme.colorScheme
    val useGlass = glass && com.afyzfur.afyzhub.ui.components.LocalGlassState.current != null
    if (!selector && !useGlass) {
        Box(modifier) {
            Surface(shape = shape, color = colors.surfaceContainerHigh.copy(alpha = 1f - transparency),
                shadowElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().padding(vertical = contentPadding), content = content)
            }
        }
        return
    }
    val body: @Composable () -> Unit = {
        CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides colors.onSurface,
            com.afyzfur.afyzhub.ui.components.LocalGlassChildContact provides { childContact = it }
        ) {
            Column(Modifier.fillMaxWidth().clip(shape).padding(vertical = contentPadding), content = content)
        }
    }
    Box(modifier) {
        if (useGlass) {
            // Like the top bubbles, sample wallpaper and messages, not the editor at z=2.
            // A source limit also selects the input plate's tint, blur, rim and spring.
            GlassPlate(shape, transparency, sourceLimit = if (selector) 2f else null,
                dragLimit = if (selector) 8.dp else 10.dp, dragSuppressed = childContact) { body() }
        } else {
            Surface(shape = shape, color = colors.surfaceContainerHigh.copy(alpha = 1f - transparency), content = body)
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

/** A focusable Popup owns a separate window, not the activity's back dispatcher. */
@androidx.annotation.RequiresApi(34)
@Composable
private fun PopupBack(progress: MutableFloatState, dismiss:()->Unit, overlay:Boolean=false) {
    val view=androidx.compose.ui.platform.LocalView.current
    val latest by rememberUpdatedState(dismiss)
    val ms=com.afyzfur.afyzhub.ui.motionMillis(145)
    val scope=rememberCoroutineScope()
    DisposableEffect(view,ms) {
        val dispatcher=view.findOnBackInvokedDispatcher()
        var restore:kotlinx.coroutines.Job?=null
        val callback=object:android.window.OnBackAnimationCallback {
            override fun onBackStarted(backEvent:android.window.BackEvent) { restore?.cancel() }
            override fun onBackProgressed(backEvent:android.window.BackEvent) {
                if(ms>0) progress.floatValue=1f-backEvent.progress.coerceIn(0f,1f)
            }
            override fun onBackCancelled() {
                restore=scope.launch {
                    androidx.compose.animation.core.animate(progress.floatValue,1f,animationSpec=androidx.compose.animation.core.tween(ms)) { value,_ -> progress.floatValue=value }
                }
            }
            override fun onBackInvoked() { restore?.cancel(); latest() }
        }
        val priority=if(overlay) android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY
            else android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT
        dispatcher?.registerOnBackInvokedCallback(priority,callback)
        onDispose { restore?.cancel(); dispatcher?.unregisterOnBackInvokedCallback(callback) }
    }
}
