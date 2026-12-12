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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.afyzhub.chat.R
import com.afyzfur.afyzhub.ui.components.LocalGlassEnabled
import com.afyzfur.afyzhub.ui.components.condensedGlass
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens

/** Exactly two floating surfaces. The row/gap never paints a full-width app bar.
 * Sample wallpaper only: neither bubble becomes a source or samples its sibling.
 * The same component is used by the real chat and the non-interactive settings preview. */
@Composable
internal fun ChatBubbleTopBar(
    title: String?,
    modelLabel: String,
    transparent: Boolean,
    onOpenDrawer: () -> Unit,
    onReadTitle: () -> Unit,
    modifier: Modifier = Modifier,
    applyWindowInsets: Boolean = true,
    previewOnly: Boolean = false
) {
    val glass = LocalGlassEnabled.current
    val colors = MaterialTheme.colorScheme
    val primaryStyle = MaterialTheme.typography.titleMedium
    val secondaryStyle = MaterialTheme.typography.labelMedium
    val height = with(LocalDensity.current) {
        maxOf(56.dp, primaryStyle.lineHeight.toDp() + secondaryStyle.lineHeight.toDp() + 16.dp)
    }
    Row(
        modifier.fillMaxWidth()
            .then(if (applyWindowInsets) Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)) else Modifier)
            .testTag("chat-top-bubbles")
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        var drawerDragged by remember { mutableStateOf(false) }
        Box(
            Modifier.size(height).testTag("chat-drawer-bubble")
                .condensedGlass(AppShapeTokens.CircleButton,
                    transparency = if (transparent) 0.35f else 0f, sourceLimit = 1f,
                    interactionEnabled = !previewOnly, activateOnDrag = true, dragLimit = 8.dp,
                    onContactChange = { if (it) drawerDragged = false }, onDrag = { drawerDragged = true })
                .background(if (glass) Color.Transparent else colors.surfaceContainerHigh.copy(
                    alpha = if (transparent) 0.82f else 1f), AppShapeTokens.CircleButton)
                .clip(AppShapeTokens.CircleButton)
                .clickable(interactionSource = remember { MutableInteractionSource() },
                    indication = if (glass) null else ripple(), enabled = !previewOnly,
                    role = Role.Button) { if (!glass || !drawerDragged) onOpenDrawer() },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.ui_0bb4ba2d2e46),
                tint = colors.onSurface, modifier = Modifier.size(24.dp))
        }
        var titleDragged by remember { mutableStateOf(false) }
        Column(
            Modifier.weight(1f).height(height).testTag("chat-title-bubble")
                .condensedGlass(AppShapeTokens.Pill,
                    transparency = if (transparent) 0.35f else 0f, sourceLimit = 1f,
                    interactionEnabled = !previewOnly, activateOnDrag = true, dragLimit = 8.dp,
                    onContactChange = { if (it) titleDragged = false }, onDrag = { titleDragged = true })
                .background(if (glass) Color.Transparent else colors.surfaceContainerHigh.copy(
                    alpha = if (transparent) 0.82f else 1f), AppShapeTokens.Pill)
                .clip(AppShapeTokens.Pill)
                .clickable(interactionSource = remember { MutableInteractionSource() },
                    indication = if (glass) null else ripple(), enabled = !previewOnly && !title.isNullOrBlank(),
                    role = Role.Button) { if (!glass || !titleDragged) onReadTitle() }
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(title?.takeIf { it.isNotBlank() } ?: "AfyzHub",
                style = primaryStyle, fontWeight = FontWeight.SemiBold, color = colors.onSurface,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
                modifier = Modifier.testTag("chat-top-title").horizontalScroll(rememberScrollState()))
            Text(modelLabel, style = secondaryStyle, color = colors.onSurfaceVariant,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("chat-top-subtitle"))
        }
    }
}
