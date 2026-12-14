package com.afyzfur.afyzhub.ui.chat

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import com.afyzfur.afyzhub.ui.components.LocalGlassEnabled
import com.afyzfur.afyzhub.ui.components.LocalGlassState
import com.afyzfur.afyzhub.ui.components.glassControl
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import com.afyzfur.afyzhub.ui.components.IconThinking
import com.afyzhub.chat.R

internal val thinkingEffortSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThinkingEffortSheet(
    thinkingEnabled: Boolean,
    current: ThinkingEffort,
    thinkingGuidanceEnabled: Boolean,
    onThinkingEnabledChange: (Boolean) -> Unit,
    onEffortChange: (ThinkingEffort) -> Unit,
    onGuidanceEnabledChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var showEffortInfo by remember { mutableStateOf(false) }
    FloatingPanel(onDismiss = onDismiss, bottom = true, wide = true, tag = "thinking-sheet") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(IconThinking, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.size(12.dp))
                Text(stringResource(R.string.thinking_mode), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                ThinkingGlassSwitch(thinkingEnabled, onThinkingEnabledChange, "thinking-mode-switch")
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f))
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.thinking_effort), style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f))
                Text(if (thinkingEnabled) current.id.uppercase() else "OFF",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                var infoDragged by remember { mutableStateOf(false) }
                val glass = LocalGlassEnabled.current && LocalGlassState.current != null
                Box(Modifier.padding(start = 8.dp).size(36.dp)
                    .glassControl(AppShapeTokens.CircleButton, MaterialTheme.colorScheme.surfaceContainerHigh,
                        onContactChange = { if (it) infoDragged = false }, onDrag = { infoDragged = true }, quiet = true)
                    .testTag("thinking-info-button").clip(AppShapeTokens.CircleButton)
                    .clickable(interactionSource = remember { MutableInteractionSource() },
                        indication = if (glass) null else androidx.compose.material3.ripple(), role = Role.Button) {
                        if (!glass || !infoDragged) showEffortInfo = true
                    }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Info, contentDescription = stringResource(R.string.thinking_effort_info),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
            AnimatedThinkingEffortSelector(current, thinkingEnabled, onEffortChange = onEffortChange)
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f))
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.thinking_guidance), style = MaterialTheme.typography.titleSmall)
                }
                ThinkingGlassSwitch(thinkingGuidanceEnabled, onGuidanceEnabledChange, "thinking-guidance-switch")
            }
            Text("用提示词引导非原生思考模型",
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).testTag("thinking-guidance-summary"),
                maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("按当前 API 保存 · 仅展示实际返回的思考内容",
                modifier = Modifier.testTag("thinking-save-note"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f))
            Spacer(Modifier.height(8.dp))
        }
    }
    if (showEffortInfo) {
        AlertDialog(
            onDismissRequest = { showEffortInfo = false },
            title = { Text(stringResource(R.string.thinking_effort)) },
            text = { Text(stringResource(R.string.thinking_effort_info) + "\n\n思考开关按当前 API 配置保存。只有模型或中转实际返回可见思考时才显示思考块；部分模型仅内部推理，不公开过程。") },
            confirmButton = { TextButton(onClick = { showEffortInfo = false }) { Text(stringResource(android.R.string.ok)) } }
        )
    }
}

/** Keep switch semantics and old-style fallback; both thumb and track now share glass motion. */
@Composable
private fun ThinkingGlassSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, tag: String) {
    val glass = LocalGlassEnabled.current && LocalGlassState.current != null
    if (!glass) {
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(tag))
        return
    }
    var dragged by remember { mutableStateOf(false) }
    val thumbX by animateDpAsState(if (checked) 22.dp else 2.dp,
        spring(dampingRatio = 0.78f, stiffness = 520f), label = "thinking-switch-thumb")
    val colors = MaterialTheme.colorScheme
    val rail by androidx.compose.animation.animateColorAsState(
        if (checked) colors.primary.copy(alpha = 0.58f) else colors.onSurface.copy(alpha = 0.13f),
        animationSpec = androidx.compose.animation.core.tween(160), label = "thinking-switch-track")
    // 48dp touch target surrounds a restrained 46x26dp visual track.
    Box(Modifier.size(48.dp).testTag(tag)
        .toggleable(checked, interactionSource = remember { MutableInteractionSource() },
            indication = null, role = Role.Switch, onValueChange = { if (!dragged) onCheckedChange(it) }),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(46.dp, 26.dp)
            .glassControl(AppShapeTokens.Pill, MaterialTheme.colorScheme.surfaceContainerHigh,
                onContactChange = { if (it) dragged = false }, onDrag = { dragged = true },
                quiet = true, paintSurface = false)
            .testTag("$tag-track")
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(
                rail, rail.copy(alpha = rail.alpha * 0.78f))), AppShapeTokens.Pill)) {
            Box(Modifier.offset(x = thumbX, y = 2.dp).size(22.dp)
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White,
                    androidx.compose.ui.graphics.lerp(colors.primary, Color.White, 0.84f))), AppShapeTokens.CircleButton)
                .testTag("$tag-thumb"))
        }
    }
}
