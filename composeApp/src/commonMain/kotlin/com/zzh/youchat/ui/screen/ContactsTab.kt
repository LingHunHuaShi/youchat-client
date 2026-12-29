package com.zzh.youchat.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AvatarCircle

@Composable
fun ContactsTab(
    state: YouChatUiState,
    onOpenRequests: () -> Unit,
    onStartChat: (String) -> Unit,
    onDeleteFriend: (String) -> Unit
) {
    var pendingDeleteUid by remember { mutableStateOf<String?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenRequests() }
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
                    Icon(
                        Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "新的朋友",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (state.pendingApplyCount > 0) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = state.pendingApplyCount.toString(),
                            color = Color.White,
                            fontSize = 11.sp
                        )
                    }
                }
            }
            HorizontalDivider()
        }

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
            items(state.contacts, key = { it.contactId }) { contact ->
                val user = contact.user
                val name = user?.displayName ?: contact.contactId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onStartChat(contact.contactId) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarCircle(name = name, size = 46.dp, online = user?.online)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = user?.introduction?.takeIf { it.isNotBlank() }
                                ?: (if (user?.online == true) "在线" else "离线"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { pendingDeleteUid = contact.contactId }) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "删除好友",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(start = 74.dp))
            }
        }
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
