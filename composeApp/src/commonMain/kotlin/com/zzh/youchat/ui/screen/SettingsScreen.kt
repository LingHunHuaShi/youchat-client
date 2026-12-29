package com.zzh.youchat.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.ServerAddressDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onUpdateServer: (String) -> Unit,
    onClearCache: () -> Unit
) {
    var showServerDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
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
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("通知与推送设置", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (state.pushSettings.enabled) "已开启消息推送提醒" else "已暂停消息推送提醒",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = onOpenNotificationSettings) {
                        Text("管理通知")
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("服务器地址", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = state.serverUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = { showServerDialog = true }) {
                        Text("修改服务器")
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("本地缓存", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "清理本地缓存的聊天记录和联系人（云端 Firestore 数据不受影响）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = onClearCache) {
                        Text("清理缓存")
                    }
                }
            }

            Text(
                text = "YouChat Client v1.0.0 (KMP / Compose Multiplatform)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showServerDialog) {
        ServerAddressDialog(
            currentUrl = state.serverUrl,
            onDismiss = { showServerDialog = false },
            onConfirm = {
                onUpdateServer(it)
                showServerDialog = false
            }
        )
    }
}
