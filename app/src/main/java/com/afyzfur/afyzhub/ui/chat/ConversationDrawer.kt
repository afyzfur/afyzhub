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
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Search
import com.afyzfur.afyzhub.ui.components.IconFolder
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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

/** 分组会话列表，顶部固定新建入口，底部为模型与设置工具栏。 */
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
    modifier: Modifier = Modifier,
    drawerVisible: Boolean = true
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

        val colors = MaterialTheme.colorScheme
        val iconButton = Modifier.size(48.dp)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().testTag("drawer-top"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 6.dp)
            ) {
                if (appearance.showAvatars && appearance.showUserAvatar) {
                    UserAvatar(appearance = appearance, size = 36.dp)
                    Spacer(Modifier.size(10.dp))
                }
                Text("AfyzHub", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.onSurface)
                IconButton(modifier = iconButton.testTag("drawer-search"), onClick = { searching = !searching }) {
                    Icon(Icons.Default.Search, modifier = Modifier.size(22.dp),
                        contentDescription = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_a89c91c27ebe),
                        tint = if (searching) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(modifier = iconButton.testTag("drawer-groups"), onClick = { showGroupSheet = true }) {
                    Icon(IconFolder, modifier = Modifier.size(22.dp),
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
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .clip(AppShapeTokens.Pill).background(colors.primaryContainer)
                    .testTag("drawer-new").clickable(role = Role.Button, onClick = onNewConversation)
                    .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Add, null, Modifier.size(21.dp).testTag("drawer-new-icon"),
                    tint = colors.onPrimaryContainer)
                Spacer(Modifier.width(8.dp))
                Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_b3e55858d9d4),
                    modifier = Modifier.testTag("drawer-new-label"), style = MaterialTheme.typography.labelLarge,
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.onPrimaryContainer)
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
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = 33.dp, top = 16.dp, bottom = 6.dp)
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

        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("drawer-bottom"),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val control = Modifier.clip(AppShapeTokens.Pill).background(colors.surfaceContainerLowest)
            Row(Modifier.weight(1f).then(control).testTag("drawer-model").clickable(role = Role.Button, onClick = onModelClick)
                .heightIn(min = 48.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                ModelIcon(modelName = modelLabel, size = 22.dp, bare = true)
                Spacer(Modifier.width(10.dp))
                // The sheet stays composed off-screen. Start each opening at the name's first character.
                val nameScroll = remember(modelLabel, drawerVisible) { ScrollState(0) }
                Text(modelLabel, modifier = Modifier.weight(1f).testTag("drawer-model-name")
                    .horizontalScroll(nameScroll).padding(vertical = 10.dp),
                    style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false,
                    overflow = TextOverflow.Clip, color = colors.onSurface)
            }
            IconButton(modifier = Modifier.size(48.dp).then(control).testTag("drawer-settings"),
                onClick = onSettingsClick) {
                Icon(Icons.Default.Settings,
                    contentDescription = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_7debf9cb0372),
                    modifier = Modifier.size(22.dp), tint = colors.onSurface)
            }
        }
        Spacer(Modifier.height(14.dp))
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

/** Fade only the clipped end of scrollable text, never the selected row or its ripple. */
@Composable
private fun Modifier.readableLine(expanded: Boolean): Modifier {
    if (expanded) return this
    val scroll = rememberScrollState()
    return graphicsLayer {
        compositingStrategy = if (scroll.canScrollForward) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }
        .drawWithCache {
            val edge = minOf(size.width / 3, 16.dp.toPx())
            val fade = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black),
                startX = size.width - edge, endX = size.width)
            onDrawWithContent {
                drawContent()
                if (scroll.canScrollForward && edge > 0f) drawRect(fade, blendMode = BlendMode.DstOut)
            }
        }.horizontalScroll(scroll)
}

/**
 * 单个会话行：标题 + 摘要。
 *
 * 不用 NavigationDrawerItem —— 它不提供长按回调，也放不下两行内容。
 * 删除走长按，列表项本身不放按钮。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ConversationRow(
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
    val look = com.afyzfur.afyzhub.ui.theme.LocalLook.current
    val fullSummary = conversation.note?.takeIf { it.isNotBlank() }
        ?: conversation.summary?.takeIf { it.isNotBlank() } ?: conversation.lastMessage.orEmpty()
    if (reading) ConversationTextDialog(conversation.title, previewOf(fullSummary), onDismiss = { reading = false })

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = (look.n("drawerGap")/2f).dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(look.n("drawerCorner").dp))
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLowest
            )
            .testTag("conversation-row-${conversation.id}")
            .combinedClickable(
                onClick = { if (selected) reading = true else onClick() },
                onLongClick = { showSheet = true }
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = look.n("drawerX").dp, vertical = look.n("drawerY").dp)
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
                fontSize = look.n("drawerTitle").sp, lineHeight = (look.n("drawerTitle")+8).sp, fontWeight = FontWeight.SemiBold,
                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = if (selected) Int.MAX_VALUE else 1,
                softWrap = selected,
                overflow = TextOverflow.Clip,
                modifier = Modifier.weight(1f).testTag("conversation-title-${conversation.id}").readableLine(selected)
            )
        }
        val previewSource = conversation.note?.takeIf { it.isNotBlank() }
            ?: conversation.summary?.takeIf { it.isNotBlank() }
            ?: conversation.lastMessage
        previewSource?.takeIf { look.on("drawerSummary") }?.let { raw ->
            val summary = remember(raw) { com.afyzfur.afyzhub.domain.usecase.limitConversationText(previewOf(raw), 30) }
            Spacer(Modifier.height(3.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall, fontSize = look.n("drawerNote").sp,lineHeight=(look.n("drawerNote")+7).sp,
                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (selected) Int.MAX_VALUE else 1,
                softWrap = selected,
                overflow = TextOverflow.Clip,
                modifier = Modifier.fillMaxWidth().testTag("conversation-summary-${conversation.id}").readableLine(selected)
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
