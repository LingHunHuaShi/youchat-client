package com.zzh.youchat.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zzh.youchat.data.model.GroupMemberDto
import com.zzh.youchat.platform.PlatformMediaController
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.AvatarCropDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailScreen(
    gid: String,
    state: YouChatUiState,
    mediaController: PlatformMediaController,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onUpdateGroup: (name: String?, notice: String?, joinApproval: Boolean?) -> Unit,
    onUploadAvatar: (ByteArray) -> Unit,
    onInviteMembers: (List<String>) -> Unit,
    onHandleRequest: (requestId: String, action: String) -> Unit,
    onKickMember: (targetUid: String) -> Unit,
    onUpdateRole: (targetUid: String, role: String) -> Unit,
    onTransferOwner: (newOwnerUid: String) -> Unit,
    onUpdateMyNickname: (String) -> Unit,
    onClearHistory: () -> Unit,
    onLeaveGroup: () -> Unit,
    onDissolveGroup: () -> Unit
) {
    LaunchedEffect(gid) { onRefresh() }

    val myUid = state.session?.uid.orEmpty()
    val group = state.groups.find { it.gid == gid }
    val members = state.groupMembersByGid[gid].orEmpty()
    val requests = state.groupRequestsByGid[gid].orEmpty().filter { it.status == "PENDING" }
    val myMember = members.find { it.uid == myUid }
    val myRole = myMember?.role ?: group?.myRole ?: "MEMBER"
    val isOwner = myRole == "OWNER"
    val isAdmin = myRole == "ADMIN" || isOwner

    var cropSourceBytes by remember { mutableStateOf<ByteArray?>(null) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var showNicknameDialog by remember { mutableStateOf(false) }
    var selectedMember by remember { mutableStateOf<GroupMemberDto?>(null) }
    var confirmAction by remember { mutableStateOf<String?>(null) } // "LEAVE" | "DISSOLVE" | "CLEAR"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("群聊详情 (${members.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(AppIcons.Refresh, contentDescription = "刷新")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.clickable(enabled = isAdmin) {
                                mediaController.pickImage { media ->
                                    if (media != null) cropSourceBytes = media.bytes
                                }
                            }
                        ) {
                            AvatarCircle(
                                name = group?.groupName ?: gid,
                                size = 60.dp,
                                avatarUrl = group?.avatarUrl
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group?.groupName ?: gid,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "群ID: $gid · ${members.size}人",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isAdmin) {
                                Text(
                                    text = "点击头像可裁剪更换群头像",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (isAdmin) {
                            IconButton(onClick = { showEditDialog = true }) {
                                Icon(AppIcons.Edit, contentDescription = "编辑群信息")
                            }
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("群公告", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = group?.groupNotice?.takeIf { it.isNotBlank() } ?: "暂无群公告",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (isAdmin) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("入群需要审批", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = group?.joinApprovalRequired == true,
                                    onCheckedChange = { onUpdateGroup(null, null, it) }
                                )
                            }
                        }
                    }
                }
            }

            if (isAdmin && requests.isNotEmpty()) {
                item {
                    Text(
                        text = "待处理入群申请 (${requests.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                items(requests, key = { it.requestId }) { req ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarCircle(
                                name = req.applicant?.displayName ?: req.applicantUid,
                                size = 40.dp,
                                avatarUrl = req.applicant?.avatarUrl
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(req.applicant?.displayName ?: req.applicantUid, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = req.reason?.takeIf { it.isNotBlank() } ?: "申请加入群聊",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { onHandleRequest(req.requestId, "REJECT") }) {
                                Text("拒绝", color = MaterialTheme.colorScheme.error)
                            }
                            Button(onClick = { onHandleRequest(req.requestId, "APPROVE") }) {
                                Text("同意")
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("群成员 (${members.size})", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { showInviteDialog = true }) {
                        Icon(AppIcons.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("邀请好友")
                    }
                }
            }

            items(members, key = { it.uid }) { m ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (m.uid != myUid && (isOwner || (isAdmin && m.role == "MEMBER"))) {
                                selectedMember = m
                            }
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarCircle(
                        name = m.displayName,
                        size = 42.dp,
                        online = m.user?.online,
                        avatarUrl = m.user?.avatarUrl
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(m.displayName, style = MaterialTheme.typography.bodyLarge)
                            if (m.role == "OWNER" || m.role == "ADMIN") {
                                Text(
                                    text = if (m.role == "OWNER") "群主" else "管理员",
                                    fontSize = 10.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (m.role == "OWNER") Color(0xFFE65100) else MaterialTheme.colorScheme.primary)
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Text(
                            text = if (m.uid == myUid) "我 · ${m.uid}" else m.uid,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(start = 54.dp))
            }

            item {
                ListItem(
                    headlineContent = { Text("我在本群的昵称") },
                    supportingContent = { Text(myMember?.nicknameInGroup?.takeIf { it.isNotBlank() } ?: "未设置") },
                    leadingContent = { Icon(AppIcons.Edit, contentDescription = null) },
                    modifier = Modifier.clickable { showNicknameDialog = true }
                )
                HorizontalDivider()
                ListItem(
                    headlineContent = { Text("清空聊天记录") },
                    leadingContent = { Icon(AppIcons.DeleteOutline, contentDescription = null) },
                    modifier = Modifier.clickable { confirmAction = "CLEAR" }
                )
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))
                if (isOwner) {
                    Button(
                        onClick = { confirmAction = "DISSOLVE" },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("解散群聊")
                    }
                } else {
                    Button(
                        onClick = { confirmAction = "LEAVE" },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(AppIcons.ExitToApp, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("退出群聊")
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    cropSourceBytes?.let { bytes ->
        AvatarCropDialog(
            imageBytes = bytes,
            title = "裁剪群头像",
            onDismiss = { cropSourceBytes = null },
            onConfirm = { cropped ->
                cropSourceBytes = null
                onUploadAvatar(cropped)
            }
        )
    }

    if (showEditDialog) {
        var name by remember(group?.groupName) { mutableStateOf(group?.groupName.orEmpty()) }
        var notice by remember(group?.groupNotice) { mutableStateOf(group?.groupNotice.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("编辑群资料") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("群名称") }, singleLine = true)
                    OutlinedTextField(value = notice, onValueChange = { notice = it }, label = { Text("群公告") }, maxLines = 4)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateGroup(name, notice, null)
                    showEditDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("取消") }
            }
        )
    }

    if (showNicknameDialog) {
        var nick by remember(myMember?.nicknameInGroup) { mutableStateOf(myMember?.nicknameInGroup.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showNicknameDialog = false },
            title = { Text("设置群昵称") },
            text = {
                OutlinedTextField(value = nick, onValueChange = { nick = it }, label = { Text("群昵称") }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateMyNickname(nick)
                    showNicknameDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showNicknameDialog = false }) { Text("取消") }
            }
        )
    }

    if (showInviteDialog) {
        val existingUids = members.map { it.uid }.toSet()
        val candidates = state.contacts.filterNot { existingUids.contains(it.contactId) }
        var chosen by remember { mutableStateOf(setOf<String>()) }
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = { Text("邀请好友入群") },
            text = {
                if (candidates.isEmpty()) {
                    Text("所有好友已在群中")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                        items(candidates, key = { it.contactId }) { c ->
                            val ck = chosen.contains(c.contactId)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        chosen = if (ck) chosen - c.contactId else chosen + c.contactId
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (ck) AppIcons.CheckBox else AppIcons.CheckBoxOutlineBlank,
                                    contentDescription = null,
                                    tint = if (ck) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(c.displayName)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = chosen.isNotEmpty(),
                    onClick = {
                        onInviteMembers(chosen.toList())
                        showInviteDialog = false
                    }
                ) { Text("邀请(${chosen.size})") }
            },
            dismissButton = {
                TextButton(onClick = { showInviteDialog = false }) { Text("取消") }
            }
        )
    }

    selectedMember?.let { target ->
        AlertDialog(
            onDismissRequest = { selectedMember = null },
            title = { Text("管理成员：${target.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isOwner) {
                        val nextRole = if (target.role == "ADMIN") "MEMBER" else "ADMIN"
                        val roleLabel = if (target.role == "ADMIN") "取消管理员" else "设为管理员"
                        OutlinedButton(
                            onClick = {
                                onUpdateRole(target.uid, nextRole)
                                selectedMember = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(AppIcons.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(roleLabel)
                        }
                        OutlinedButton(
                            onClick = {
                                onTransferOwner(target.uid)
                                selectedMember = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("转让群主给 TA")
                        }
                    }
                    Button(
                        onClick = {
                            onKickMember(target.uid)
                            selectedMember = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("移出群聊")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { selectedMember = null }) { Text("关闭") }
            }
        )
    }

    confirmAction?.let { act ->
        val (title, body, btnLabel) = when (act) {
            "DISSOLVE" -> Triple("解散群聊", "解散后所有成员将无法继续发送消息，确认解散吗？", "解散")
            "LEAVE" -> Triple("退出群聊", "确认退出该群聊吗？", "退出")
            else -> Triple("清空记录", "确认清空本机和你的服务端会话聊天记录吗？", "清空")
        }
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = { Text(title) },
            text = { Text(body) },
            confirmButton = {
                TextButton(onClick = {
                    confirmAction = null
                    when (act) {
                        "DISSOLVE" -> onDissolveGroup()
                        "LEAVE" -> onLeaveGroup()
                        "CLEAR" -> onClearHistory()
                    }
                }) { Text(btnLabel, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmAction = null }) { Text("取消") }
            }
        )
    }
}
