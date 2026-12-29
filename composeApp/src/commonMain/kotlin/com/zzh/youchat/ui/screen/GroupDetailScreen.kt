package com.zzh.youchat.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zzh.youchat.data.model.GroupMemberDto
import com.zzh.youchat.platform.PlatformMediaController
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.ActionSheetItem
import com.zzh.youchat.ui.components.ActionSheetModal
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.AvatarCropDialog
import com.zzh.youchat.ui.components.CircularCheck
import com.zzh.youchat.ui.components.ConfirmDialog
import com.zzh.youchat.ui.components.HairlineDivider
import com.zzh.youchat.ui.components.SectionCard
import com.zzh.youchat.ui.components.SectionHeader
import com.zzh.youchat.ui.components.SettingsRow
import com.zzh.youchat.ui.components.SettingsSwitchRow
import com.zzh.youchat.ui.components.StatusPill
import com.zzh.youchat.ui.components.YouChatIconButton
import com.zzh.youchat.ui.components.YouChatPrimaryButton
import com.zzh.youchat.ui.components.YouChatSecondaryButton
import com.zzh.youchat.ui.components.YouChatTextField
import com.zzh.youchat.ui.components.YouChatTopBar
import com.zzh.youchat.ui.theme.YouChatTheme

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
    val colors = YouChatTheme.colors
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        YouChatTopBar(
            title = "群聊详情",
            subtitle = "${members.size} 位成员",
            onBack = onBack,
            actions = {
                YouChatIconButton(
                    icon = AppIcons.Refresh,
                    contentDescription = "刷新",
                    size = 34.dp,
                    iconSize = 18.dp,
                    containerColor = Color.Transparent,
                    contentColor = colors.textSecondary,
                    onClick = onRefresh
                )
            }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Group Hero Card
            item(key = "hero") {
                SectionCard(cornerRadius = 20.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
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
                                size = 64.dp,
                                avatarUrl = group?.avatarUrl,
                                isGroup = true,
                                showEditBadge = isAdmin
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group?.groupName ?: gid,
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "群 ID: $gid · ${members.size} 位成员",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary
                            )
                            if (isAdmin) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "点击头像可裁剪更换群头像",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent
                                )
                            }
                        }
                        if (isAdmin) {
                            YouChatIconButton(
                                icon = AppIcons.Edit,
                                contentDescription = "编辑群信息",
                                size = 34.dp,
                                iconSize = 17.dp,
                                containerColor = colors.surfaceSubtle,
                                contentColor = colors.textPrimary,
                                onClick = { showEditDialog = true }
                            )
                        }
                    }
                }
            }

            // Announcement & approval switch
            item(key = "notice") {
                SectionCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "群公告",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accent
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = group?.groupNotice?.takeIf { it.isNotBlank() } ?: "暂无群公告",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (group?.groupNotice.isNullOrBlank()) colors.textTertiary else colors.textPrimary
                        )
                    }
                    if (isAdmin) {
                        HairlineDivider()
                        SettingsSwitchRow(
                            title = "入群审批",
                            subtitle = "开启后新成员需经群主或管理员审核",
                            checked = group?.joinApprovalRequired == true,
                            onCheckedChange = { onUpdateGroup(null, null, it) }
                        )
                    }
                }
            }

            // Pending Join Requests (Admin / Owner)
            if (isAdmin && requests.isNotEmpty()) {
                item(key = "requests") {
                    Column {
                        SectionHeader("待处理入群申请 · ${requests.size}")
                        Spacer(Modifier.height(4.dp))
                        SectionCard {
                            requests.forEachIndexed { idx, req ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarCircle(
                                        name = req.applicant?.displayName ?: req.applicantUid,
                                        size = 42.dp,
                                        avatarUrl = req.applicant?.avatarUrl
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = req.applicant?.displayName ?: req.applicantUid,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = req.reason?.takeIf { it.isNotBlank() } ?: "申请加入群聊",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    YouChatSecondaryButton(
                                        text = "拒绝",
                                        height = 32.dp,
                                        onClick = { onHandleRequest(req.requestId, "REJECT") }
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    YouChatPrimaryButton(
                                        text = "同意",
                                        height = 32.dp,
                                        onClick = { onHandleRequest(req.requestId, "APPROVE") }
                                    )
                                }
                                if (idx < requests.lastIndex) {
                                    HairlineDivider(startIndent = 68.dp)
                                }
                            }
                        }
                    }
                }
            }

            // Members Section
            item(key = "members") {
                Column {
                    SectionHeader(
                        title = "群成员 · ${members.size}",
                        trailing = {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.accentSoft)
                                    .clickable { showInviteDialog = true }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(AppIcons.PersonAdd, contentDescription = null, tint = colors.accent, modifier = Modifier.size(13.dp))
                                    Text(
                                        text = "邀请好友",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.accent
                                    )
                                }
                            }
                        }
                    )
                    Spacer(Modifier.height(4.dp))
                    SectionCard {
                        members.forEachIndexed { idx, m ->
                            val canManage = m.uid != myUid && (isOwner || (isAdmin && m.role == "MEMBER"))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = canManage) { selectedMember = m }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = m.displayName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (m.role == "OWNER") {
                                            StatusPill("群主", colors.warning, colors.warningSoft)
                                        } else if (m.role == "ADMIN") {
                                            StatusPill("管理员", colors.accent, colors.accentSoft)
                                        }
                                    }
                                    Text(
                                        text = if (m.uid == myUid) "我 · ${m.uid}" else m.uid,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (canManage) {
                                    Icon(
                                        imageVector = AppIcons.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (idx < members.lastIndex) {
                                HairlineDivider(startIndent = 68.dp)
                            }
                        }
                    }
                }
            }

            // Preferences Card
            item(key = "prefs") {
                SectionCard {
                    SettingsRow(
                        title = "我在本群的昵称",
                        icon = AppIcons.Edit,
                        iconTint = colors.accent,
                        iconBg = colors.accentSoft,
                        value = myMember?.nicknameInGroup?.takeIf { it.isNotBlank() } ?: "未设置",
                        onClick = { showNicknameDialog = true }
                    )
                    HairlineDivider(startIndent = 62.dp)
                    SettingsRow(
                        title = "清空聊天记录",
                        icon = AppIcons.DeleteOutline,
                        iconTint = colors.danger,
                        iconBg = colors.dangerSoft,
                        onClick = { confirmAction = "CLEAR" }
                    )
                }
            }

            // Danger Card
            item(key = "danger") {
                SectionCard {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { confirmAction = if (isOwner) "DISSOLVE" else "LEAVE" }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!isOwner) {
                                Icon(AppIcons.ExitToApp, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                            }
                            Text(
                                text = if (isOwner) "解散群聊" else "退出群聊",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.danger
                            )
                        }
                    }
                }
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
        Dialog(
            onDismissRequest = { showEditDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                shape = RoundedCornerShape(22.dp),
                color = colors.surface,
                border = BorderStroke(0.6.dp, colors.hairline)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("编辑群资料", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                    YouChatTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = "群名称",
                        singleLine = true
                    )
                    YouChatTextField(
                        value = notice,
                        onValueChange = { notice = it },
                        label = "群公告",
                        singleLine = false,
                        maxLines = 4
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        YouChatSecondaryButton(text = "取消", onClick = { showEditDialog = false }, height = 44.dp, modifier = Modifier.weight(1f))
                        YouChatPrimaryButton(
                            text = "保存",
                            enabled = name.isNotBlank(),
                            onClick = {
                                onUpdateGroup(name, notice, null)
                                showEditDialog = false
                            },
                            height = 44.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (showNicknameDialog) {
        var nick by remember(myMember?.nicknameInGroup) { mutableStateOf(myMember?.nicknameInGroup.orEmpty()) }
        Dialog(
            onDismissRequest = { showNicknameDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                shape = RoundedCornerShape(22.dp),
                color = colors.surface,
                border = BorderStroke(0.6.dp, colors.hairline)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("设置群昵称", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                    YouChatTextField(
                        value = nick,
                        onValueChange = { nick = it },
                        label = "我在本群的昵称",
                        placeholder = "留空则使用默认昵称",
                        singleLine = true
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        YouChatSecondaryButton(text = "取消", onClick = { showNicknameDialog = false }, height = 44.dp, modifier = Modifier.weight(1f))
                        YouChatPrimaryButton(
                            text = "保存",
                            onClick = {
                                onUpdateMyNickname(nick)
                                showNicknameDialog = false
                            },
                            height = 44.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (showInviteDialog) {
        val existingUids = members.map { it.uid }.toSet()
        val candidates = state.contacts.filterNot { existingUids.contains(it.contactId) }
        var chosen by remember { mutableStateOf(setOf<String>()) }
        Dialog(
            onDismissRequest = { showInviteDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                shape = RoundedCornerShape(22.dp),
                color = colors.surface,
                border = BorderStroke(0.6.dp, colors.hairline)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("邀请好友入群", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                    if (candidates.isEmpty()) {
                        Text(
                            text = "所有好友已在群中",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surfaceSubtle)
                        ) {
                            itemsIndexed(candidates, key = { _, c -> c.contactId }) { idx, c ->
                                val ck = chosen.contains(c.contactId)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            chosen = if (ck) chosen - c.contactId else chosen + c.contactId
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularCheck(checked = ck)
                                    Spacer(Modifier.width(12.dp))
                                    AvatarCircle(name = c.displayName, size = 34.dp, avatarUrl = c.user?.avatarUrl)
                                    Spacer(Modifier.width(10.dp))
                                    Text(c.displayName, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                }
                                if (idx < candidates.lastIndex) {
                                    HairlineDivider(startIndent = 92.dp)
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        YouChatSecondaryButton(text = "取消", onClick = { showInviteDialog = false }, height = 44.dp, modifier = Modifier.weight(1f))
                        YouChatPrimaryButton(
                            text = if (chosen.isEmpty()) "邀请" else "邀请 (${chosen.size})",
                            enabled = chosen.isNotEmpty(),
                            onClick = {
                                onInviteMembers(chosen.toList())
                                showInviteDialog = false
                            },
                            height = 44.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    selectedMember?.let { target ->
        val sheetItems = buildList {
            if (isOwner) {
                val nextRole = if (target.role == "ADMIN") "MEMBER" else "ADMIN"
                val roleLabel = if (target.role == "ADMIN") "取消管理员" else "设为管理员"
                add(ActionSheetItem(roleLabel, AppIcons.Star) { onUpdateRole(target.uid, nextRole) })
                add(ActionSheetItem("转让群主给 TA", AppIcons.Person) { onTransferOwner(target.uid) })
            }
            add(ActionSheetItem("移出群聊", AppIcons.DeleteOutline, isDestructive = true) { onKickMember(target.uid) })
        }
        ActionSheetModal(
            title = "管理成员：${target.displayName}",
            subtitle = "UID: ${target.uid}",
            onDismiss = { selectedMember = null },
            items = sheetItems
        )
    }

    confirmAction?.let { act ->
        val (title, body, btnLabel) = when (act) {
            "DISSOLVE" -> Triple("解散群聊", "解散后所有成员将无法继续发送消息，确认解散吗？", "解散")
            "LEAVE" -> Triple("退出群聊", "确认退出该群聊吗？", "退出")
            else -> Triple("清空记录", "确认清空本机和你的服务端会话聊天记录吗？", "清空")
        }
        ConfirmDialog(
            title = title,
            message = body,
            confirmText = btnLabel,
            isDestructive = true,
            onDismiss = { confirmAction = null },
            onConfirm = {
                confirmAction = null
                when (act) {
                    "DISSOLVE" -> onDissolveGroup()
                    "LEAVE" -> onLeaveGroup()
                    "CLEAR" -> onClearHistory()
                }
            }
        )
    }
}
