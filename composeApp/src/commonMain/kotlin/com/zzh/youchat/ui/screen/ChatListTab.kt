package com.zzh.youchat.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zzh.youchat.data.model.ConversationDto
import com.zzh.youchat.network.WsConnectionState
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.ActionSheetItem
import com.zzh.youchat.ui.components.ActionSheetModal
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.EmptyStateView
import com.zzh.youchat.ui.components.HairlineDivider
import com.zzh.youchat.ui.components.SectionHeader
import com.zzh.youchat.ui.components.YouChatSearchBar
import com.zzh.youchat.ui.components.formatConversationTime
import com.zzh.youchat.ui.theme.YouChatTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatListTab(
    state: YouChatUiState,
    onOpenConversation: (String) -> Unit,
    onSearchMessages: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onToggleMute: (String) -> Unit,
    onClearHistory: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onCreateGroup: () -> Unit
) {
    val colors = YouChatTheme.colors
    val haptic = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var menuConv by remember { mutableStateOf<ConversationDto?>(null) }

    LaunchedEffect(query) {
        onSearchMessages(query)
    }

    val filtered = remember(state.conversations, query) {
        if (query.isBlank()) state.conversations
        else state.conversations.filter { conv ->
            conv.displayTitle.contains(query, ignoreCase = true) ||
                conv.lastMessagePreview.orEmpty().contains(query, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        // Sleek search bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            YouChatSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "搜索会话或聊天记录",
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Connectivity / outbox pill banners
        AnimatedVisibility(
            visible = state.wsState != WsConnectionState.CONNECTED,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            val isConnecting = state.wsState == WsConnectionState.CONNECTING
            val bg = if (isConnecting) colors.warningSoft else colors.dangerSoft
            val fg = if (isConnecting) colors.warning else colors.danger
            val text = if (isConnecting) "正在连接实时消息通道…" else "连接已断开，正在自动重连"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(fg)
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = fg
                )
            }
        }

        AnimatedVisibility(
            visible = state.pendingOutboxCount > 0,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.accentSoft)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    strokeWidth = 1.8.dp,
                    color = colors.accent,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "有 ${state.pendingOutboxCount} 条离线消息等待发送",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accent
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        if (filtered.isEmpty() && (query.isBlank() || state.localSearchResults.isEmpty())) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(colors.canvas),
                contentAlignment = Alignment.Center
            ) {
                if (query.isBlank()) {
                    EmptyStateView(
                        icon = AppIcons.ChatBubbleOutline,
                        title = "暂无会话",
                        subtitle = "去通讯录找好友打个招呼，或新建一个群聊",
                        actionLabel = "发起群聊",
                        onAction = onCreateGroup
                    )
                } else {
                    EmptyStateView(
                        icon = AppIcons.Search,
                        title = "未找到相关内容",
                        subtitle = "试试换个关键词搜索会话或历史消息"
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(colors.surface)
            ) {
                if (query.isNotBlank() && filtered.isNotEmpty()) {
                    item(key = "hdr_conv_search") {
                        Box(modifier = Modifier.background(colors.canvas).padding(horizontal = 12.dp, vertical = 2.dp)) {
                            SectionHeader("会话 · ${filtered.size}")
                        }
                    }
                }

                itemsIndexed(filtered, key = { _, conv -> conv.conversationId }) { index, conv ->
                    val name = conv.displayTitle
                    val isMuted = state.pushSettings.mutedConversationIds.contains(conv.conversationId)
                    val draft = state.draftsByConv[conv.conversationId].orEmpty()
                    val rowBg = if (conv.pinned) colors.surfacePinned else colors.surface

                    val previewText = buildAnnotatedString {
                        when {
                            draft.isNotBlank() -> {
                                withStyle(SpanStyle(color = colors.danger, fontWeight = FontWeight.Medium)) {
                                    append("[草稿] ")
                                }
                                withStyle(SpanStyle(color = colors.textSecondary)) {
                                    append(draft)
                                }
                            }
                            conv.mentionCount > 0 -> {
                                withStyle(SpanStyle(color = colors.danger, fontWeight = FontWeight.Medium)) {
                                    append("[有人@你] ")
                                }
                                withStyle(SpanStyle(color = colors.textSecondary)) {
                                    append(conv.lastMessagePreview.orEmpty())
                                }
                            }
                            !conv.lastMessagePreview.isNullOrBlank() -> {
                                withStyle(SpanStyle(color = colors.textSecondary)) {
                                    append(conv.lastMessagePreview)
                                }
                            }
                            conv.dissolved -> {
                                withStyle(SpanStyle(color = colors.textTertiary)) {
                                    append("[群聊已解散]")
                                }
                            }
                            else -> {
                                withStyle(SpanStyle(color = colors.textTertiary)) {
                                    append("点击开始聊天")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowBg)
                            .combinedClickable(
                                onClick = { onOpenConversation(conv.conversationId) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuConv = conv
                                }
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarCircle(
                            name = name,
                            size = 52.dp,
                            online = if (conv.isGroup) null else conv.peer?.online,
                            avatarUrl = conv.displayAvatarUrl,
                            isGroup = conv.isGroup
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (conv.unreadCount > 0 || conv.pinned) FontWeight.SemiBold else FontWeight.Medium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isMuted) {
                                        Icon(
                                            imageVector = AppIcons.NotificationsOff,
                                            contentDescription = "已免打扰",
                                            tint = colors.textTertiary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = formatConversationTime(conv.lastMessageTime),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textTertiary
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = previewText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (conv.pinned) {
                                        Icon(
                                            imageVector = AppIcons.PushPin,
                                            contentDescription = "已置顶",
                                            tint = colors.accent.copy(alpha = 0.7f),
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    if (conv.unreadCount > 0) {
                                        val badgeColor = when {
                                            conv.mentionCount > 0 -> colors.danger
                                            isMuted -> colors.textTertiary
                                            else -> colors.accent
                                        }
                                        Box(
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                                                .clip(CircleShape)
                                                .background(badgeColor)
                                                .padding(horizontal = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (conv.unreadCount > 99) "99+" else conv.unreadCount.toString(),
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                lineHeight = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (index < filtered.lastIndex) {
                        HairlineDivider(startIndent = 80.dp)
                    }
                }

                if (query.isNotBlank() && state.localSearchResults.isNotEmpty()) {
                    item(key = "hdr_msg_search") {
                        Box(modifier = Modifier.background(colors.canvas).padding(horizontal = 12.dp, vertical = 4.dp)) {
                            SectionHeader("聊天记录 · ${state.localSearchResults.size} 条")
                        }
                    }
                    itemsIndexed(
                        state.localSearchResults,
                        key = { _, hit -> "hit_${hit.conversationId}_${hit.message.clientMsgId.ifBlank { hit.message.msgId }}" }
                    ) { idx, hit ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surface)
                                .clickable { onOpenConversation(hit.conversationId) }
                                .padding(horizontal = 16.dp, vertical = 11.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = hit.conversationTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = formatConversationTime(hit.message.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textTertiary
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = hit.message.content,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (idx < state.localSearchResults.lastIndex) {
                            HairlineDivider(startIndent = 16.dp)
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Box(modifier = Modifier.fillMaxWidth().height(16.dp).background(colors.canvas))
                }
            }
        }
    }

    menuConv?.let { target ->
        val isMuted = state.pushSettings.mutedConversationIds.contains(target.conversationId)
        ActionSheetModal(
            title = target.displayTitle,
            subtitle = if (target.isGroup) "群聊会话操作" else "私聊会话操作",
            onDismiss = { menuConv = null },
            items = listOf(
                ActionSheetItem(
                    label = if (target.pinned) "取消置顶" else "置顶会话",
                    icon = AppIcons.PushPin,
                    onClick = { onTogglePin(target.conversationId) }
                ),
                ActionSheetItem(
                    label = if (isMuted) "开启消息提醒" else "消息免打扰",
                    icon = if (isMuted) AppIcons.NotificationsActive else AppIcons.NotificationsOff,
                    onClick = { onToggleMute(target.conversationId) }
                ),
                ActionSheetItem(
                    label = "清空聊天记录",
                    icon = AppIcons.DeleteOutline,
                    isDestructive = true,
                    onClick = { onClearHistory(target.conversationId) }
                ),
                ActionSheetItem(
                    label = "删除会话",
                    icon = AppIcons.Close,
                    isDestructive = true,
                    onClick = { onDeleteConversation(target.conversationId) }
                )
            )
        )
    }
}
