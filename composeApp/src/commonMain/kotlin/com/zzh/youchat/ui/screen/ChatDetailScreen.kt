package com.zzh.youchat.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zzh.youchat.data.model.ChatMessageDto
import com.zzh.youchat.data.model.MessageSendStatus
import com.zzh.youchat.platform.PlatformBackHandler
import com.zzh.youchat.platform.currentTimeMillis
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.ActionSheetItem
import com.zzh.youchat.ui.components.ActionSheetModal
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.CircularCheck
import com.zzh.youchat.ui.components.ConfirmDialog
import com.zzh.youchat.ui.components.EmptyStateView
import com.zzh.youchat.ui.components.HairlineDivider
import com.zzh.youchat.ui.components.RemoteImage
import com.zzh.youchat.ui.components.YouChatIconButton
import com.zzh.youchat.ui.components.YouChatPrimaryButton
import com.zzh.youchat.ui.components.YouChatSearchBar
import com.zzh.youchat.ui.components.YouChatSecondaryButton
import com.zzh.youchat.ui.components.YouChatSegmentedControl
import com.zzh.youchat.ui.components.YouChatTopBar
import com.zzh.youchat.ui.components.formatDurationMs
import com.zzh.youchat.ui.components.formatFileSize
import com.zzh.youchat.ui.components.formatMessageClock
import com.zzh.youchat.ui.components.formatTimeDivider
import com.zzh.youchat.ui.theme.YouChatTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val QuickEmojiList = listOf(
    "😀", "😄", "😂", "🤣", "😊", "😍", "😘", "🤔",
    "😅", "😭", "😡", "😱", "🥳", "😎", "🤗", "😴",
    "👍", "👎", "👌", "👏", "🙏", "🤝", "✌️", "💪",
    "❤️", "🔥", "🎉", "✨", "🌟", "💯", "🍀", "☕"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatDetailScreen(
    conversationId: String,
    state: YouChatUiState,
    onBack: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenGroupDetail: (String) -> Unit,
    onClearHistory: () -> Unit,
    onSearchInChat: (String) -> Unit,
    onLoadOlder: () -> Unit,
    onDraftChanged: (String) -> Unit,
    onSend: (String, List<String>?) -> Unit,
    onRetry: (ChatMessageDto) -> Unit,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit,
    onPickFile: () -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onCancelVoice: () -> Unit,
    onTogglePlayAudio: (ChatMessageDto) -> Unit,
    onOpenVideo: (ChatMessageDto) -> Unit,
    onOpenFile: (ChatMessageDto) -> Unit,
    onSetReply: (ChatMessageDto?) -> Unit,
    onRecall: (String) -> Unit,
    onDeleteLocal: (ChatMessageDto) -> Unit,
    onToggleSelect: (String) -> Unit,
    onClearSelection: () -> Unit,
    onDeleteSelectedLocal: () -> Unit,
    onForward: (mode: String, msgIds: List<String>, targetIds: List<String>, title: String?) -> Unit,
    onOpenMergedForward: (title: String, itemsJson: String) -> Unit,
    onLoadReaders: (Long) -> Unit,
    onDismissReaders: () -> Unit
) {
    val colors = YouChatTheme.colors
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()

    val conv = state.conversations.find { it.conversationId == conversationId }
    val isGroup = conv?.isGroup == true || conversationId.startsWith("group_")
    val gid = conv?.groupId ?: if (conversationId.startsWith("group_")) conversationId.substring(6) else null
    val groupMembers = if (gid != null) state.groupMembersByGid[gid].orEmpty() else emptyList()
    val myUid = state.session?.uid.orEmpty()
    val myGroupRole = groupMembers.find { it.uid == myUid }?.role
        ?: state.groups.find { it.gid == gid }?.myRole
        ?: "MEMBER"
    val canAdminRecall = isGroup && (myGroupRole == "OWNER" || myGroupRole == "ADMIN")
    val titleName = conv?.displayTitle ?: "聊天"
    val isMuted = state.pushSettings.mutedConversationIds.contains(conversationId)
    val typingUsers = state.typingUsersByConv[conversationId].orEmpty()
    val readSeqMap = state.readSeqsByConv[conversationId].orEmpty()

    val messages = state.messagesByConv[conversationId].orEmpty()
    val hasMoreHistory = state.hasMoreHistoryByConv[conversationId] != false
    val isMultiSelect = state.multiSelectMessageIds.isNotEmpty()

    var text by remember(conversationId) { mutableStateOf(state.draftsByConv[conversationId].orEmpty()) }
    var showEmoji by remember { mutableStateOf(false) }
    var showAttachTray by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showTopMenu by remember { mutableStateOf(false) }
    var menuMessage by remember { mutableStateOf<ChatMessageDto?>(null) }
    var forwardRequest by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var fullScreenImageUrl by remember { mutableStateOf<String?>(null) }
    var showMentionPicker by remember { mutableStateOf(false) }
    var pendingMentions by remember(conversationId) { mutableStateOf(listOf<String>()) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    PlatformBackHandler(enabled = true) {
        when {
            fullScreenImageUrl != null -> fullScreenImageUrl = null
            isMultiSelect -> onClearSelection()
            showSearchBar -> {
                showSearchBar = false
                searchQuery = ""
            }
            showEmoji || showAttachTray || showMentionPicker -> {
                showEmoji = false
                showAttachTray = false
                showMentionPicker = false
            }
            else -> onBack()
        }
    }

    LaunchedEffect(state.isRecordingVoice) {
        if (state.isRecordingVoice) {
            recordSeconds = 0
            while (true) {
                delay(1000L)
                recordSeconds += 1
            }
        } else {
            recordSeconds = 0
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && listState.firstVisibleItemIndex >= (messages.size - 6).coerceAtLeast(0)) {
            val headerOffset = if (hasMoreHistory) 1 else 0
            listState.animateScrollToItem(messages.size - 1 + headerOffset)
        }
    }
    LaunchedEffect(conversationId) {
        if (messages.isNotEmpty()) {
            val headerOffset = if (hasMoreHistory) 1 else 0
            listState.scrollToItem(messages.size - 1 + headerOffset)
        }
    }
    LaunchedEffect(searchQuery) {
        if (showSearchBar) onSearchInChat(searchQuery)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.chatCanvas)
    ) {
        // Unified Top Bar
        if (isMultiSelect) {
            YouChatTopBar(
                title = "已选 ${state.multiSelectMessageIds.size} 条消息",
                centerTitle = true,
                onBack = null,
                leadingContent = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "取消",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = colors.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onClearSelection() }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                        Text(
                            text = "已选 ${state.multiSelectMessageIds.size} 条消息",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f).padding(end = 44.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            )
        } else {
            YouChatTopBar(
                title = titleName,
                onBack = onBack,
                leadingContent = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = isGroup && gid != null) {
                                if (gid != null) onOpenGroupDetail(gid)
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarCircle(
                            name = titleName,
                            size = 36.dp,
                            online = if (isGroup) null else conv?.peer?.online,
                            avatarUrl = conv?.displayAvatarUrl,
                            isGroup = isGroup
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = titleName,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val isTyping = typingUsers.isNotEmpty()
                                val peerOnline = !isGroup && conv?.peer?.online == true
                                if (peerOnline && !isTyping) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(colors.online)
                                    )
                                }
                                val subtitleText = when {
                                    isTyping -> if (isGroup) "${typingUsers.first()} 正在输入…" else "对方正在输入…"
                                    isGroup -> "${conv?.memberCount?.takeIf { it > 0 } ?: groupMembers.size} 位成员" + if (isMuted) " · 免打扰" else ""
                                    conv?.peer?.online == true -> "在线" + if (isMuted) " · 免打扰" else ""
                                    conv?.peer?.online == false -> "离线" + if (isMuted) " · 免打扰" else ""
                                    isMuted -> "已免打扰"
                                    else -> ""
                                }
                                if (subtitleText.isNotEmpty()) {
                                    Text(
                                        text = subtitleText,
                                        fontSize = 11.5.sp,
                                        lineHeight = 14.sp,
                                        color = when {
                                            isTyping -> colors.accent
                                            peerOnline -> colors.online
                                            else -> colors.textSecondary
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                },
                actions = {
                    YouChatIconButton(
                        icon = AppIcons.Search,
                        contentDescription = "搜索消息",
                        size = 34.dp,
                        iconSize = 18.dp,
                        containerColor = if (showSearchBar) colors.accentSoft else Color.Transparent,
                        contentColor = if (showSearchBar) colors.accent else colors.textPrimary,
                        onClick = {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) searchQuery = ""
                        }
                    )
                    if (isGroup && gid != null) {
                        YouChatIconButton(
                            icon = AppIcons.Info,
                            contentDescription = "群详情",
                            size = 34.dp,
                            iconSize = 19.dp,
                            containerColor = Color.Transparent,
                            contentColor = colors.textPrimary,
                            onClick = { onOpenGroupDetail(gid) }
                        )
                    }
                    Box {
                        YouChatIconButton(
                            icon = AppIcons.MoreVert,
                            contentDescription = "更多",
                            size = 34.dp,
                            iconSize = 19.dp,
                            containerColor = Color.Transparent,
                            contentColor = colors.textPrimary,
                            onClick = { showTopMenu = true }
                        )
                        MaterialTheme(
                            shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(16.dp))
                        ) {
                            DropdownMenu(
                                expanded = showTopMenu,
                                onDismissRequest = { showTopMenu = false },
                                containerColor = colors.surface
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (isMuted) "开启消息提醒" else "消息免打扰", color = colors.textPrimary) },
                                    leadingIcon = {
                                        Icon(
                                            if (isMuted) AppIcons.NotificationsActive else AppIcons.NotificationsOff,
                                            contentDescription = null,
                                            tint = colors.textSecondary
                                        )
                                    },
                                    onClick = { showTopMenu = false; onToggleMute() }
                                )
                                HairlineDivider(startIndent = 12.dp, endIndent = 12.dp)
                                DropdownMenuItem(
                                    text = { Text("清空聊天记录", color = colors.danger) },
                                    leadingIcon = {
                                        Icon(AppIcons.DeleteOutline, contentDescription = null, tint = colors.danger)
                                    },
                                    onClick = { showTopMenu = false; showClearConfirm = true }
                                )
                            }
                        }
                    }
                }
            )
        }

        // Collapsible in-chat search bar
        AnimatedVisibility(
            visible = showSearchBar,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    YouChatSearchBar(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "搜索本会话历史消息",
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (searchQuery.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "本地匹配 ${state.inChatSearchResults.size} 条",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textTertiary
                        )
                        if (state.inChatSearchResults.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                                itemsIndexed(
                                    state.inChatSearchResults,
                                    key = { _, hit -> "in_${hit.message.clientMsgId.ifBlank { hit.message.msgId }}" }
                                ) { idx, hit ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val msgIdx = messages.indexOfFirst {
                                                    (it.msgId.isNotBlank() && it.msgId == hit.message.msgId) ||
                                                        (it.clientMsgId.isNotBlank() && it.clientMsgId == hit.message.clientMsgId)
                                                }
                                                showSearchBar = false
                                                searchQuery = ""
                                                if (msgIdx >= 0) {
                                                    val headerOffset = if (hasMoreHistory && messages.isNotEmpty()) 1 else 0
                                                    coroutineScope.launch {
                                                        listState.animateScrollToItem(msgIdx + headerOffset)
                                                    }
                                                }
                                            }
                                            .padding(vertical = 8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = hit.message.content,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.textPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = formatTimeDivider(hit.message.createdAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textTertiary
                                            )
                                        }
                                    }
                                    if (idx < state.inChatSearchResults.lastIndex) {
                                        HairlineDivider()
                                    }
                                }
                            }
                        }
                    }
                }
                HairlineDivider()
            }
        }

        // Media upload progress hairline
        if (state.uploadingMedia) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.5.dp),
                color = colors.accent,
                trackColor = colors.accentSoft
            )
        }

        // Dissolved group banner
        if (conv?.dissolved == true) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.dangerSoft)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "该群聊已解散，无法发送新消息",
                    color = colors.danger,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        // Message Canvas
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(colors.chatCanvas),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
        ) {
            if (hasMoreHistory && messages.isNotEmpty()) {
                item(key = "load_older") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.surface)
                                .border(0.6.dp, colors.hairline, RoundedCornerShape(999.dp))
                                .clickable { onLoadOlder() }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "加载更早消息",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent
                            )
                        }
                    }
                }
            }

            if (messages.isEmpty()) {
                item(key = "empty_chat") {
                    EmptyStateView(
                        icon = AppIcons.ChatBubbleOutline,
                        title = "开始对话",
                        subtitle = "发送第一条消息，开启畅聊",
                        modifier = Modifier.padding(top = 60.dp)
                    )
                }
            } else {
                itemsIndexed(
                    messages,
                    key = { _, m -> m.clientMsgId.ifBlank { m.msgId } }
                ) { index, msg ->
                    val prev = messages.getOrNull(index - 1)
                    val next = messages.getOrNull(index + 1)

                    val isSystem = msg.recalled || msg.msgType.equals("SYSTEM", ignoreCase = true)
                    val prevIsSystem = prev != null && (prev.recalled || prev.msgType.equals("SYSTEM", ignoreCase = true))
                    val nextIsSystem = next != null && (next.recalled || next.msgType.equals("SYSTEM", ignoreCase = true))

                    val showTimeDivider = prev == null ||
                        (msg.createdAt > 0L && prev.createdAt > 0L && (msg.createdAt - prev.createdAt) > 300_000L)
                    val nextHasTimeDivider = next != null &&
                        next.createdAt > 0L && msg.createdAt > 0L && (next.createdAt - msg.createdAt) > 300_000L

                    val isFirstInCluster = isSystem || showTimeDivider || prev == null || prevIsSystem ||
                        prev.senderUid != msg.senderUid ||
                        (msg.createdAt - prev.createdAt) > 120_000L
                    val isLastInCluster = isSystem || nextHasTimeDivider || next == null || nextIsSystem ||
                        next.senderUid != msg.senderUid ||
                        (next.createdAt - msg.createdAt) > 120_000L

                    val isMine = msg.senderUid == myUid
                    val isSelected = state.multiSelectMessageIds.contains(msg.msgId)
                    val senderMember = if (isGroup) groupMembers.find { it.uid == msg.senderUid } else null
                    val senderName = when {
                        isMine -> "我"
                        isGroup -> senderMember?.displayName ?: msg.senderUid
                        else -> conv?.displayTitle ?: msg.senderUid
                    }
                    val senderAvatar = when {
                        isGroup -> senderMember?.user?.avatarUrl
                        else -> conv?.displayAvatarUrl
                    }
                    val readStatusText = if (isMine && msg.seq > 0L && !msg.recalled && msg.msgType != "SYSTEM") {
                        if (isGroup) {
                            val count = readSeqMap.entries.count { it.key != myUid && it.value >= msg.seq }
                            if (count > 0) "${count}人已读" else "未读"
                        } else {
                            val peerUid = conv?.peerUid
                            val peerRead = maxOf(
                                conv?.peerLastReadSeq ?: 0L,
                                if (peerUid != null) readSeqMap[peerUid] ?: 0L else 0L
                            )
                            if (peerRead >= msg.seq) "已读" else "未读"
                        }
                    } else null

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (showTimeDivider && prev != null) 14.dp else if (isFirstInCluster && prev != null) 12.dp else 3.dp)
                    ) {
                        if (showTimeDivider && msg.createdAt > 0L) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = formatTimeDivider(msg.createdAt),
                                    fontSize = 11.sp,
                                    color = colors.textTertiary,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.surfaceSubtle.copy(alpha = 0.85f))
                                        .padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }

                        MessageBubbleRow(
                            message = msg,
                            isMine = isMine,
                            isGroup = isGroup,
                            isFirstInCluster = isFirstInCluster,
                            isLastInCluster = isLastInCluster,
                            senderName = senderName,
                            senderAvatar = senderAvatar,
                            isMultiSelect = isMultiSelect,
                            isSelected = isSelected,
                            playingAudioId = state.playingAudioId,
                            readStatusText = readStatusText,
                            onClick = {
                                if (isMultiSelect && !isSystem) {
                                    onToggleSelect(msg.msgId)
                                }
                            },
                            onLongClick = {
                                if (!isSystem) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (isMultiSelect) onToggleSelect(msg.msgId)
                                    else menuMessage = msg
                                }
                            },
                            onRetry = { onRetry(msg) },
                            onImageClick = { url -> fullScreenImageUrl = url },
                            onAudioClick = { onTogglePlayAudio(msg) },
                            onVideoClick = { onOpenVideo(msg) },
                            onFileClick = { onOpenFile(msg) },
                            onMergedForwardClick = {
                                onOpenMergedForward(msg.forwardTitle ?: "聊天记录", msg.forwardItemsJson.orEmpty())
                            },
                            onReadReceiptClick = {
                                if (isGroup && msg.seq > 0L) onLoadReaders(msg.seq)
                            }
                        )
                    }
                }
            }
        }

        // Bottom Dock (Multi-select or Composer)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
        ) {
            HairlineDivider()

            if (isMultiSelect) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YouChatSecondaryButton(
                        text = "逐条转发",
                        height = 42.dp,
                        onClick = { forwardRequest = "SINGLE" to state.multiSelectMessageIds.toList() },
                        modifier = Modifier.weight(1f)
                    )
                    YouChatPrimaryButton(
                        text = "合并转发",
                        height = 42.dp,
                        onClick = { forwardRequest = "MERGED" to state.multiSelectMessageIds.toList() },
                        modifier = Modifier.weight(1f)
                    )
                    YouChatIconButton(
                        icon = AppIcons.DeleteOutline,
                        contentDescription = "本地删除",
                        size = 42.dp,
                        iconSize = 20.dp,
                        containerColor = colors.dangerSoft,
                        contentColor = colors.danger,
                        onClick = onDeleteSelectedLocal
                    )
                }
            } else {
                // @Mention picker strip
                AnimatedVisibility(
                    visible = showMentionPicker && isGroup,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "提醒群成员",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "关闭",
                                tint = colors.textTertiary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { showMentionPicker = false }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (canAdminRecall) {
                                item(key = "mention_all") {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(colors.accentSoft)
                                            .clickable {
                                                text += "所有人 "
                                                pendingMentions = (pendingMentions + "ALL").distinct()
                                                onDraftChanged(text)
                                                showMentionPicker = false
                                            }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(AppIcons.AtSign, contentDescription = null, tint = colors.accent, modifier = Modifier.size(14.dp))
                                        Text("所有人", style = MaterialTheme.typography.labelMedium, color = colors.accent, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            items(groupMembers.filter { it.uid != myUid }, key = { it.uid }) { m ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.surfaceSubtle)
                                        .clickable {
                                            text += "${m.displayName} "
                                            pendingMentions = (pendingMentions + m.uid).distinct()
                                            onDraftChanged(text)
                                            showMentionPicker = false
                                        }
                                        .padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AvatarCircle(name = m.displayName, size = 22.dp, avatarUrl = m.user?.avatarUrl)
                                    Text(
                                        text = m.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Reply quote banner
                AnimatedVisibility(
                    visible = state.replyingToMessage != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    state.replyingToMessage?.let { target ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceSubtle.copy(alpha = 0.7f))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(colors.accent)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "引用回复",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = target.content.ifBlank { "[${target.msgType}]" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "取消引用",
                                tint = colors.textTertiary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable { onSetReply(null) }
                            )
                        }
                    }
                }

                // Composer input or Voice recording mode
                if (state.isRecordingVoice) {
                    val pulse = rememberInfiniteTransition(label = "voice_rec")
                    val dotAlpha by pulse.animateFloat(
                        initialValue = 1f,
                        targetValue = 0.25f,
                        animationSpec = infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse),
                        label = "dot_alpha"
                    )
                    val mins = (recordSeconds / 60).toString().padStart(2, '0')
                    val secs = (recordSeconds % 60).toString().padStart(2, '0')
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.surfaceSubtle)
                                .clickable { onCancelVoice() }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text("取消", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                        }
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(colors.danger.copy(alpha = dotAlpha))
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "录音中  $mins:$secs",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.accent)
                                .clickable { onStopVoice() }
                                .padding(horizontal = 16.dp, vertical = 9.dp)
                        ) {
                            Text("发送语音", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    val plusRotation by animateFloatAsState(
                        targetValue = if (showAttachTray) 45f else 0f,
                        animationSpec = tween(180),
                        label = "plus_rot"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(bottom = 2.dp)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (showAttachTray) colors.accentSoft else colors.surfaceSubtle)
                                .clickable(enabled = conv?.dissolved != true) {
                                    showAttachTray = !showAttachTray
                                    showEmoji = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.Add,
                                contentDescription = "附件",
                                tint = if (showAttachTray) colors.accent else colors.textSecondary,
                                modifier = Modifier.size(21.dp).rotate(plusRotation)
                            )
                        }

                        // Pill composer text field with embedded emoji toggle
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp, max = 112.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(colors.surfaceSubtle)
                                .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (text.isEmpty()) {
                                    Text(
                                        text = if (conv?.dissolved == true) "群已解散" else "输入消息…",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = colors.textTertiary,
                                        maxLines = 1
                                    )
                                }
                                BasicTextField(
                                    value = text,
                                    onValueChange = { next ->
                                        if (isGroup && next.length == text.length + 1 && next.endsWith("@")) {
                                            showMentionPicker = true
                                        }
                                        text = next
                                        onDraftChanged(next)
                                    },
                                    enabled = conv?.dissolved != true,
                                    maxLines = 4,
                                    textStyle = TextStyle(
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp
                                    ),
                                    cursorBrush = SolidColor(colors.accent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = conv?.dissolved != true) {
                                        showEmoji = !showEmoji
                                        showAttachTray = false
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AppIcons.SentimentSatisfied,
                                    contentDescription = "表情",
                                    tint = if (showEmoji) colors.accent else colors.textTertiary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        // Morphing Mic / Send button
                        AnimatedContent(
                            targetState = text.isNotBlank(),
                            transitionSpec = {
                                (scaleIn(tween(140)) + fadeIn(tween(120))) togetherWith
                                    (scaleOut(tween(120)) + fadeOut(tween(100)))
                            },
                            label = "send_or_mic",
                            modifier = Modifier.padding(bottom = 2.dp)
                        ) { hasText ->
                            if (hasText) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                        .clickable(enabled = conv?.dissolved != true) {
                                            val toSend = text
                                            val mentions = pendingMentions.takeIf { it.isNotEmpty() }
                                            text = ""
                                            pendingMentions = emptyList()
                                            showMentionPicker = false
                                            onSend(toSend, mentions)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.ArrowUp,
                                        contentDescription = "发送",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(colors.surfaceSubtle)
                                        .clickable(enabled = conv?.dissolved != true) {
                                            onStartVoice()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Mic,
                                        contentDescription = "录音",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Attachment squircle tile tray
                AnimatedVisibility(
                    visible = showAttachTray,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column {
                        HairlineDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surface)
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            AttachTile(
                                icon = AppIcons.Image,
                                label = "图片",
                                tint = colors.accent,
                                bg = colors.accentSoft
                            ) {
                                showAttachTray = false
                                onPickImage()
                            }
                            AttachTile(
                                icon = AppIcons.Videocam,
                                label = "视频",
                                tint = Color(0xFF7C3AED),
                                bg = if (colors.isDark) Color(0xFF2B1D47) else Color(0xFFF3E8FF)
                            ) {
                                showAttachTray = false
                                onPickVideo()
                            }
                            AttachTile(
                                icon = AppIcons.Description,
                                label = "文件",
                                tint = colors.warning,
                                bg = colors.warningSoft
                            ) {
                                showAttachTray = false
                                onPickFile()
                            }
                            if (isGroup) {
                                AttachTile(
                                    icon = AppIcons.AtSign,
                                    label = "提醒成员",
                                    tint = colors.success,
                                    bg = colors.successSoft
                                ) {
                                    showAttachTray = false
                                    showMentionPicker = true
                                }
                            }
                        }
                    }
                }

                // 4x8 Curated Emoji Grid
                AnimatedVisibility(
                    visible = showEmoji,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column {
                        HairlineDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(188.dp)
                                .background(colors.surface)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.SpaceEvenly
                        ) {
                            QuickEmojiList.chunked(8).forEach { rowEmojis ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    rowEmojis.forEach { emoji ->
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    text += emoji
                                                    onDraftChanged(text)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = emoji, fontSize = 23.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Message Long-Press ActionSheet
    menuMessage?.let { msg ->
        val isMine = msg.senderUid == myUid
        val withinRecallWindow = (currentTimeMillis() - msg.createdAt) <= 120_000L
        val canRecall = !msg.msgId.startsWith("local_") && ((isMine && withinRecallWindow) || canAdminRecall)
        val sheetItems = buildList {
            if (msg.msgType.equals("TEXT", ignoreCase = true) && msg.content.isNotBlank()) {
                add(
                    ActionSheetItem("复制文本", AppIcons.Copy) {
                        clipboard.setText(AnnotatedString(msg.content))
                    }
                )
            }
            add(ActionSheetItem("引用回复", AppIcons.Reply) { onSetReply(msg) })
            if (!msg.msgId.startsWith("local_")) {
                add(ActionSheetItem("转发", AppIcons.Forward) { forwardRequest = "SINGLE" to listOf(msg.msgId) })
                add(ActionSheetItem("多选", AppIcons.CheckBox) { onToggleSelect(msg.msgId) })
            }
            if (canRecall) {
                add(ActionSheetItem("撤回消息", AppIcons.Undo) { onRecall(msg.msgId) })
            }
            add(ActionSheetItem("本地删除", AppIcons.DeleteOutline, isDestructive = true) { onDeleteLocal(msg) })
        }
        ActionSheetModal(
            title = if (msg.msgType.equals("TEXT", ignoreCase = true)) msg.content.take(28) else "消息操作",
            onDismiss = { menuMessage = null },
            items = sheetItems
        )
    }

    // Forward Target Sheet
    forwardRequest?.let { (mode, ids) ->
        ForwardTargetDialog(
            mode = mode,
            conversations = state.conversations,
            onDismiss = { forwardRequest = null },
            onConfirm = { targetIds, title ->
                forwardRequest = null
                onForward(mode, ids, targetIds, title)
            }
        )
    }

    // Fullscreen Zoomable Image Viewer
    fullScreenImageUrl?.let { imgUrl ->
        Dialog(
            onDismissRequest = { fullScreenImageUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            var scale by remember(imgUrl) { mutableFloatStateOf(1f) }
            var panX by remember(imgUrl) { mutableFloatStateOf(0f) }
            var panY by remember(imgUrl) { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .pointerInput(imgUrl) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = nextScale
                            if (nextScale > 1f) {
                                panX += pan.x
                                panY += pan.y
                            } else {
                                panX = 0f
                                panY = 0f
                            }
                        }
                    }
                    .clickable { fullScreenImageUrl = null },
                contentAlignment = Alignment.Center
            ) {
                RemoteImage(
                    url = imgUrl,
                    contentDescription = "查看原图",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = panX
                            translationY = panY
                        }
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .clickable { fullScreenImageUrl = null },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppIcons.Close, contentDescription = "关闭", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }

    // Group Read Receipts Bottom Sheet with Segmented Control
    state.selectedMessageReaders?.let { receipt ->
        var readerTab by remember(receipt.seq) { mutableIntStateOf(0) }
        ModalBottomSheet(
            onDismissRequest = onDismissReaders,
            containerColor = colors.surface,
            scrimColor = colors.scrim,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 6.dp)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.hairline)
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp)
            ) {
                Text(
                    text = "消息阅读状态",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${receipt.readCount} / ${receipt.totalRecipients} 位成员已读",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(14.dp))
                YouChatSegmentedControl(
                    options = listOf("已读 (${receipt.readMembers.size})", "未读 (${receipt.unreadMembers.size})"),
                    selectedIndex = readerTab,
                    onSelect = { readerTab = it }
                )
                Spacer(Modifier.height(12.dp))
                val users = if (readerTab == 0) receipt.readMembers else receipt.unreadMembers
                if (users.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (readerTab == 0) "暂无已读成员" else "全部成员已读",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textTertiary
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        itemsIndexed(users, key = { _, u -> u.uid }) { idx, u ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarCircle(name = u.displayName, size = 36.dp, avatarUrl = u.avatarUrl)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = u.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.textPrimary
                                )
                            }
                            if (idx < users.lastIndex) {
                                HairlineDivider(startIndent = 48.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        ConfirmDialog(
            title = "清空聊天记录",
            message = "确认清空当前会话的本地及个人服务端聊天记录吗？",
            confirmText = "清空",
            isDestructive = true,
            onDismiss = { showClearConfirm = false },
            onConfirm = {
                showClearConfirm = false
                onClearHistory()
            }
        )
    }
}

@Composable
private fun AttachTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = YouChatTheme.colors.textSecondary
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleRow(
    message: ChatMessageDto,
    isMine: Boolean,
    isGroup: Boolean,
    isFirstInCluster: Boolean,
    isLastInCluster: Boolean,
    senderName: String,
    senderAvatar: String?,
    isMultiSelect: Boolean,
    isSelected: Boolean,
    playingAudioId: String?,
    readStatusText: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRetry: () -> Unit,
    onImageClick: (String) -> Unit,
    onAudioClick: () -> Unit,
    onVideoClick: () -> Unit,
    onFileClick: () -> Unit,
    onMergedForwardClick: () -> Unit,
    onReadReceiptClick: () -> Unit
) {
    val colors = YouChatTheme.colors
    if (message.recalled || message.msgType.equals("SYSTEM", ignoreCase = true)) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = message.content,
                fontSize = 11.5.sp,
                color = colors.textTertiary,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.surfaceSubtle.copy(alpha = 0.85f))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        return
    }

    val msgKey = message.msgId.ifBlank { message.clientMsgId }
    val isPlaying = playingAudioId == msgKey
    val upperType = message.msgType.uppercase()
    val isImageOnly = upperType == "IMAGE" && message.replyToPreview.isNullOrBlank()
    val isVideoOnly = upperType == "VIDEO" && message.replyToPreview.isNullOrBlank()
    val isFramelessMedia = isImageOnly || isVideoOnly

    val bubbleShape = RoundedCornerShape(
        topStart = if (!isMine && !isFirstInCluster) 7.dp else 18.dp,
        topEnd = if (isMine && !isFirstInCluster) 7.dp else 18.dp,
        bottomStart = if (isMine) 18.dp else if (isLastInCluster) 5.dp else 7.dp,
        bottomEnd = if (!isMine) 18.dp else if (isLastInCluster) 5.dp else 7.dp
    )
    val bubbleFg = if (isMine) colors.bubbleMineText else colors.bubblePeerText
    val showMeta = isLastInCluster || message.localStatus != MessageSendStatus.SENT

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        if (isMultiSelect) {
            CircularCheck(
                checked = isSelected,
                modifier = Modifier.padding(end = 10.dp, top = 8.dp)
            )
        }

        if (!isMine && isGroup) {
            if (isFirstInCluster) {
                AvatarCircle(name = senderName, size = 34.dp, avatarUrl = senderAvatar)
            } else {
                Spacer(Modifier.width(34.dp))
            }
            Spacer(Modifier.width(8.dp))
        }

        Column(horizontalAlignment = if (isMine) Alignment.End else Alignment.Start) {
            if (!isMine && isGroup && isFirstInCluster) {
                Text(
                    text = senderName,
                    fontSize = 11.5.sp,
                    color = colors.textSecondary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 4.dp, bottom = 3.dp)
                )
            }

            Row(verticalAlignment = Alignment.Bottom) {
                if (isMine && message.localStatus == MessageSendStatus.SENDING) {
                    CircularProgressIndicator(
                        strokeWidth = 1.8.dp,
                        color = colors.accent,
                        modifier = Modifier.padding(end = 7.dp, bottom = 6.dp).size(14.dp)
                    )
                }
                if (isMine && message.localStatus == MessageSendStatus.FAILED) {
                    Icon(
                        imageVector = AppIcons.ErrorOutline,
                        contentDescription = "发送失败，点击重试",
                        tint = colors.danger,
                        modifier = Modifier
                            .padding(end = 7.dp, bottom = 4.dp)
                            .size(20.dp)
                            .clickable { onRetry() }
                    )
                }

                val bubbleModifier = if (isFramelessMedia) {
                    Modifier
                        .widthIn(max = 264.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(0.6.dp, colors.hairline, RoundedCornerShape(16.dp))
                } else {
                    val base = Modifier
                        .widthIn(max = 272.dp)
                        .clip(bubbleShape)
                    if (isMine) {
                        base.background(
                            Brush.verticalGradient(listOf(colors.bubbleMineStart, colors.bubbleMineEnd))
                        )
                    } else {
                        base
                            .background(colors.bubblePeer)
                            .border(0.6.dp, colors.hairline, bubbleShape)
                    }
                }

                Column(
                    modifier = bubbleModifier.padding(
                        horizontal = if (isFramelessMedia) 0.dp else if (upperType == "IMAGE") 6.dp else 13.dp,
                        vertical = if (isFramelessMedia) 0.dp else if (upperType == "IMAGE") 6.dp else 9.dp
                    )
                ) {
                    if (!message.replyToPreview.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .padding(bottom = 7.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isMine) Color.White.copy(alpha = 0.16f) else colors.surfaceSubtle
                                )
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (isMine) Color.White.copy(alpha = 0.85f) else colors.accent)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = (message.replyToSenderName?.takeIf { it.isNotBlank() }?.let { "$it: " } ?: "") + message.replyToPreview,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isMine) Color.White.copy(alpha = 0.92f) else colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    when (upperType) {
                        "IMAGE" -> {
                            val thumb = message.thumbnailUrl ?: message.mediaUrl
                            val orig = message.mediaUrl ?: thumb
                            RemoteImage(
                                url = thumb,
                                contentDescription = "图片",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .widthIn(min = 132.dp, max = 224.dp)
                                    .heightIn(min = 110.dp, max = 224.dp)
                                    .clip(RoundedCornerShape(if (isFramelessMedia) 16.dp else 11.dp))
                                    .clickable { if (!orig.isNullOrBlank()) onImageClick(orig) },
                                placeholder = {
                                    Box(
                                        modifier = Modifier.size(160.dp).background(colors.surfaceSubtle),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(AppIcons.Image, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(28.dp))
                                    }
                                }
                            )
                        }
                        "VOICE" -> {
                            VoiceBubbleContent(
                                durationMs = message.mediaDurationMs,
                                isPlaying = isPlaying,
                                isMine = isMine,
                                fg = bubbleFg,
                                onClick = onAudioClick
                            )
                        }
                        "VIDEO" -> {
                            Box(
                                modifier = Modifier
                                    .width(220.dp)
                                    .height(144.dp)
                                    .clip(RoundedCornerShape(if (isFramelessMedia) 16.dp else 11.dp))
                                    .background(Color(0xFF0F172A))
                                    .clickable { onVideoClick() },
                                contentAlignment = Alignment.Center
                            ) {
                                if (!message.thumbnailUrl.isNullOrBlank()) {
                                    RemoteImage(
                                        url = message.thumbnailUrl,
                                        contentDescription = "视频缩略图",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.48f))
                                        .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(AppIcons.PlayArrow, contentDescription = "播放视频", tint = Color.White, modifier = Modifier.size(26.dp))
                                }
                                message.mediaDurationMs?.let { dur ->
                                    Text(
                                        text = formatDurationMs(dur),
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(8.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.Black.copy(alpha = 0.58f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        "FILE" -> {
                            Row(
                                modifier = Modifier
                                    .widthIn(min = 180.dp)
                                    .clickable { onFileClick() },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isMine) Color.White.copy(alpha = 0.2f) else colors.warningSoft
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Description,
                                        contentDescription = null,
                                        tint = if (isMine) Color.White else colors.warning,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = message.fileName ?: message.content.ifBlank { "文件" },
                                        color = bubbleFg,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    val sizeLabel = formatFileSize(message.fileSize)
                                    Text(
                                        text = if (sizeLabel.isNotBlank()) "$sizeLabel · 点击查看" else "点击查看",
                                        color = bubbleFg.copy(alpha = 0.72f),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                        "FORWARD" -> {
                            Column(
                                modifier = Modifier
                                    .widthIn(min = 190.dp)
                                    .clickable { onMergedForwardClick() }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(if (isMine) Color.White.copy(alpha = 0.85f) else colors.accent)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = message.forwardTitle ?: "合并转发的聊天记录",
                                        color = bubbleFg,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = message.content,
                                    color = bubbleFg.copy(alpha = 0.82f),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(8.dp))
                                HorizontalDivider(
                                    thickness = 0.6.dp,
                                    color = if (isMine) Color.White.copy(alpha = 0.22f) else colors.hairline
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = "聊天记录 · 查看详情",
                                    color = bubbleFg.copy(alpha = 0.68f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = message.content,
                                color = bubbleFg,
                                fontSize = 15.sp,
                                lineHeight = 21.sp
                            )
                        }
                    }
                }
            }

            if (showMeta) {
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    if (message.localStatus == MessageSendStatus.FAILED) {
                        Text(
                            text = "发送失败，点击重试",
                            fontSize = 10.5.sp,
                            color = colors.danger,
                            modifier = Modifier.clickable { onRetry() }
                        )
                    } else if (message.localStatus == MessageSendStatus.SENDING) {
                        Text(
                            text = "发送中…",
                            fontSize = 10.5.sp,
                            color = colors.textTertiary
                        )
                    } else {
                        Text(
                            text = formatMessageClock(message.createdAt),
                            fontSize = 10.5.sp,
                            color = colors.textTertiary
                        )
                        if (readStatusText != null) {
                            if (isGroup) {
                                Text(
                                    text = readStatusText,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (readStatusText != "未读") colors.accent else colors.textTertiary,
                                    modifier = Modifier.clickable { onReadReceiptClick() }
                                )
                            } else {
                                val isRead = readStatusText == "已读"
                                Icon(
                                    imageVector = if (isRead) AppIcons.DoneAll else AppIcons.Done,
                                    contentDescription = readStatusText,
                                    tint = if (isRead) colors.accent else colors.textTertiary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val WaveBarHeights = listOf(8, 15, 11, 19, 13, 21, 10, 17, 12, 9, 16, 11)

@Composable
private fun VoiceBubbleContent(
    durationMs: Long?,
    isPlaying: Boolean,
    isMine: Boolean,
    fg: Color,
    onClick: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "voice_wave")
    val wavePhase by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(460, easing = LinearEasing), RepeatMode.Reverse),
        label = "wave_alpha"
    )
    Row(
        modifier = Modifier
            .clickable { onClick() }
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    if (isMine) Color.White.copy(alpha = 0.22f) else YouChatTheme.colors.accentSoft
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) AppIcons.Stop else AppIcons.PlayArrow,
                contentDescription = if (isPlaying) "停止播放" else "播放语音",
                tint = if (isMine) Color.White else YouChatTheme.colors.accent,
                modifier = Modifier.size(16.dp)
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
            modifier = Modifier.height(22.dp)
        ) {
            WaveBarHeights.forEachIndexed { idx, h ->
                val activeAlpha = if (isPlaying) {
                    if (idx % 2 == 0) wavePhase else 1.45f - wavePhase
                } else 0.72f
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height((h * if (isPlaying && idx % 3 == 0) (0.7f + 0.3f * wavePhase) else 1f).dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(fg.copy(alpha = activeAlpha.coerceIn(0.3f, 1f)))
                )
            }
        }
        Text(
            text = formatDurationMs(durationMs),
            color = fg,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium
        )
    }
}
