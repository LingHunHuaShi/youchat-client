package com.zzh.youchat.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zzh.youchat.data.model.ChatMessageDto
import com.zzh.youchat.data.model.MessageSendStatus
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.formatTimestamp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    conversationId: String,
    state: YouChatUiState,
    onBack: () -> Unit,
    onToggleMute: () -> Unit,
    onDraftChanged: (String) -> Unit,
    onSend: (String) -> Unit,
    onRetry: (ChatMessageDto) -> Unit
) {
    val conv = state.conversations.find { it.conversationId == conversationId }
    val peerName = conv?.peer?.displayName ?: conv?.peerUid ?: "聊天"
    val isMuted = state.pushSettings.mutedConversationIds.contains(conversationId)
    val onlineText = when (conv?.peer?.online) {
        true -> "在线"
        false -> "离线"
        null -> ""
    }
    val messages = state.messagesByConv[conversationId].orEmpty()
    val myUid = state.session?.uid.orEmpty()
    var text by remember(conversationId) { mutableStateOf(state.draftsByConv[conversationId].orEmpty()) }
    var showEmoji by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val quickEmojis = listOf("😀", "😂", "😍", "🤔", "👍", "🙏", "🎉", "❤️", "😭", "🔥", "👌", "🤝")

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(peerName, style = MaterialTheme.typography.titleMedium)
                        val subtitle = when {
                            isMuted && onlineText.isNotEmpty() -> "$onlineText · 已免打扰"
                            isMuted -> "已免打扰"
                            else -> onlineText
                        }
                        if (subtitle.isNotEmpty()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = onToggleMute) {
                        Icon(
                            imageVector = if (isMuted) AppIcons.NotificationsOff else AppIcons.NotificationsActive,
                            contentDescription = if (isMuted) "取消免打扰" else "消息免打扰",
                            tint = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "发送第一条消息开始对话吧",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(messages, key = { it.clientMsgId.ifBlank { it.msgId } }) { msg ->
                        val isMine = msg.senderUid == myUid
                        MessageBubbleRow(
                            message = msg,
                            isMine = isMine,
                            onRetry = { onRetry(msg) }
                        )
                    }
                }
            }

            if (showEmoji) {
                Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(quickEmojis) { emoji ->
                            Text(
                                text = emoji,
                                fontSize = 24.sp,
                                modifier = Modifier.clickable {
                                    text += emoji
                                    onDraftChanged(text)
                                }
                            )
                        }
                    }
                }
            }

            Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    IconButton(onClick = { showEmoji = !showEmoji }) {
                        Icon(AppIcons.SentimentSatisfied, contentDescription = "表情")
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = {
                            text = it
                            onDraftChanged(it)
                        },
                        placeholder = { Text("输入消息...") },
                        maxLines = 4,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    FilledIconButton(
                        onClick = {
                            val toSend = text
                            text = ""
                            onSend(toSend)
                        },
                        enabled = text.isNotBlank()
                    ) {
                        Icon(AppIcons.Send, contentDescription = "发送")
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubbleRow(
    message: ChatMessageDto,
    isMine: Boolean,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
        ) {
            if (isMine && message.localStatus == MessageSendStatus.SENDING) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
            }
            if (isMine && message.localStatus == MessageSendStatus.FAILED) {
                Icon(
                    imageVector = AppIcons.ErrorOutline,
                    contentDescription = "发送失败，点击重试",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp).clickable { onRetry() }
                )
                Spacer(Modifier.width(6.dp))
            }
            Box(
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isMine) 16.dp else 4.dp,
                            bottomEnd = if (isMine) 4.dp else 16.dp
                        )
                    )
                    .background(
                        if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = message.content,
                    color = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = when (message.localStatus) {
                MessageSendStatus.SENDING -> "发送中..."
                MessageSendStatus.FAILED -> "发送失败（点击红标重试）"
                MessageSendStatus.SENT -> formatTimestamp(message.createdAt)
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (message.localStatus == MessageSendStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
