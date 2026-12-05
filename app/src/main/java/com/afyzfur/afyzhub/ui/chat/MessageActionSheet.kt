package com.afyzfur.afyzhub.ui.chat

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/**
 * 消息长按后的操作表。
 *
 * 操作面板锚定长按触点，在可用窗口范围内自动翻转与限位。
 *
 * 用户与助手的可用操作不同，由 [fromUser] 区分。朗读、修改记忆、
 * 插入总结、创建分支、多选这几项依赖尚未落地的能力，暂不提供——
 * 放不可用的入口比不放更让人困惑。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActionSheet(
    fromUser: Boolean,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onInfo: () -> Unit,
    /** 仅助手消息：换一个回答 */
    onRegenerate: () -> Unit = {},
    /** 仅用户消息：把内容填回输入框重新发送 */
    onEditResend: () -> Unit = {},
    /** 仅用户消息：删除这条及其之后的全部消息 */
    onRollback: () -> Unit = {}
) {
    FloatingPanel(onDismiss = onDismiss, tag = "message-action-popup", contentPadding = 0.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())

        ) {
            ActionRow(
                // 可用图标清单里没有 copy，List 的多层视觉与"副本"意象接近；
                // Create 是铅笔，留给「编辑并重发」
                icon = Icons.AutoMirrored.Filled.List,
                text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_4091858e56ef),
                onClick = onCopy
            )

            if (fromUser) {
                ActionRow(
                    icon = Icons.Default.Create,
                    text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_7008886ce8aa),
                    onClick = onEditResend
                )
                ActionRow(
                    icon = Icons.Default.Delete,
                    text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_5e41da81c8fb),
                    onClick = onRollback
                )
            } else {
                ActionRow(
                    icon = Icons.Default.Refresh,
                    text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_2e19057052a3),
                    onClick = onRegenerate
                )
            }

            ActionRow(
                icon = Icons.Default.Delete,
                text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_3755f56f2f83),
                onClick = onDelete,
                // 删除不可撤销，用 error 色与其他项区分
                tint = MaterialTheme.colorScheme.error
            )

            ActionRow(
                icon = Icons.Default.Info,
                text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_2da40f40736c),
                onClick = onInfo
            )

        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("message-action-" + text)
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.size(20.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = tint
        )
    }
}
