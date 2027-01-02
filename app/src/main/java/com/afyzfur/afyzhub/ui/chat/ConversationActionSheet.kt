package com.afyzfur.afyzhub.ui.chat

import androidx.compose.material.icons.filled.Palette

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.domain.model.ConversationItem
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens

/**
 * 会话长按后的操作表。
 *
 * 长按触点旁显示圆角悬浮操作面板；屏幕边缘会自动避让。
 *
 * 重命名、改简介、移动分组这三项需要输入，各自弹自己的对话框而不是
 * 在表里内联编辑——表的高度会随键盘变化，内联输入会让布局跳动。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationActionSheet(
    conversation: ConversationItem,
    /** 已存在的分组名，供移动时直接选 */
    existingGroups: List<String>,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleStar: () -> Unit,
    onRename: (String) -> Unit,
    onUpdateNote: (String) -> Unit,
    onMoveToGroup: (String) -> Unit,
    onDelete: () -> Unit,
    onRegenerateMetadata: () -> Unit = {},
    summarizing: Boolean = false
) {
    var dialog by remember { mutableStateOf<ActionDialog?>(null) }

    val openLook = com.afyzfur.afyzhub.ui.settings.LocalOpenLook.current
    if (dialog == null) FloatingPanel(onDismiss = onDismiss, tag = "conversation-action-popup", contentPadding = 0.dp) {
        Column(
            modifier = Modifier
                // 内容仍可能超出可用高度（小屏、大字体），留一条滚动通道
                .verticalScroll(rememberScrollState())

        ) {
            // 标题行显示会话名，确认操作对象——长按容易按错行
            Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                Text(
                    text = conversation.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
                if (conversation.group.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.conversation_group, conversation.group),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(Modifier.testTag("conversation-header-divider"))
            if (openLook != null) ActionRow(icon=Icons.Default.Palette,title="设置此会话外观",onClick={ onDismiss(); openLook(conversation.id) })

            ActionRow(
                icon = Icons.Default.KeyboardArrowUp,
                title = if (conversation.pinned) com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_cfb5cd4d38d3) else com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_ad726aef01fb),
                onClick = {
                    onTogglePin()
                    onDismiss()
                }
            )
            ActionRow(
                icon = Icons.Default.Star,
                title = if (conversation.starred) com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_b1ceacc57301) else com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_2d69581fa470),
                onClick = {
                    onToggleStar()
                    onDismiss()
                }
            )
            ActionRow(
                icon = Icons.Default.Edit,
                title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_1cd80fd7a8b3),
                onClick = { dialog = ActionDialog.Rename }
            )
            ActionRow(
                icon = Icons.Default.Create,
                title = if (conversation.note.isNullOrBlank()) com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_e9b1f1d755df) else com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_1020e9a63924),
                onClick = { dialog = ActionDialog.Note }
            )
            ActionRow(
                icon = Icons.Default.AutoAwesome,
                title = if (summarizing) "正在重新总结…" else "重新自动总结标题和简介",
                onClick = { if (!summarizing) dialog = ActionDialog.Summarize }
            )
            ActionRow(
                icon = Icons.Default.List,
                title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_fe238ad8bfec),
                onClick = { dialog = ActionDialog.Group }
            )

            HorizontalDivider()

            ActionRow(
                icon = Icons.Default.Delete,
                title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_3559dc2da370),
                destructive = true,
                onClick = { dialog = ActionDialog.Delete }
            )
        }
    }

    when (dialog) {
        ActionDialog.Rename -> TextInputDialog(
            title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_1cd80fd7a8b3),
            initial = conversation.title,
            maxCharacters = com.afyzfur.afyzhub.domain.usecase.TITLE_MAX_LENGTH,
            placeholder = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_877673cdd2ac),
            onConfirm = {
                onRename(it)
                dialog = null
                onDismiss()
            },
            onDismiss = { dialog = null }
        )

        ActionDialog.Note -> TextInputDialog(
            title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_5ea2e0cde2c8),
            initial = conversation.note?.takeIf { it.isNotBlank() } ?: conversation.summary.orEmpty(),
            maxCharacters = com.afyzfur.afyzhub.domain.usecase.SUMMARY_MAX_LENGTH,
            placeholder = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_889d7ed13c7c),
            // 允许清空：简介本来就是可选的
            allowEmpty = true,
            singleLine = false,
            onConfirm = {
                onUpdateNote(it)
                dialog = null
                onDismiss()
            },
            onDismiss = { dialog = null }
        )

        ActionDialog.Group -> GroupPickerDialog(
            current = conversation.group,
            existingGroups = existingGroups,
            onConfirm = {
                onMoveToGroup(it)
                dialog = null
                onDismiss()
            },
            onDismiss = { dialog = null }
        )

        ActionDialog.Summarize -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("重新自动总结") },
            text = { Text("将使用当前模型根据此对话重新生成标题和简介，并替换目前显示的内容（包括手动简介），可能消耗 API 额度。") },
            confirmButton = { TextButton(onClick = { onRegenerateMetadata(); dialog = null; onDismiss() }) { Text("重新总结") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("取消") } }
        )

        ActionDialog.Delete -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_3559dc2da370)) },
            text = { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.conversation_delete_confirm, conversation.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete()
                        dialog = null
                        onDismiss()
                    }
                ) {
                    Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_3755f56f2f83), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { dialog = null }) { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_4d0b4688c787)) }
            }
        )

        null -> Unit
    }
}

private enum class ActionDialog { Rename, Note, Group, Delete, Summarize }

/**
 * 操作表里的一行。
 *
 * 点击区域铺满整行宽度，形状与圆角对齐——涟漪要跟着圆角走，
 * 否则会在圆角处露出方角。
 */
@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (destructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        // 用透明而非 surface：底部表的容器色是 surfaceContainerLow，
        // 每行再铺一层 surface 就成了两种深浅，末尾没有行覆盖的那段
        // 会露出底色，看着像多了一条颜色不同的横带
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("conversation-action-" + title)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = tint
            )
        }
    }
}
