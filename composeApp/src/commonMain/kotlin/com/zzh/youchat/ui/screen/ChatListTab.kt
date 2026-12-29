package com.zzh.youchat.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import com.zzh.youchat.network.WsConnectionState
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.formatTimestamp

@Composable
fun ChatListTab(
    state: YouChatUiState,
    onOpenConversation: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(state.conversations, query) {
        if (query.isBlank()) state.conversations
        else state.conversations.filter { conv ->
            val name = conv.peer?.displayName ?: conv.peerUid.orEmpty()
            name.contains(query, ignoreCase = true) ||
                conv.lastMessagePreview.orEmpty().contains(query, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (state.wsState != WsConnectionState.CONNECTED) {
            val label = if (state.wsState == WsConnectionState.CONNECTING) {
                "正在连接实时消息通道..."
            } else {
                "实时通道已断开，正在自动重连（仍可通过 HTTP 发送）"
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

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索会话") },
            leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "暂无会话，去通讯录发起单聊或添加好友吧",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filtered, key = { it.conversationId }) { conv ->
                    val name = conv.peer?.displayName ?: conv.peerUid ?: "会话"
                    val isMuted = state.pushSettings.mutedConversationIds.contains(conv.conversationId)
                    val draft = state.draftsByConv[conv.conversationId].orEmpty()
                    val preview = when {
                        draft.isNotBlank() -> "[草稿] $draft"
                        !conv.lastMessagePreview.isNullOrBlank() -> conv.lastMessagePreview
                        else -> "点击开始聊天"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenConversation(conv.conversationId) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarCircle(
                            name = name,
                            size = 50.dp,
                            online = conv.peer?.online
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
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
                                color = if (draft.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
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
                                            if (isMuted) MaterialTheme.colorScheme.outline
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
            }
        }
    }
}
