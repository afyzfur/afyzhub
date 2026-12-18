package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.afyzfur.afyzhub.ui.components.LocalGlassEnabled
import com.afyzfur.afyzhub.ui.components.LocalGlassState
import com.afyzfur.afyzhub.ui.components.glassControl
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive

// 5dp shell inset + 17dp inner end radius: fill reaches both ends with the same margin.
internal val effortEndpointInset = 22.dp

/** One coordinate system owns label centres, ticks, pointer mapping and thumb. */
@Composable
internal fun AnimatedThinkingEffortSelector(
    current: ThinkingEffort,
    enabled: Boolean,
    feedbackEnabled: Boolean = true,
    onEffortChange: (ThinkingEffort) -> Unit
) {
    val glass = LocalGlassEnabled.current && LocalGlassState.current != null
    val view = LocalView.current
    val state = remember { ThinkingEffortControlState(current) }
    val onChange by rememberUpdatedState(onEffortChange)
    val canTick by rememberUpdatedState(feedbackEnabled)
    val grip = androidx.compose.animation.core.animateFloatAsState(
        if (enabled && state.followingDrag) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 620f), label = "effort-grip")
    val trackContact = androidx.compose.animation.core.animateFloatAsState(
        if (enabled && state.followingDrag) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 520f), label = "effort-track-contact")
    val displayed = remember { mutableFloatStateOf(current.ordinal.toFloat()) }
    // One frame loop owns motion. Retargeting a drag never cancels/restarts a coroutine.
    LaunchedEffect(state) {
        while (currentCoroutineContext().isActive) {
            snapshotFlow { state.target }.first { abs(it - displayed.floatValue) > 0.001f }
            var startedAt = 0L
            var clickStart = displayed.floatValue
            var clickTarget = state.target
            var duration = (abs(clickTarget - clickStart) * 0.05f).coerceIn(0.04f, 0.12f)
            var wasDragging = state.followingDrag
            while (currentCoroutineContext().isActive) {
                val now = withFrameNanos { it }
                if (startedAt == 0L) startedAt = now - frameIntervalNanos(view)
                var elapsed = (now - startedAt) / 1_000_000_000f
                val target = state.target
                val dragging = state.followingDrag
                if (dragging) {
                    // Pointer events own drag rendering; no spring or extra frame of pursuit.
                    displayed.floatValue = target
                } else {
                    if (wasDragging || target != clickTarget) {
                        clickStart = displayed.floatValue
                        clickTarget = target
                        startedAt = now
                        elapsed = 0f
                        duration = (abs(target - clickStart) * 0.05f).coerceIn(0.04f, 0.12f)
                    }
                    val fraction = (elapsed / duration).coerceIn(0f, 1f)
                    // Only the thumb silhouette springs; the centre travels at a constant speed.
                    displayed.floatValue = clickStart + (target - clickStart) * fraction
                }
                wasDragging = dragging
                if (dragging ||
                    (!dragging && elapsed >= duration)) {
                    displayed.floatValue = target
                    break
                }
            }
        }
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val primary = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.surfaceContainerHighest
    val outline = MaterialTheme.colorScheme.outlineVariant
    val thumb = lerp(primary, Color.White, 0.9f)
    val dot = MaterialTheme.colorScheme.onSurfaceVariant
    val onFill = MaterialTheme.colorScheme.onPrimary
    val neutral = MaterialTheme.colorScheme.onSurface
    val lightThumb = lerp(MaterialTheme.colorScheme.surfaceContainerLowest, Color.White, 0.9f)
    val alpha = if (enabled) 1f else 0.38f
    LaunchedEffect(current) { state.acceptExternal(current) }
    LaunchedEffect(enabled) { if (!enabled) state.cancel() }

    fun choose(value: Float, tick: Boolean = true) {
        state.choose(value)?.let {
            if (tick && canTick) view.selectionTick()
            onChange(it)
        }
    }

    val highlighted = if (state.followingDrag) ThinkingEffort.entries[state.target.roundToInt().coerceIn(0, 4)]
        else state.selected
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().testTag("effort-glass-track").then(if (glass) Modifier.glassControl(AppShapeTokens.Pill, inactive, enabled, dragLimit = 4.dp, horizontalDrag = false, paintSurface = false) else Modifier)) {
            Canvas(
                Modifier.fillMaxWidth().height(60.dp).testTag("effort-track")
                    .semantics {
                        contentDescription = "Thinking effort"
                        progressBarRangeInfo = ProgressBarRangeInfo(displayed.floatValue, 0f..4f, 3)
                        if (!enabled) disabled()
                        setProgress { value ->
                            if (enabled) choose(value)
                            enabled
                        }
                    }
                    .pointerInput(enabled, rtl) {
                        if (enabled) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val start = effortEndpointInset.toPx()
                                val length = (size.width - 2f * start).coerceAtLeast(1f)
                                fun valueAt(x: Float): Float {
                                    val logicalX = if (rtl) size.width - x else x
                                    return ((logicalX - start) / length * 4f).coerceIn(0f, 4f)
                                }
                                down.consume()
                                var latest = valueAt(down.position.x)
                                var detent = latest.roundToInt()
                                state.aim(detent.toFloat())
                                var dragged = false
                                var released = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || change.isConsumed) break
                                    latest = valueAt(change.position.x)
                                    change.consume()
                                    if (!change.pressed) {
                                        released = true
                                        break
                                    }
                                    if (!dragged && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                        dragged = true
                                    }
                                    if (dragged) {
                                        // A small dead band prevents rapid repeated ticks
                                        // when a fingertip rests on the half-step boundary.
                                        if (abs(latest - detent) > 0.56f) {
                                            detent = latest.roundToInt()
                                            if (canTick) view.selectionTick()
                                        }
                                        state.preview(latest)
                                        displayed.floatValue = latest
                                    }
                                }
                                if (released) choose(latest, tick = !dragged || latest.roundToInt() != detent) else state.cancel()
                            }
                        }
                    }
            ) {
                val start = effortEndpointInset.toPx()
                val length = (size.width - 2f * start).coerceAtLeast(1f)
                val y = size.height / 2
                fun x(value: Float): Float {
                    val logical = start + length * value / 4f
                    return if (rtl) size.width - logical else logical
                }
                val centre = x(displayed.floatValue)
                if (glass) {
                    // One rail, no second enclosing capsule. Draw both sections
                    // to the same centre so there is never a gap under the thumb.
                    val pressure = grip.value.coerceIn(0f, 1f)
                    val height = (18f + pressure * 2f).dp.toPx()
                    val cap = height / 2f
                    val left = minOf(x(0f), x(4f))
                    val railWidth = abs(x(4f) - x(0f)) + height
                    if (glass) {
                        val progress = trackContact.value
                        val railGlow = Brush.horizontalGradient(listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.16f * progress),
                            Color.White.copy(alpha = 0.30f * progress),
                            Color.White.copy(alpha = 0.16f * progress),
                            Color.Transparent))
                        drawRoundRect(railGlow, Offset(left - cap, y - height * 1.45f),
                            Size(railWidth, height * 2.9f), CornerRadius(height * 1.45f))
                    }
                    drawRoundRect(neutral.copy(alpha = 0.16f * alpha), Offset(left - cap, y - cap),
                        Size(railWidth, height), CornerRadius(cap))
                    drawRoundRect(primary.copy(alpha = 0.84f * alpha),
                        Offset(minOf(x(0f), centre) - cap, y - cap),
                        Size(abs(centre - x(0f)) + height, height), CornerRadius(cap))
                    repeat(5) { index ->
                        val covered = index <= displayed.floatValue
                        val tick = if (covered) onFill else neutral
                        drawCircle(tick.copy(alpha = alpha * if (covered) 0.66f else 0.38f),
                            2.dp.toPx(), Offset(x(index.toFloat()), y))
                    }
                    if (pressure > 0.001f) {
                        val halo = 52.dp.toPx()
                        drawRoundRect(Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.18f * pressure * alpha), Color.Transparent),
                            center = Offset(centre, y), radius = halo),
                            Offset(left - cap, y - cap), Size(railWidth, height), CornerRadius(cap))
                    }
                    val rx = (16f + 1.5f * pressure).dp.toPx()
                    val ry = (16f + pressure).dp.toPx()
                    val origin = Offset(centre - rx, y - ry)
                    val extent = Size(rx * 2f, ry * 2f)
                    val round = CornerRadius(ry)
                    drawRoundRect(Color.Black.copy(alpha = 0.12f * alpha), origin + Offset(0f, 1.5.dp.toPx()), extent, round)
                    drawRoundRect(Brush.verticalGradient(listOf(lerp(lightThumb, Color.White, 0.35f), lerp(primary, lightThumb, 0.88f)),
                        startY = y - ry, endY = y + ry), origin, extent, round, alpha = alpha)
                    drawRoundRect(primary.copy(alpha = 0.32f * alpha), origin, extent, round,
                        style = Stroke(0.8.dp.toPx()))
                } else {
                    val height = 44.dp.toPx()
                    val top = y - height / 2f
                    val inset = 5.dp.toPx()
                    val innerHeight = height - 2f * inset
                    val radius = minOf(innerHeight / 2f, start - inset)
                    drawRoundRect(inactive.copy(alpha = alpha), Offset(0f, top), Size(size.width, height), CornerRadius(height / 2f))
                    drawRoundRect(outline.copy(alpha = 0.5f * alpha), Offset(0.5.dp.toPx(), top + 0.5.dp.toPx()),
                        Size(size.width - 1.dp.toPx(), height - 1.dp.toPx()), CornerRadius(height / 2f), style = Stroke(1.dp.toPx()))
                    val fillLeft = if (rtl) centre - radius else inset
                    val fillRight = if (rtl) size.width - inset else centre + radius
                    drawRoundRect(primary.copy(alpha = alpha), Offset(fillLeft, top + inset),
                        Size((fillRight - fillLeft).coerceAtLeast(innerHeight), innerHeight), CornerRadius(radius))
                    repeat(5) { index ->
                        val covered = index <= displayed.floatValue
                        val tick = if (covered) onFill else dot
                        drawCircle(tick.copy(alpha = (if (covered) 0.5f else 0.38f) * alpha), 3.dp.toPx(), Offset(x(index.toFloat()), y))
                    }
                    val knob = 12.5.dp.toPx()
                    drawCircle(Color.Black.copy(alpha = 0.08f * alpha), knob, Offset(centre, y + 1.dp.toPx()))
                    drawCircle(thumb.copy(alpha = alpha), knob, Offset(centre, y))
                    drawCircle(outline.copy(alpha = 0.2f * alpha), knob, Offset(centre, y), style = Stroke(0.5.dp.toPx()))
                }
            }
        }
        // Compact clearance covers the reduced 4dp track/label travel and spring overshoot.
        if (glass) Spacer(Modifier.height(10.dp))
            Layout(modifier = Modifier.fillMaxWidth(), content = {
                ThinkingEffort.entries.forEach { effort ->

                        var dragged by remember { mutableStateOf(false) }
                        val interaction = remember { MutableInteractionSource() }
                        Box(
                            Modifier.height(40.dp).testTag("effort-${effort.id}")
                                .then(if (glass) Modifier.glassControl(AppShapeTokens.Pill,
                                    if (highlighted == effort) MaterialTheme.colorScheme.primaryContainer else inactive,
                                    enabled, { if (it) dragged = false }, { dragged = true }, dragLimit = 4.dp, quiet = true, selected = highlighted == effort) else Modifier)
                                .clip(AppShapeTokens.Pill)
                                                                .clickable(
                                    interactionSource = interaction,
                                    indication = if (glass) null else ripple(bounded = true),
                                    enabled = enabled,
                                    role = Role.RadioButton
                                ) { if (!dragged) choose(effort.ordinal.toFloat()) }
                                .semantics { selected = highlighted == effort },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                effort.id.uppercase(),
                                modifier = Modifier.testTag("effort-${effort.id}-content"),
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (highlighted == effort) FontWeight.Bold else FontWeight.Medium,
                                color = if (highlighted == effort && enabled) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 0.78f else 0.38f)
                            )

                        }
                }
            }) { measurables, constraints ->
                val start = effortEndpointInset.toPx()
                val step = (constraints.maxWidth - 2f * start) / 4f
                val labels = measurables.mapIndexed { index, measurable ->
                    val width = if (index == 0 || index == 4) (2f * start).toInt()
                        else (step - 6.dp.toPx()).toInt()
                    measurable.measure(Constraints.fixedWidth(width.coerceAtLeast(1)))
                }
                layout(constraints.maxWidth, labels.maxOf { it.height }) {
                    labels.forEachIndexed { index, label ->
                        val centre = (start + step * index).toInt()
                        label.placeRelative(centre - label.width / 2, 0)
                    }
                }
            }
    }
}

/** Read when motion starts: battery saver can switch the display between 120Hz and 60Hz at runtime. */
private fun frameIntervalNanos(view: android.view.View): Long {
    val rate = view.display?.refreshRate?.takeIf { it >= 1f } ?: 60f
    return (1_000_000_000f / rate).toLong()
}
