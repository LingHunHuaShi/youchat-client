package com.zzh.youchat.ui.screen

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zzh.youchat.data.model.ChatMessageDto
import com.zzh.youchat.data.model.MessageSendStatus
import com.zzh.youchat.platform.currentTimeMillis
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.RemoteImage
import com.zzh.youchat.ui.components.formatDurationMs
import com.zzh.youchat.ui.components.formatFileSize
import com.zzh.youchat.ui.components.formatTimestamp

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
    var forwardRequest by remember { mutableStateOf<Pair<String, List<String>>?>(null) } // mode to msgIds
    var fullScreenImageUrl by remember { mutableStateOf<String?>(null) }
    var showMentionPicker by remember { mutableStateOf(false) }
    var pendingMentions by remember(conversationId) { mutableStateOf(listOf<String>()) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val quickEmojis = listOf("😀", "😂", "😍", "🤔", "👍", "🙏", "🎉", "❤️", "😭", "🔥", "👌", "🤝")

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && listState.firstVisibleItemIndex >= (messages.size - 5).coerceAtLeast(0)) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }
    LaunchedEffect(Unit) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.size - 1)
        }
    }
    LaunchedEffect(searchQuery) {
        if (showSearchBar) onSearchInChat(searchQuery)
    }

    Scaffold(
        topBar = {
            if (isMultiSelect) {
                TopAppBar(
                    title = { Text("已选 ${state.multiSelectMessageIds.size} 条") },
                    navigationIcon = {
                        IconButton(onClick = onClearSelection) {
                            Icon(AppIcons.Close, contentDescription = "取消多选")
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = titleName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = when {
                                typingUsers.isNotEmpty() -> if (isGroup) "${typingUsers.first()} 正在输入..." else "对方正在输入..."
                                isGroup -> "${conv?.memberCount?.takeIf { it > 0 } ?: groupMembers.size} 人" + if (isMuted) " · 已免打扰" else ""
                                conv?.peer?.online == true -> if (isMuted) "在线 · 已免打扰" else "在线"
                                conv?.peer?.online == false -> if (isMuted) "离线 · 已免打扰" else "离线"
                                isMuted -> "已免打扰"
                                else -> ""
                            }
                            if (subtitle.isNotEmpty()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (typingUsers.isNotEmpty()) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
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
                        IconButton(onClick = { showSearchBar = !showSearchBar; if (!showSearchBar) searchQuery = "" }) {
                            Icon(AppIcons.Search, contentDescription = "搜索消息")
                        }
                        if (isGroup && gid != null) {
                            IconButton(onClick = { onOpenGroupDetail(gid) }) {
                                Icon(AppIcons.Group, contentDescription = "群详情")
                            }
                        }
                        Box {
                            IconButton(onClick = { showTopMenu = true }) {
                                Icon(AppIcons.MoreVert, contentDescription = "更多")
                            }
                            DropdownMenu(expanded = showTopMenu, onDismissRequest = { showTopMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (isMuted) "取消免打扰" else "消息免打扰") },
                                    onClick = { showTopMenu = false; onToggleMute() }
                                )
                                DropdownMenuItem(
                                    text = { Text("清空聊天记录") },
                                    onClick = { showTopMenu = false; showClearConfirm = true }
                                )
                            }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            if (showSearchBar) {
                Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("搜索本会话历史消息") },
                            singleLine = true,
                            leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(AppIcons.Close, contentDescription = "清除")
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (searchQuery.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "本地匹配 ${state.inChatSearchResults.size} 条",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyColumn(modifier = Modifier.heightIn(max = 160.dp)) {
                                items(state.inChatSearchResults, key = { it.message.clientMsgId.ifBlank { it.message.msgId } }) { hit ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val idx = messages.indexOfFirst { it.msgId == hit.message.msgId }
                                                showSearchBar = false
                                                searchQuery = ""
                                                if (idx >= 0) {
                                                    // scroll handled via target
                                                }
                                            }
                                            .padding(vertical = 6.dp)
                                    ) {
                                        Text(
                                            hit.message.content,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            formatTimestamp(hit.message.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }
            }

            if (state.uploadingMedia) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (conv?.dissolved == true) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("该群聊已解散，无法发送新消息", color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.labelMedium)
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (hasMoreHistory && messages.isNotEmpty()) {
                    item(key = "load_older") {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            TextButton(onClick = onLoadOlder) {
                                Text("加载更多历史消息")
                            }
                        }
                    }
                }

                if (messages.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("发送第一条消息开始对话吧", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    items(messages, key = { it.clientMsgId.ifBlank { it.msgId } }) { msg ->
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

                        MessageRow(
                            message = msg,
                            isMine = isMine,
                            isGroup = isGroup,
                            senderName = senderName,
                            senderAvatar = senderAvatar,
                            isMultiSelect = isMultiSelect,
                            isSelected = isSelected,
                            playingAudioId = state.playingAudioId,
                            readStatusText = readStatusText,
                            onClick = {
                                if (isMultiSelect && !msg.recalled && msg.msgType != "SYSTEM") {
                                    onToggleSelect(msg.msgId)
                                }
                            },
                            onLongClick = {
                                if (!msg.recalled && msg.msgType != "SYSTEM") {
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

            if (isMultiSelect) {
                Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TextButton(onClick = {
                            forwardRequest = "SINGLE" to state.multiSelectMessageIds.toList()
                        }) { Text("逐条转发") }
                        TextButton(onClick = {
                            forwardRequest = "MERGED" to state.multiSelectMessageIds.toList()
                        }) { Text("合并转发") }
                        TextButton(onClick = onDeleteSelectedLocal) {
                            Text("本地删除", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            } else {
                // Mention picker popup
                if (showMentionPicker && isGroup) {
                    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.heightIn(max = 180.dp).padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("选择提醒成员", style = MaterialTheme.typography.labelLarge)
                                IconButton(onClick = { showMentionPicker = false }) {
                                    Icon(AppIcons.Close, contentDescription = "关闭", modifier = Modifier.size(18.dp))
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (canAdminRecall) {
                                    item {
                                        AssistChip(
                                            onClick = {
                                                text += "所有人 "
                                                pendingMentions = (pendingMentions + "ALL").distinct()
                                                onDraftChanged(text)
                                                showMentionPicker = false
                                            },
                                            label = { Text("@所有人") }
                                        )
                                    }
                                }
                                items(groupMembers.filter { it.uid != myUid }, key = { it.uid }) { m ->
                                    AssistChip(
                                        onClick = {
                                            text += "${m.displayName} "
                                            pendingMentions = (pendingMentions + m.uid).distinct()
                                            onDraftChanged(text)
                                            showMentionPicker = false
                                        },
                                        label = { Text("@${m.displayName}") }
                                    )
                                }
                            }
                        }
                    }
                }

                // Reply banner
                state.replyingToMessage?.let { target ->
                    Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(AppIcons.Reply, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "引用：${target.content.ifBlank { "[${target.msgType}]" }}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onSetReply(null) }) {
                                Icon(AppIcons.Close, contentDescription = "取消引用", modifier = Modifier.size(16.dp))
                            }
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

                if (showAttachTray) {
                    Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            AttachOption(AppIcons.Image, "图片") {
                                showAttachTray = false
                                onPickImage()
                            }
                            AttachOption(AppIcons.Videocam, "视频") {
                                showAttachTray = false
                                onPickVideo()
                            }
                            AttachOption(AppIcons.Description, "文件") {
                                showAttachTray = false
                                onPickFile()
                            }
                            if (isGroup) {
                                AttachOption(AppIcons.Group, "@成员") {
                                    showAttachTray = false
                                    showMentionPicker = true
                                }
                            }
                        }
                    }
                }

                // Composer
                Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                    if (state.isRecordingVoice) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = onCancelVoice) {
                                Text("取消录音", color = MaterialTheme.colorScheme.error)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error))
                                Text("正在录音...", style = MaterialTheme.typography.bodyMedium)
                            }
                            Button(onClick = onStopVoice) {
                                Icon(AppIcons.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("发送语音")
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            IconButton(onClick = { showAttachTray = !showAttachTray; showEmoji = false }) {
                                Icon(AppIcons.AttachFile, contentDescription = "附件")
                            }
                            IconButton(onClick = { showEmoji = !showEmoji; showAttachTray = false }) {
                                Icon(AppIcons.SentimentSatisfied, contentDescription = "表情")
                            }
                            OutlinedTextField(
                                value = text,
                                onValueChange = { next ->
                                    if (isGroup && next.length == text.length + 1 && next.endsWith("@")) {
                                        showMentionPicker = true
                                    }
                                    text = next
                                    onDraftChanged(next)
                                },
                                placeholder = { Text(if (conv?.dissolved == true) "群已解散" else "输入消息...") },
                                enabled = conv?.dissolved != true,
                                maxLines = 4,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(4.dp))
                            if (text.isBlank()) {
                                IconButton(
                                    enabled = conv?.dissolved != true,
                                    onClick = onStartVoice
                                ) {
                                    Icon(AppIcons.Mic, contentDescription = "录音")
                                }
                            } else {
                                FilledIconButton(
                                    enabled = conv?.dissolved != true,
                                    onClick = {
                                        val toSend = text
                                        val mentions = pendingMentions.takeIf { it.isNotEmpty() }
                                        text = ""
                                        pendingMentions = emptyList()
                                        showMentionPicker = false
                                        onSend(toSend, mentions)
                                    }
                                ) {
                                    Icon(AppIcons.Send, contentDescription = "发送")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Message context menu
    menuMessage?.let { msg ->
        val isMine = msg.senderUid == myUid
        val withinRecallWindow = (currentTimeMillis() - msg.createdAt) <= 120_000L
        val canRecall = !msg.msgId.startsWith("local_") && ((isMine && withinRecallWindow) || canAdminRecall)
        AlertDialog(
            onDismissRequest = { menuMessage = null },
            title = { Text("消息操作") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(onClick = { onSetReply(msg); menuMessage = null }, modifier = Modifier.fillMaxWidth()) {
                        Icon(AppIcons.Reply, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("引用回复")
                    }
                    if (!msg.msgId.startsWith("local_")) {
                        TextButton(
                            onClick = { forwardRequest = "SINGLE" to listOf(msg.msgId); menuMessage = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(AppIcons.Forward, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("转发")
                        }
                        TextButton(
                            onClick = { onToggleSelect(msg.msgId); menuMessage = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(AppIcons.CheckBox, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("多选")
                        }
                    }
                    if (canRecall) {
                        TextButton(
                            onClick = { onRecall(msg.msgId); menuMessage = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("撤回消息")
                        }
                    }
                    TextButton(
                        onClick = { onDeleteLocal(msg); menuMessage = null },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("本地删除", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { menuMessage = null }) { Text("关闭") }
            }
        )
    }

    // Forward target dialog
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

    // Fullscreen image viewer
    fullScreenImageUrl?.let { imgUrl ->
        Dialog(
            onDismissRequest = { fullScreenImageUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { fullScreenImageUrl = null },
                contentAlignment = Alignment.Center
            ) {
                RemoteImage(
                    url = imgUrl,
                    contentDescription = "查看原图",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    // Group read receipt bottom sheet
    state.selectedMessageReaders?.let { receipt ->
        ModalBottomSheet(onDismissRequest = onDismissReaders) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "消息阅读详情（${receipt.readCount}/${receipt.totalRecipients} 已读）",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(10.dp))
                Text("已读 (${receipt.readMembers.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                receipt.readMembers.forEach { u ->
                    Row(modifier = Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        AvatarCircle(name = u.displayName, size = 32.dp, avatarUrl = u.avatarUrl)
                        Spacer(Modifier.width(10.dp))
                        Text(u.displayName, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("未读 (${receipt.unreadMembers.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                receipt.unreadMembers.forEach { u ->
                    Row(modifier = Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        AvatarCircle(name = u.displayName, size = 32.dp, avatarUrl = u.avatarUrl)
                        Spacer(Modifier.width(10.dp))
                        Text(u.displayName, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空聊天记录") },
            text = { Text("确认清空当前会话的本地及个人服务端聊天记录吗？") },
            confirmButton = {
                TextButton(onClick = { showClearConfirm = false; onClearHistory() }) {
                    Text("清空", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun AttachOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }.padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(
    message: ChatMessageDto,
    isMine: Boolean,
    isGroup: Boolean,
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
    if (message.recalled || message.msgType.equals("SYSTEM", ignoreCase = true)) {
        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        return
    }

    val msgKey = message.msgId.ifBlank { message.clientMsgId }
    val isPlaying = playingAudioId == msgKey
    val bubbleBg = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val bubbleFg = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        if (isMultiSelect) {
            Icon(
                imageVector = if (isSelected) AppIcons.CheckBox else AppIcons.CheckBoxOutlineBlank,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 6.dp, top = 8.dp).size(20.dp)
            )
        }
        if (!isMine && isGroup) {
            AvatarCircle(name = senderName, size = 34.dp, avatarUrl = senderAvatar)
            Spacer(Modifier.width(8.dp))
        }
        Column(horizontalAlignment = if (isMine) Alignment.End else Alignment.Start) {
            if (!isMine && isGroup) {
                Text(
                    text = senderName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                Column(
                    modifier = Modifier
                        .widthIn(max = 270.dp)
                        .clip(
                            RoundedCornerShape(
                                topStart = 16.dp,
                                topEnd = 16.dp,
                                bottomStart = if (isMine) 16.dp else 4.dp,
                                bottomEnd = if (isMine) 4.dp else 16.dp
                            )
                        )
                        .background(bubbleBg)
                        .padding(
                            horizontal = if (message.msgType == "IMAGE") 6.dp else 12.dp,
                            vertical = if (message.msgType == "IMAGE") 6.dp else 9.dp
                        )
                ) {
                    if (!message.replyToPreview.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(bubbleFg.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = (message.replyToSenderName?.takeIf { it.isNotBlank() }?.let { "$it: " } ?: "") + message.replyToPreview,
                                style = MaterialTheme.typography.labelSmall,
                                color = bubbleFg.copy(alpha = 0.9f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    when (message.msgType.uppercase()) {
                        "IMAGE" -> {
                            val thumb = message.thumbnailUrl ?: message.mediaUrl
                            val orig = message.mediaUrl ?: thumb
                            RemoteImage(
                                url = thumb,
                                contentDescription = "图片",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .widthIn(min = 120.dp, max = 210.dp)
                                    .heightIn(min = 100.dp, max = 210.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { if (!orig.isNullOrBlank()) onImageClick(orig) },
                                placeholder = {
                                    Box(
                                        modifier = Modifier.size(140.dp).background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(AppIcons.Image, contentDescription = null)
                                    }
                                }
                            )
                        }
                        "VOICE" -> {
                            Row(
                                modifier = Modifier.clickable { onAudioClick() }.padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) AppIcons.Stop else AppIcons.PlayArrow,
                                    contentDescription = if (isPlaying) "停止播放" else "播放语音",
                                    tint = bubbleFg
                                )
                                Text(
                                    text = formatDurationMs(message.mediaDurationMs),
                                    color = bubbleFg,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        "VIDEO" -> {
                            Box(
                                modifier = Modifier
                                    .width(200.dp)
                                    .height(130.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black.copy(alpha = 0.6f))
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
                                    modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(AppIcons.PlayArrow, contentDescription = "播放视频", tint = Color.White)
                                }
                                message.mediaDurationMs?.let { dur ->
                                    Text(
                                        text = formatDurationMs(dur),
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(6.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color.Black.copy(alpha = 0.6f))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        "FILE" -> {
                            Row(
                                modifier = Modifier.clickable { onFileClick() },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(AppIcons.Description, contentDescription = null, tint = bubbleFg, modifier = Modifier.size(32.dp))
                                Column {
                                    Text(
                                        text = message.fileName ?: message.content.ifBlank { "文件" },
                                        color = bubbleFg,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatFileSize(message.fileSize),
                                        color = bubbleFg.copy(alpha = 0.78f),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                        "FORWARD" -> {
                            Column(
                                modifier = Modifier.clickable { onMergedForwardClick() },
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(AppIcons.Forward, contentDescription = null, tint = bubbleFg, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = message.forwardTitle ?: "合并转发的聊天记录",
                                        color = bubbleFg,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = message.content,
                                    color = bubbleFg.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "点击查看详情",
                                    color = bubbleFg.copy(alpha = 0.7f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = message.content,
                                color = bubbleFg,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = when (message.localStatus) {
                        MessageSendStatus.SENDING -> "发送中..."
                        MessageSendStatus.FAILED -> "发送失败（点击红标重试）"
                        MessageSendStatus.SENT -> formatTimestamp(message.createdAt)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (message.localStatus == MessageSendStatus.FAILED) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (readStatusText != null && message.localStatus == MessageSendStatus.SENT) {
                    Text(
                        text = readStatusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (readStatusText != "未读") MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable(enabled = isGroup) { onReadReceiptClick() }
                    )
                }
            }
        }
    }
}
