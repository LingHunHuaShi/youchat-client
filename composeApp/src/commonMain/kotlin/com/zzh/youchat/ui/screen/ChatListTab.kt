package com.zzh.youchat.ui.screen

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zzh.youchat.data.model.ConversationDto
import com.zzh.youchat.network.WsConnectionState
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.formatTimestamp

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

    Column(modifier = Modifier.fillMaxSize()) {
        if (state.wsState != WsConnectionState.CONNECTED) {
            val label = if (state.wsState == WsConnectionState.CONNECTING) {
                "正在连接实时消息通道..."
            } else {
                "实时通道已断开，正在自动重连（离线消息已入队待重发）"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        if (state.pendingOutboxCount > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "有 ${state.pendingOutboxCount} 条离线消息等待发送",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索会话与本地聊天记录") },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(AppIcons.Close, contentDescription = "清除")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onCreateGroup) {
                Icon(AppIcons.Group, contentDescription = "发起群聊")
            }
        }

        if (filtered.isEmpty() && (query.isBlank() || state.localSearchResults.isEmpty())) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (query.isBlank()) "暂无会话，去通讯录发起单聊或群聊吧" else "未找到匹配会话或消息",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                if (query.isNotBlank() && filtered.isNotEmpty()) {
                    item {
                        Text(
                            text = "会话",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }
                items(filtered, key = { it.conversationId }) { conv ->
                    val name = conv.displayTitle
                    val isMuted = state.pushSettings.mutedConversationIds.contains(conv.conversationId)
                    val draft = state.draftsByConv[conv.conversationId].orEmpty()
                    val preview = when {
                        draft.isNotBlank() -> "[草稿] $draft"
                        conv.mentionCount > 0 -> "[有人@你] ${conv.lastMessagePreview.orEmpty()}"
                        !conv.lastMessagePreview.isNullOrBlank() -> conv.lastMessagePreview
                        conv.dissolved -> "[群聊已解散]"
                        else -> "点击开始聊天"
                    }
                    val rowBg = if (conv.pinned) {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    } else {
                        Color.Transparent
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowBg)
                            .combinedClickable(
                                onClick = { onOpenConversation(conv.conversationId) },
                                onLongClick = { menuConv = conv }
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarCircle(
                            name = name,
                            size = 50.dp,
                            online = if (conv.isGroup) null else conv.peer?.online,
                            avatarUrl = conv.displayAvatarUrl
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (conv.isGroup) {
                                    Text(
                                        text = "群",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer)
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (conv.pinned) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (conv.pinned) {
                                    Icon(
                                        imageVector = AppIcons.PushPin,
                                        contentDescription = "已置顶",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                if (isMuted) {
                                    Icon(
                                        imageVector = AppIcons.NotificationsOff,
                                        contentDescription = "已免打扰",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = preview,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (draft.isNotBlank() || conv.mentionCount > 0) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatTimestamp(conv.lastMessageTime),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            if (conv.unreadCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isMuted && conv.mentionCount == 0) MaterialTheme.colorScheme.outline
                                            else MaterialTheme.colorScheme.primary
                                        )
                                        .padding(horizontal = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (conv.unreadCount > 99) "99+" else conv.unreadCount.toString(),
                                        color = Color.White,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(start = 78.dp))
                }

                if (query.isNotBlank() && state.localSearchResults.isNotEmpty()) {
                    item {
                        Text(
                            text = "本地聊天记录 (${state.localSearchResults.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    items(
                        state.localSearchResults,
                        key = { "${it.conversationId}_${it.message.clientMsgId.ifBlank { it.message.msgId }}" }
                    ) { hit ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenConversation(hit.conversationId) }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(hit.conversationTitle, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    formatTimestamp(hit.message.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = hit.message.content,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
        }
    }

    menuConv?.let { target ->
        val isMuted = state.pushSettings.mutedConversationIds.contains(target.conversationId)
        AlertDialog(
            onDismissRequest = { menuConv = null },
            title = { Text(target.displayTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = { onTogglePin(target.conversationId); menuConv = null },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (target.pinned) "取消置顶" else "置顶会话") }
                    TextButton(
                        onClick = { onToggleMute(target.conversationId); menuConv = null },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (isMuted) "取消免打扰" else "消息免打扰") }
                    TextButton(
                        onClick = { onClearHistory(target.conversationId); menuConv = null },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("清空聊天记录") }
                    TextButton(
                        onClick = { onDeleteConversation(target.conversationId); menuConv = null },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("删除会话", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { menuConv = null }) { Text("关闭") }
            }
        )
    }
}
