package com.zzh.youchat.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zzh.youchat.platform.NotificationPermissionStatus
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(
    state: YouChatUiState,
    pushProviderName: String,
    platformName: String,
    onBack: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onRefreshRegistration: () -> Unit,
    onUpdateSettings: (enabled: Boolean?, showPreview: Boolean?, sound: Boolean?, friendRequest: Boolean?) -> Unit,
    onUnmuteConversation: (String) -> Unit,
    onSendTestPush: () -> Unit
) {
    val settings = state.pushSettings
    val permissionText = when (state.notificationPermission) {
        NotificationPermissionStatus.GRANTED -> "已开启"
        NotificationPermissionStatus.DENIED -> "已关闭（请在系统设置中开启）"
        NotificationPermissionStatus.NOT_DETERMINED -> "未授权"
    }
    val serverChannelReady = if (pushProviderName == "APNS") settings.apnsConfigured else settings.fcmConfigured
    val channelDisplayName = if (pushProviderName == "APNS") "Apple APNs（直连）" else "Google FCM"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("通知与推送设置") },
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. System permission card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("系统通知权限", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "当前状态：$permissionText",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.notificationPermission == NotificationPermissionStatus.GRANTED) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.notificationPermission != NotificationPermissionStatus.GRANTED) {
                            Button(onClick = onRequestPermission) {
                                Text("开启通知权限")
                            }
                        }
                        OutlinedButton(onClick = onOpenSystemSettings) {
                            Text("前往系统设置")
                        }
                    }
                }
            }

            // 2. Push channel status card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("离线推送通道", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "当前平台：$platformName / $channelDisplayName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "设备 Token：${if (state.pushToken != null) "已获取" else "未获取"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "服务端登记：${if (state.pushDeviceRegistered) "已登记（账号共 ${settings.registeredDeviceCount} 台设备）" else "未登记"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "服务端通道状态：${if (serverChannelReady) "已就绪" else "未配置凭据"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (serverChannelReady) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    if (!state.pushAvailabilityNote.isNullOrBlank()) {
                        Text(
                            text = state.pushAvailabilityNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onRefreshRegistration) {
                            Text("刷新注册")
                        }
                        Button(
                            onClick = onSendTestPush,
                            enabled = !state.pushTesting && state.pushDeviceRegistered
                        ) {
                            Text(if (state.pushTesting) "发送中..." else "发送测试推送")
                        }
                    }
                }
            }

            // 3. Synced account-level preferences card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("通知偏好（云端同步）", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))

                    SettingSwitchRow(
                        title = "接收新消息通知",
                        subtitle = "关闭后将不再接收任何离线推送及应用内提醒",
                        checked = settings.enabled,
                        onCheckedChange = { onUpdateSettings(it, null, null, null) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                    SettingSwitchRow(
                        title = "通知显示消息预览",
                        subtitle = "关闭后通知仅提示「你收到一条新消息」",
                        checked = settings.showPreview,
                        enabled = settings.enabled,
                        onCheckedChange = { onUpdateSettings(null, it, null, null) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                    SettingSwitchRow(
                        title = "通知提示音",
                        subtitle = "收到消息或好友申请时播放提示音",
                        checked = settings.sound,
                        enabled = settings.enabled,
                        onCheckedChange = { onUpdateSettings(null, null, it, null) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                    SettingSwitchRow(
                        title = "好友申请提醒",
                        subtitle = "收到新的好友申请或通过验证时提醒",
                        checked = settings.friendRequest,
                        enabled = settings.enabled,
                        onCheckedChange = { onUpdateSettings(null, null, null, it) }
                    )
                }
            }

            // 4. Muted conversations card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("免打扰会话", style = MaterialTheme.typography.titleMedium)
                    if (settings.mutedConversationIds.isEmpty()) {
                        Text(
                            text = "暂无免打扰会话。可在聊天详情页右上角一键开启或关闭。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        settings.mutedConversationIds.forEach { cid ->
                            val conv = state.conversations.find { it.conversationId == cid }
                            val displayName = conv?.peer?.displayName ?: conv?.peerUid ?: cid
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        AppIcons.NotificationsOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = displayName,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                TextButton(onClick = { onUnmuteConversation(cid) }) {
                                    Text("取消免打扰")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}
