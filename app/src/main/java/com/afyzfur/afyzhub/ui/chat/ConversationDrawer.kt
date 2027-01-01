package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Search
import com.afyzfur.afyzhub.ui.components.IconFolder
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.domain.model.ConversationItem
import com.afyzfur.afyzhub.data.settings.ChatAppearance
import com.afyzfur.afyzhub.ui.components.ModelIcon
import com.afyzfur.afyzhub.ui.components.UserAvatar
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens

/**
 * 抽屉内容：分组会话列表 + 底部入口。
 *
 * 阶段 4 相比阶段 2 的差别：
 * - 会话按时间分组，组标题用强调色（见 ConversationGrouping.kt）
 * - 列表项加末条消息摘要。参考对象仅显示标题，相邻的相似会话无法区分
 * - 底部增加当前助手行。目前助手体系尚未落地，暂显示当前模型
 */
@Composable
fun ConversationDrawer(
    conversations: List<ConversationItem>,
    currentConversationId: Long?,
    modelLabel: String,
    /** 用于取用户头像与显示开关 */
    appearance: ChatAppearance,
    /** 已存在的分组名，供长按后移动会话时选择 */
    existingGroups: List<String> = emptyList(),
    onConversationClick: (Long) -> Unit,
    onNewConversation: () -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onTogglePin: (Long, Boolean) -> Unit = { _, _ -> },
    onToggleStar: (Long, Boolean) -> Unit = { _, _ -> },
    onRenameConversation: (Long, String) -> Unit = { _, _ -> },
    onUpdateNote: (Long, String) -> Unit = { _, _ -> },
    onRegenerateMetadata: (Long) -> Unit = {},
    metadataBusy: Set<Long> = emptySet(),
    onMoveToGroup: (Long, String) -> Unit = { _, _ -> },
    onSettingsClick: () -> Unit,
    onModelClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    /** 搜索关键词，空串表示未搜索 */
    var query by remember { mutableStateOf("") }
    /** 是否展开搜索框。收起时让出标题行的空间 */
    var searching by remember { mutableStateOf(false) }
    /** 分组筛选，null 表示不筛选 */
    var groupFilter by remember { mutableStateOf<String?>(null) }
    /** 是否显示分组选择表 */
    var showGroupSheet by remember { mutableStateOf(false) }

    // 先筛分组再搜关键词，两者可叠加：在某个分组里再找一条是常见需求
    val visible = remember(conversations, query, groupFilter) {
        conversations
            .filter { groupFilter == null || it.group == groupFilter }
            .let { list -> if (query.isBlank()) list else searchConversations(list, query) }
    }
    // 分组结果随列表变化重算，不必每次重组都做
    val grouped = remember(visible) { groupConversations(visible) }

    Column(modifier = modifier.fillMaxSize()) {

        val iconButton = Modifier.size(48.dp).padding(5.dp).clip(AppShapeTokens.CircleButton)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest, AppShapeTokens.CircleButton)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().testTag("drawer-top"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 13.dp)
            ) {
                if (appearance.showAvatars && appearance.showUserAvatar) {
                    UserAvatar(appearance = appearance, size = 36.dp)
                    Spacer(Modifier.size(12.dp))
                }
                Text("AfyzHub", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                IconButton(modifier = iconButton.testTag("drawer-search"), onClick = { searching = !searching }) {
                    Icon(Icons.Default.Search, modifier = Modifier.size(20.dp),
                        contentDescription = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_a89c91c27ebe),
                        tint = if (searching) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(modifier = iconButton.testTag("drawer-groups"), onClick = { showGroupSheet = true }) {
                    Icon(IconFolder, modifier = Modifier.size(20.dp),
                        contentDescription = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_ca99aa479c5d),
                        tint = if (groupFilter != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (searching) {
                ConversationSearchField(query = query, onQueryChange = { query = it }, onClose = {
                    searching = false
                    query = ""
                })
            }
            groupFilter?.let { name ->
                GroupFilterChip(group = name, onClear = { groupFilter = null })
            }
            DrawerActionRow(
                text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_b3e55858d9d4),
                onClick = onNewConversation
            ) {
                Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))

        val list = rememberLazyListState()
        val background = MaterialTheme.colorScheme.surfaceContainer
        LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth().testTag("drawer-list")
            .drawWithCache {
                val fade = minOf(20.dp.toPx(), size.height / 2f)
                val edge = Size(size.width, fade)
                val transparent = background.copy(alpha = 0f)
                val top = Brush.verticalGradient(listOf(background, transparent), endY = fade)
                val bottom = Brush.verticalGradient(listOf(transparent, background),
                    startY = size.height - fade, endY = size.height)
                onDrawWithContent {
                    drawContent()
                    if (fade > 0f && list.canScrollBackward) drawRect(top, size = edge)
                    if (fade > 0f && list.canScrollForward) drawRect(bottom, Offset(0f, size.height - fade), edge)
                }
            }) {
            grouped.forEach { (group, items) ->
                item(key = "header-${group.label}") {
                    Text(
                        text = group.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(
                            start = 32.dp,
                            top = 16.dp,
                            bottom = 6.dp
                        )
                    )
                }

                items(
                    items = items,
                    key = { it.id },
                    contentType = { "conversation" }
                ) { conversation ->
                    ConversationRow(
                        conversation = conversation,
                        selected = conversation.id == currentConversationId,
                        existingGroups = existingGroups,
                        onClick = { onConversationClick(conversation.id) },
                        // 传当前值的反面：操作表显示的是"置顶"还是
                        // "取消置顶"，点下去就是切到另一个状态
                        onTogglePin = {
                            onTogglePin(conversation.id, !conversation.pinned)
                        },
                        onToggleStar = {
                            onToggleStar(conversation.id, !conversation.starred)
                        },
                        onRename = { onRenameConversation(conversation.id, it) },
                        onUpdateNote = { onUpdateNote(conversation.id, it) },
                        onRegenerateMetadata = { onRegenerateMetadata(conversation.id) },
                        summarizing = conversation.id in metadataBusy,
                        onMoveToGroup = { onMoveToGroup(conversation.id, it) },
                        onDelete = { onDeleteConversation(conversation.id) }
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Column(Modifier.fillMaxWidth().testTag("drawer-bottom"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DrawerActionRow(modelLabel, onModelClick, compact = true) { ModelIcon(modelName = modelLabel, size = 22.dp) }
            DrawerActionRow(
                text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_7debf9cb0372),
                onClick = onSettingsClick, compact = true
            ) {
                Icon(Icons.Default.Settings, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showGroupSheet) {
        GroupFilterSheet(
            groups = existingGroups,
            current = groupFilter,
            // 有未分组的会话才给这一项，否则是个点了没结果的选项
            hasUngrouped = conversations.any { it.group.isEmpty() },
            onSelect = { groupFilter = it },
            onDismiss = { showGroupSheet = false }
        )
    }
}
/** 抽屉内的操作行 */
@Composable
private fun DrawerActionRow(
    text: String,
    onClick: () -> Unit,
    compact: Boolean = false,
    leading: @Composable () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(AppShapeTokens.SettingsGroup)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = if (compact) 16.dp else 18.dp, vertical = if (compact) 11.dp else 14.dp)
    ) {
        leading()
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 单个会话行：标题 + 摘要。
 *
 * 不用 NavigationDrawerItem —— 它不提供长按回调，也放不下两行内容。
 * 删除走长按，列表项本身不放按钮。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: ConversationItem,
    selected: Boolean,
    existingGroups: List<String>,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleStar: () -> Unit,
    onRename: (String) -> Unit,
    onUpdateNote: (String) -> Unit,
    onRegenerateMetadata: () -> Unit,
    summarizing: Boolean,
    onMoveToGroup: (String) -> Unit,
    onDelete: () -> Unit
) {
    var showSheet by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    val fullSummary = conversation.note?.takeIf { it.isNotBlank() }
        ?: conversation.summary?.takeIf { it.isNotBlank() } ?: conversation.lastMessage.orEmpty()
    if (reading) ConversationTextDialog(conversation.title, previewOf(fullSummary), onDismiss = { reading = false })

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(AppShapeTokens.SettingsGroup)
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLowest
            )
            .testTag("conversation-row-${conversation.id}")
            .combinedClickable(
                onClick = { if (selected) reading = true else onClick() },
                onLongClick = { showSheet = true }
            )
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (conversation.pinned) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            if (conversation.starred) {
                Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = com.afyzfur.afyzhub.domain.usecase.limitConversationText(conversation.title, 15),
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = if (selected) Int.MAX_VALUE else 1,
                softWrap = selected,
                overflow = TextOverflow.Clip,
                modifier = Modifier.weight(1f).testTag("conversation-title-${conversation.id}")
                    .then(if (selected) Modifier else Modifier.horizontalScroll(rememberScrollState()))
            )
        }
        val previewSource = conversation.note?.takeIf { it.isNotBlank() }
            ?: conversation.summary?.takeIf { it.isNotBlank() }
            ?: conversation.lastMessage
        previewSource?.let { raw ->
            val summary = remember(raw) { com.afyzfur.afyzhub.domain.usecase.limitConversationText(previewOf(raw), 30) }
            Spacer(Modifier.height(2.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (selected) Int.MAX_VALUE else 1,
                softWrap = selected,
                overflow = TextOverflow.Clip,
                modifier = Modifier.fillMaxWidth().testTag("conversation-summary-${conversation.id}")
                    .then(if (selected) Modifier else Modifier.horizontalScroll(rememberScrollState()))
            )
        }
        if (summarizing) Text("正在重新总结…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }

    if (showSheet) {
        ConversationActionSheet(
            conversation = conversation,
            existingGroups = existingGroups,
            onDismiss = { showSheet = false },
            onTogglePin = onTogglePin,
            onToggleStar = onToggleStar,
            onRename = onRename,
            onUpdateNote = onUpdateNote,
            onRegenerateMetadata = onRegenerateMetadata,
            summarizing = summarizing,
            onMoveToGroup = onMoveToGroup,
            onDelete = onDelete
        )
    }
}
