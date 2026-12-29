package com.zzh.youchat.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AvatarCircle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendRequestsScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onHandle: (applyId: Long, action: String) -> Unit
) {
    LaunchedEffect(Unit) { onRefresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("新的朋友") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "刷新")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("收到的申请", style = MaterialTheme.typography.titleSmall)
            }
            if (state.incomingApplies.isEmpty()) {
                item {
                    Text(
                        "暂无收到的好友申请",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(state.incomingApplies, key = { "in_${it.applyId}" }) { apply ->
                    val name = apply.peer?.displayName ?: apply.applicantId
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AvatarCircle(name = name, size = 40.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = apply.applyInfo?.takeIf { it.isNotBlank() } ?: "请求添加你为好友",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            if (apply.status == "NOT_OPERATED") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onHandle(apply.applyId, "ACCEPT") }) { Text("同意") }
                                    OutlinedButton(onClick = { onHandle(apply.applyId, "REJECT") }) { Text("拒绝") }
                                    TextButton(onClick = { onHandle(apply.applyId, "BLOCK") }) {
                                        Text("拉黑", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            } else {
                                Text(
                                    text = statusLabel(apply.status),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(12.dp))
                Text("发出的申请", style = MaterialTheme.typography.titleSmall)
            }
            if (state.outgoingApplies.isEmpty()) {
                item {
                    Text(
                        "暂无发出的好友申请",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(state.outgoingApplies, key = { "out_${it.applyId}" }) { apply ->
                    val name = apply.peer?.displayName ?: apply.contactId
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarCircle(name = name, size = 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = apply.applyInfo.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = statusLabel(apply.status),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun statusLabel(status: String): String = when (status) {
    "NOT_OPERATED" -> "待处理"
    "ACCEPTED" -> "已同意"
    "REJECTED" -> "已拒绝"
    "REJECTED_AND_BLACKLISTED" -> "已拉黑"
    else -> status
}
