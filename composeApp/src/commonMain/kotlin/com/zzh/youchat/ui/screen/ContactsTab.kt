package com.zzh.youchat.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zzh.youchat.data.model.ContactDto
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.ActionSheetItem
import com.zzh.youchat.ui.components.ActionSheetModal
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.ConfirmDialog
import com.zzh.youchat.ui.components.EmptyStateView
import com.zzh.youchat.ui.components.HairlineDivider
import com.zzh.youchat.ui.components.SectionCard
import com.zzh.youchat.ui.components.SectionHeader
import com.zzh.youchat.ui.components.SettingsRow
import com.zzh.youchat.ui.components.YouChatIconButton
import com.zzh.youchat.ui.components.YouChatPrimaryButton
import com.zzh.youchat.ui.components.YouChatSecondaryButton
import com.zzh.youchat.ui.components.YouChatTextField
import com.zzh.youchat.ui.theme.YouChatTheme

@Composable
fun ContactsTab(
    state: YouChatUiState,
    onOpenRequests: () -> Unit,
    onOpenGroupSearch: () -> Unit,
    onCreateGroup: () -> Unit,
    onOpenGroupDetail: (String) -> Unit,
    onOpenGroupChat: (String) -> Unit,
    onOpenBlacklist: () -> Unit,
    onStartChat: (String) -> Unit,
    onUpdateContactMeta: (contactUid: String, remark: String, groupName: String) -> Unit,
    onBlockUser: (String) -> Unit,
    onDeleteFriend: (String) -> Unit
) {
    val colors = YouChatTheme.colors
    var groupsExpanded by remember { mutableStateOf(true) }
    var collapsedFriendGroups by remember { mutableStateOf(setOf<String>()) }
    var actionContact by remember { mutableStateOf<ContactDto?>(null) }
    var editingContact by remember { mutableStateOf<ContactDto?>(null) }
    var pendingDeleteUid by remember { mutableStateOf<String?>(null) }

    val groupedFriends = remember(state.contacts) {
        state.contacts.groupBy { c -> c.groupName?.trim().takeUnless { it.isNullOrEmpty() } ?: "我的好友" }
            .toList()
            .sortedBy { if (it.first == "我的好友") "" else it.first }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Quick shortcuts
        item(key = "shortcuts") {
            SectionCard {
                SettingsRow(
                    title = "新的朋友",
                    icon = AppIcons.NotificationsActive,
                    iconTint = colors.warning,
                    iconBg = colors.warningSoft,
                    badgeCount = state.pendingApplyCount,
                    onClick = onOpenRequests
                )
                HairlineDivider(startIndent = 62.dp)
                SettingsRow(
                    title = "搜索群聊",
                    icon = AppIcons.Search,
                    iconTint = colors.accent,
                    iconBg = colors.accentSoft,
                    onClick = onOpenGroupSearch
                )
                HairlineDivider(startIndent = 62.dp)
                SettingsRow(
                    title = "黑名单",
                    icon = AppIcons.Block,
                    iconTint = colors.textSecondary,
                    iconBg = colors.surfaceSubtle,
                    value = state.blacklist.size.toString(),
                    onClick = onOpenBlacklist
                )
            }
        }

        // My Groups section
        item(key = "groups_section") {
            Column {
                SectionHeader(
                    title = "我的群聊 · ${state.groups.size}" + if (groupsExpanded) "  ▾" else "  ▸",
                    modifier = Modifier.clickable { groupsExpanded = !groupsExpanded },
                    trailing = {
                        if (state.pendingGroupRequestCount > 0) {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                                    .clip(CircleShape)
                                    .background(colors.danger)
                                    .padding(horizontal = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = state.pendingGroupRequestCount.toString(),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.accentSoft)
                                .clickable { onCreateGroup() }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "新建",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accent
                            )
                        }
                    }
                )
                if (groupsExpanded) {
                    Spacer(Modifier.height(4.dp))
                    SectionCard {
                        if (state.groups.isEmpty()) {
                            Text(
                                text = "暂无群聊，点击“新建”或“搜索群聊”加入",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textTertiary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                            )
                        } else {
                            state.groups.forEachIndexed { idx, g ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenGroupChat(g.conversationId.ifBlank { "group_${g.gid}" }) }
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarCircle(
                                        name = g.groupName,
                                        size = 44.dp,
                                        avatarUrl = g.avatarUrl,
                                        isGroup = true
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = g.groupName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontSize = 15.sp,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "${g.memberCount} 位成员 · ${g.gid}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    YouChatIconButton(
                                        icon = AppIcons.Info,
                                        contentDescription = "群详情",
                                        size = 32.dp,
                                        iconSize = 17.dp,
                                        containerColor = colors.surfaceSubtle,
                                        contentColor = colors.textSecondary,
                                        onClick = { onOpenGroupDetail(g.gid) }
                                    )
                                }
                                if (idx < state.groups.lastIndex) {
                                    HairlineDivider(startIndent = 70.dp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Grouped friends
        if (state.contacts.isEmpty()) {
            item(key = "empty_contacts") {
                SectionCard {
                    EmptyStateView(
                        icon = AppIcons.Contacts,
                        title = "还没有好友",
                        subtitle = "点击右上角添加好友，开始畅聊"
                    )
                }
            }
        } else {
            groupedFriends.forEach { (groupName, members) ->
                val isCollapsed = collapsedFriendGroups.contains(groupName)
                item(key = "fg_$groupName") {
                    Column {
                        SectionHeader(
                            title = "$groupName · ${members.size}" + if (isCollapsed) "  ▸" else "  ▾",
                            modifier = Modifier.clickable {
                                collapsedFriendGroups = if (isCollapsed) collapsedFriendGroups - groupName
                                else collapsedFriendGroups + groupName
                            }
                        )
                        if (!isCollapsed) {
                            Spacer(Modifier.height(4.dp))
                            SectionCard {
                                members.forEachIndexed { idx, contact ->
                                    val user = contact.user
                                    val nick = user?.displayName ?: contact.contactId
                                    val hasRemark = !contact.remark.isNullOrBlank()
                                    val subtitleText = when {
                                        !user?.introduction.isNullOrBlank() -> user!!.introduction!!
                                        hasRemark -> "昵称：$nick"
                                        user?.online == true -> "在线"
                                        else -> "离线"
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onStartChat(contact.contactId) }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AvatarCircle(
                                            name = contact.displayName,
                                            size = 44.dp,
                                            online = user?.online,
                                            avatarUrl = user?.avatarUrl
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = contact.displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontSize = 15.sp,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = subtitleText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (user?.online == true && user.introduction.isNullOrBlank() && !hasRemark) {
                                                    colors.online
                                                } else colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { actionContact = contact },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.MoreVert,
                                                contentDescription = "好友操作",
                                                tint = colors.textTertiary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                    if (idx < members.lastIndex) {
                                        HairlineDivider(startIndent = 70.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "contacts_footer") {
            Spacer(Modifier.height(8.dp))
        }
    }

    actionContact?.let { c ->
        ActionSheetModal(
            title = c.displayName,
            subtitle = "UID: ${c.contactId}",
            onDismiss = { actionContact = null },
            items = listOf(
                ActionSheetItem(
                    label = "发送消息",
                    icon = AppIcons.ChatBubbleOutline,
                    onClick = { onStartChat(c.contactId) }
                ),
                ActionSheetItem(
                    label = "设置备注与分组",
                    icon = AppIcons.Edit,
                    onClick = { editingContact = c }
                ),
                ActionSheetItem(
                    label = "加入黑名单",
                    icon = AppIcons.Block,
                    isDestructive = true,
                    onClick = { onBlockUser(c.contactId) }
                ),
                ActionSheetItem(
                    label = "删除好友",
                    icon = AppIcons.DeleteOutline,
                    isDestructive = true,
                    onClick = { pendingDeleteUid = c.contactId }
                )
            )
        )
    }

    editingContact?.let { c ->
        var remark by remember(c.contactId) { mutableStateOf(c.remark.orEmpty()) }
        var groupName by remember(c.contactId) { mutableStateOf(c.groupName.orEmpty()) }
        Dialog(
            onDismissRequest = { editingContact = null },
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
                    Text(
                        text = "设置备注与分组",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    YouChatTextField(
                        value = remark,
                        onValueChange = { remark = it },
                        label = "备注名",
                        placeholder = c.user?.displayName ?: c.contactId,
                        singleLine = true
                    )
                    YouChatTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = "好友分组",
                        placeholder = "例如：同事 / 家人",
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        YouChatSecondaryButton(
                            text = "取消",
                            onClick = { editingContact = null },
                            height = 44.dp,
                            modifier = Modifier.weight(1f)
                        )
                        YouChatPrimaryButton(
                            text = "保存",
                            onClick = {
                                onUpdateContactMeta(c.contactId, remark, groupName)
                                editingContact = null
                            },
                            height = 44.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    pendingDeleteUid?.let { targetUid ->
        ConfirmDialog(
            title = "删除好友",
            message = "确认删除好友 $targetUid 吗？删除后将无法直接向对方发送消息。",
            confirmText = "删除",
            isDestructive = true,
            onDismiss = { pendingDeleteUid = null },
            onConfirm = {
                onDeleteFriend(targetUid)
                pendingDeleteUid = null
            }
        )
    }
}
