package com.afyzfur.afyzhub.ui.chat

import com.afyzfur.afyzhub.ui.theme.*
import androidx.compose.ui.unit.sp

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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.afyzhub.chat.R
import com.afyzfur.afyzhub.ui.components.GlassPlate
import com.afyzfur.afyzhub.ui.components.LocalGlassEnabled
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
    val look = LocalLook.current
    val see = if(transparent) look.fraction("topSee") else 0f
    val cover = if(transparent) .82f * (1f-see)/.51f else 1f
    val description = remember(summary,look.on("summary")) {
        summary?.takeIf { look.on("summary") && it.isNotBlank() }?.let { previewOf(it) }
            ?.takeUnless { it.isBlank() || it == THINKING_PREVIEW }
    }
    val titleBase = if (description == null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall
    val titleSize = look.n("titleSize")
    val titleStyle = if (titleSize==0) titleBase else titleBase.copy(fontSize=titleSize.coerceAtLeast(10).sp,lineHeight=(titleSize.coerceAtLeast(10)+6).sp)
    val summaryStyle = MaterialTheme.typography.bodySmall.copy(fontSize=look.n("summarySize").sp,lineHeight=(look.n("summarySize")+7).sp)
    val titleInk = look.ink("titleInk", colors.onSurface)
    val summaryInk = look.ink("summaryInk", colors.onSurfaceVariant)
    val exposure = ((see - .5f) * 2f).coerceAtLeast(0f)
    val gap = look.n("titleGap").dp
    val height = with(LocalDensity.current) {
        val lines = titleStyle.lineHeight.toDp() + if (description == null) 16.dp
            else summaryStyle.lineHeight.toDp() + 12.dp + gap
        maxOf(look.n("topSize").dp, lines)
    }
    Box(
        modifier.fillMaxWidth()
            .then(if (applyWindowInsets) Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)) else Modifier)
    ) {
        Row(
            Modifier.fillMaxWidth()
                .testTag("chat-top-bubbles")
                .padding(horizontal = look.n("topX").dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(look.n("topGap").dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        var drawerDragged by remember { mutableStateOf(false) }
        GlassPlate(
            shape = AppShapeTokens.CircleButton, transparency = see,
            modifier = Modifier.size(height).testTag("chat-drawer-bubble"),
            compactTop = true, sourceLimit = backdropLimit, interactionEnabled = !previewOnly, dragLimit = 8.dp,
            onContactChange = { if (it) drawerDragged = false }, onDrag = { drawerDragged = true },
            action = Modifier.then(if (glass) Modifier else Modifier.clip(AppShapeTokens.CircleButton)
                .background(colors.surfaceContainerHigh.copy(alpha = cover.coerceAtMost(1f))))
                .clickable(interactionSource = remember { MutableInteractionSource() },
                    indication = if (glass) null else ripple(), enabled = !previewOnly,
                    role = Role.Button) { if (!glass || !drawerDragged) onOpenDrawer() }
        ) {
            Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.ui_0bb4ba2d2e46),
                tint = colors.onSurface, modifier = Modifier.align(Alignment.Center).size(22.dp))
        }
        var titleDragged by remember { mutableStateOf(false) }
        GlassPlate(
            shape = AppShapeTokens.Pill, transparency = see,
            modifier = Modifier.weight(1f).height(height).testTag("chat-title-bubble"),
            compactTop = true, sourceLimit = backdropLimit, interactionEnabled = !previewOnly, dragLimit = 8.dp,
            onContactChange = { if (it) titleDragged = false }, onDrag = { titleDragged = true },
            action = Modifier.then(if (glass) Modifier else Modifier.clip(AppShapeTokens.Pill)
                .background(colors.surfaceContainerHigh.copy(alpha = cover.coerceAtMost(1f))))
                .clickable(interactionSource = remember { MutableInteractionSource() },
                    indication = if (glass) null else ripple(), enabled = !previewOnly && (!title.isNullOrBlank() || description != null),
                    role = Role.Button) { if (!glass || !titleDragged) onReadTitle() }
        ) {
            // Each line has its own scroll viewport. Keep the entire plate stable
            // when asynchronous metadata arrives or the active conversation changes.
            Column(Modifier.fillMaxSize().clip(AppShapeTokens.Pill).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally) {
                key(conversationId, title) {
                    Text(title?.takeIf { it.isNotBlank() } ?: "AfyzHub",
                        style = titleStyle.copy(shadow=wallpaperShadow(titleInk,exposure)), fontWeight = FontWeight.SemiBold, color = titleInk,
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
                        modifier = Modifier.testTag("chat-top-title").horizontalScroll(rememberScrollState()))
                }
                if (description != null) {
                    androidx.compose.foundation.layout.Spacer(Modifier.height(gap))
                    key(conversationId, description) {
                        Text(description, style = summaryStyle.copy(shadow=wallpaperShadow(summaryInk,exposure)), color = summaryInk,
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
                            modifier = Modifier.testTag("chat-top-summary").horizontalScroll(rememberScrollState()))
                    }
                }
            }
        }
    }
    }
}
