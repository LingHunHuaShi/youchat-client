package com.zzh.youchat.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupSearchScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onJoinGroup: (gid: String, reason: String) -> Unit
) {
    var keyword by remember { mutableStateOf("") }
    var joinTargetGid by remember { mutableStateOf<String?>(null) }
    var joinReason by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("搜索群聊") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    placeholder = { Text("输入群名称或群ID") },
                    singleLine = true,
                    leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = { onSearch(keyword) }) {
                    Text("搜索")
                }
            }
            if (state.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(state.groupSearchResults, key = { it.gid }) { g ->
                    val alreadyMember = state.groups.any { it.gid == g.gid }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarCircle(name = g.groupName, size = 48.dp, avatarUrl = g.avatarUrl)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(g.groupName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "ID: ${g.gid} · ${g.memberCount}人" + if (g.joinApprovalRequired) " · 需审批" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (alreadyMember) {
                            Text("已加入", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Button(onClick = {
                                if (g.joinApprovalRequired) {
                                    joinReason = ""
                                    joinTargetGid = g.gid
                                } else {
                                    onJoinGroup(g.gid, "")
                                }
                            }) {
                                Text(if (g.joinApprovalRequired) "申请" else "加入")
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    joinTargetGid?.let { gid ->
        AlertDialog(
            onDismissRequest = { joinTargetGid = null },
            title = { Text("申请加入群聊") },
            text = {
                OutlinedTextField(
                    value = joinReason,
                    onValueChange = { joinReason = it },
                    label = { Text("验证信息（可选）") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onJoinGroup(gid, joinReason)
                    joinTargetGid = null
                }) { Text("发送申请") }
            },
            dismissButton = {
                TextButton(onClick = { joinTargetGid = null }) { Text("取消") }
            }
        )
    }
}
