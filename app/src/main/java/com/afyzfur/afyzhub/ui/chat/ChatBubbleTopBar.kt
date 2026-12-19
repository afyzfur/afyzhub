package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.afyzhub.chat.R
import com.afyzfur.afyzhub.ui.components.GlassFusionOverlay
import com.afyzfur.afyzhub.ui.components.GlassFusionState
import com.afyzfur.afyzhub.ui.components.LocalGlassEnabled
import com.afyzfur.afyzhub.ui.components.LocalGlassMotionSink
import com.afyzfur.afyzhub.ui.components.GlassPlate
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens

/** Exactly two floating surfaces. The row/gap never paints a full-width app bar.
 * Transparent bubbles sample wallpaper and the scrolling list, never the editor or sibling.
 * The same component is used by the real chat and the non-interactive settings preview. */
@Composable
internal fun ChatBubbleTopBar(
    title: String?,
    transparent: Boolean,
    onOpenDrawer: () -> Unit,
    onReadTitle: () -> Unit,
    modifier: Modifier = Modifier,
    applyWindowInsets: Boolean = true,
    previewOnly: Boolean = false,
    summary: String? = null,
    conversationId: Long? = null
) {
    val glass = LocalGlassEnabled.current
    val colors = MaterialTheme.colorScheme
    val backdropLimit = if (transparent) 2f else 1f
    val description = remember(summary) {
        summary?.takeIf { it.isNotBlank() }?.let { previewOf(it) }
            ?.takeUnless { it.isBlank() || it == THINKING_PREVIEW }
    }
    val titleStyle = if (description == null) MaterialTheme.typography.titleMedium
        else MaterialTheme.typography.titleSmall
    val summaryStyle = MaterialTheme.typography.bodySmall
    val height = with(LocalDensity.current) {
        val lines = titleStyle.lineHeight.toDp() + if (description == null) 16.dp
            else summaryStyle.lineHeight.toDp() + 12.dp
        maxOf(48.dp, lines)
    }
    // Fusion state lives here; both plates write their bounds and displacement into it.
    val fusionState = remember { GlassFusionState() }
    Box(
        modifier
            .fillMaxWidth()
            .then(if (applyWindowInsets) Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)) else Modifier)
    ) {
        Row(
            Modifier.fillMaxWidth()
                .testTag("chat-top-bubbles")
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            var drawerDragged by remember { mutableStateOf(false) }
            // Wire this plate's motion into fusion state.left; never touches layout or Haze.
            CompositionLocalProvider(LocalGlassMotionSink provides { off: Offset ->
                fusionState.leftMotion = off }) {
                GlassPlate(
                    shape = AppShapeTokens.CircleButton, transparency = if (transparent) 0.49f else 0f,
                    modifier = Modifier.size(height)
                        .testTag("chat-drawer-bubble")
                        .onGloballyPositioned { fusionState.leftBounds = it.boundsInRoot() },
                    compactTop = true, sourceLimit = backdropLimit, interactionEnabled = !previewOnly,
                    dragLimit = 8.dp,
                    onContactChange = { if (it) drawerDragged = false }, onDrag = { drawerDragged = true },
                    action = Modifier
                        .then(if (glass) Modifier else Modifier.clip(AppShapeTokens.CircleButton)
                            .background(colors.surfaceContainerHigh.copy(alpha = if (transparent) 0.82f else 1f)))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = if (glass) null else ripple(),
                            enabled = !previewOnly,
                            role = Role.Button
                        ) { if (!glass || !drawerDragged) onOpenDrawer() }
                ) {
                    Icon(
                        Icons.Default.Menu,
                        contentDescription = stringResource(R.string.ui_0bb4ba2d2e46),
                        tint = colors.onSurface,
                        modifier = Modifier.align(Alignment.Center).size(22.dp)
                    )
                }
            }
            var titleDragged by remember { mutableStateOf(false) }
            CompositionLocalProvider(LocalGlassMotionSink provides { off: Offset ->
                fusionState.rightMotion = off }) {
                GlassPlate(
                    shape = AppShapeTokens.Pill, transparency = if (transparent) 0.49f else 0f,
                    modifier = Modifier.weight(1f).height(height)
                        .testTag("chat-title-bubble")
                        .onGloballyPositioned { fusionState.rightBounds = it.boundsInRoot() },
                    compactTop = true, sourceLimit = backdropLimit, interactionEnabled = !previewOnly,
                    dragLimit = 8.dp,
                    onContactChange = { if (it) titleDragged = false }, onDrag = { titleDragged = true },
                    action = Modifier
                        .then(if (glass) Modifier else Modifier.clip(AppShapeTokens.Pill)
                            .background(colors.surfaceContainerHigh.copy(alpha = if (transparent) 0.82f else 1f)))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = if (glass) null else ripple(),
                            enabled = !previewOnly && (!title.isNullOrBlank() || description != null),
                            role = Role.Button
                        ) { if (!glass || !titleDragged) onReadTitle() }
                ) {
                    // Each line has its own scroll viewport. Keep the entire plate stable
                    // when asynchronous metadata arrives or the active conversation changes.
                    Column(
                        Modifier.fillMaxSize().clip(AppShapeTokens.Pill).padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        key(conversationId, title) {
                            Text(
                                title?.takeIf { it.isNotBlank() } ?: "AfyzHub",
                                style = titleStyle, fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                                maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
                                modifier = Modifier.testTag("chat-top-title")
                                    .horizontalScroll(rememberScrollState())
                            )
                        }
                        if (description != null) {
                            key(conversationId, description) {
                                Text(
                                    description, style = summaryStyle,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
                                    modifier = Modifier.testTag("chat-top-summary")
                                        .horizontalScroll(rememberScrollState())
                                )
                            }
                        }
                    }
                }
            }
        }
        // Bridge rendered on top of both plates but below finger events. Its own Haze bounds
        // are fixed at layout time and never change, so it cannot invalidate peer materials.
        if (glass) GlassFusionOverlay(
            state = fusionState,
            shape = AppShapeTokens.CircleButton,
            transparency = if (transparent) 0.49f else 0f,
            sourceLimit = backdropLimit
        )
    }
}
