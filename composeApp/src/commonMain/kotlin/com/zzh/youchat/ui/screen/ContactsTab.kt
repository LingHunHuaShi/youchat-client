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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zzh.youchat.data.model.ContactDto
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle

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

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        // Shortcut: 新的朋友
        item {
            ShortcutRow(
                icon = AppIcons.NotificationsActive,
                title = "新的朋友",
                badgeCount = state.pendingApplyCount,
                onClick = onOpenRequests
            )
            HorizontalDivider()
        }

        // Shortcut: 黑名单
        item {
            ShortcutRow(
                icon = AppIcons.Block,
                title = "黑名单 (${state.blacklist.size})",
                badgeCount = 0,
                onClick = onOpenBlacklist
            )
            HorizontalDivider()
        }

        // Groups header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .clickable { groupsExpanded = !groupsExpanded }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppIcons.Group, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "群聊 (${state.groups.size})" + if (groupsExpanded) " ▾" else " ▸",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                if (state.pendingGroupRequestCount > 0) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                            .padding(horizontal = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(state.pendingGroupRequestCount.toString(), color = Color.White, fontSize = 10.sp)
                    }
                    Spacer(Modifier.width(6.dp))
                }
                TextButton(onClick = onOpenGroupSearch, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("搜索")
                }
                TextButton(onClick = onCreateGroup, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("建群")
                }
            }
        }

        if (groupsExpanded) {
            if (state.groups.isEmpty()) {
                item {
                    Text(
                        text = "暂无群聊，点击“建群”或“搜索”加入群聊",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                    HorizontalDivider()
                }
            } else {
                items(state.groups, key = { "grp_${it.gid}" }) { g ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenGroupChat(g.conversationId.ifBlank { "group_${g.gid}" }) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarCircle(name = g.groupName, size = 44.dp, avatarUrl = g.avatarUrl)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(g.groupName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${g.memberCount}人 · ${g.gid}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { onOpenGroupDetail(g.gid) }) {
                            Text("详情")
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(start = 72.dp))
                }
            }
        }

        // Grouped Friends
        if (state.contacts.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("还没有好友，点击右下角 + 添加好友", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            groupedFriends.forEach { (groupName, members) ->
                val isCollapsed = collapsedFriendGroups.contains(groupName)
                item(key = "hdr_$groupName") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .clickable {
                                collapsedFriendGroups = if (isCollapsed) collapsedFriendGroups - groupName
                                else collapsedFriendGroups + groupName
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$groupName (${members.size})" + if (isCollapsed) " ▸" else " ▾",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!isCollapsed) {
                    items(members, key = { it.contactId }) { contact ->
                        val user = contact.user
                        val nick = user?.displayName ?: contact.contactId
                        val hasRemark = !contact.remark.isNullOrBlank()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onStartChat(contact.contactId) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarCircle(
                                name = contact.displayName,
                                size = 46.dp,
                                online = user?.online,
                                avatarUrl = user?.avatarUrl
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (hasRemark) "${contact.remark} ($nick)" else nick,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = user?.introduction?.takeIf { it.isNotBlank() }
                                        ?: (if (user?.online == true) "在线" else "离线"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { actionContact = contact }) {
                                Icon(
                                    AppIcons.MoreVert,
                                    contentDescription = "好友操作",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(start = 74.dp))
                    }
                }
            }
        }
    }

    actionContact?.let { c ->
        AlertDialog(
            onDismissRequest = { actionContact = null },
            title = { Text(c.displayName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = { actionContact = null; onStartChat(c.contactId) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("发送消息") }
                    TextButton(
                        onClick = { actionContact = null; editingContact = c },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("设置备注与分组") }
                    TextButton(
                        onClick = { actionContact = null; onBlockUser(c.contactId) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("加入黑名单", color = MaterialTheme.colorScheme.error) }
                    TextButton(
                        onClick = { actionContact = null; pendingDeleteUid = c.contactId },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("删除好友", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { actionContact = null }) { Text("取消") }
            }
        )
    }

    editingContact?.let { c ->
        var remark by remember(c.contactId) { mutableStateOf(c.remark.orEmpty()) }
        var groupName by remember(c.contactId) { mutableStateOf(c.groupName.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editingContact = null },
            title = { Text("设置备注与分组") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = remark,
                        onValueChange = { remark = it },
                        label = { Text("备注名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text("好友分组（如 同事 / 家人）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateContactMeta(c.contactId, remark, groupName)
                    editingContact = null
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingContact = null }) { Text("取消") }
            }
        )
    }

    pendingDeleteUid?.let { targetUid ->
        AlertDialog(
            onDismissRequest = { pendingDeleteUid = null },
            title = { Text("删除好友") },
            text = { Text("确认删除好友 $targetUid 吗？") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteFriend(targetUid)
                    pendingDeleteUid = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteUid = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ShortcutRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    badgeCount: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(12.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = badgeCount.toString(), color = Color.White, fontSize = 11.sp)
            }
        }
    }
}
