package com.zzh.youchat.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zzh.youchat.platform.NotificationPermissionStatus
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.HairlineDivider
import com.zzh.youchat.ui.components.SectionCard
import com.zzh.youchat.ui.components.SectionHeader
import com.zzh.youchat.ui.components.SettingsSwitchRow
import com.zzh.youchat.ui.components.StatusPill
import com.zzh.youchat.ui.components.YouChatPrimaryButton
import com.zzh.youchat.ui.components.YouChatSecondaryButton
import com.zzh.youchat.ui.components.YouChatTopBar
import com.zzh.youchat.ui.theme.YouChatTheme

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
    val colors = YouChatTheme.colors
    val settings = state.pushSettings
    val (permissionText, permFg, permBg) = when (state.notificationPermission) {
        NotificationPermissionStatus.GRANTED -> Triple("已开启", colors.success, colors.successSoft)
        NotificationPermissionStatus.DENIED -> Triple("已关闭", colors.danger, colors.dangerSoft)
        NotificationPermissionStatus.NOT_DETERMINED -> Triple("未授权", colors.warning, colors.warningSoft)
    }
    val serverChannelReady = if (pushProviderName == "APNS") settings.apnsConfigured else settings.fcmConfigured
    val channelDisplayName = if (pushProviderName == "APNS") "Apple APNs" else "Google FCM"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        YouChatTopBar(title = "通知与推送", onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. System permission
            Column {
                SectionHeader("系统通知权限")
                Spacer(Modifier.height(4.dp))
                SectionCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "权限状态",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            )
                            StatusPill(permissionText, permFg, permBg)
                        }
                        if (state.notificationPermission == NotificationPermissionStatus.DENIED) {
                            Text(
                                text = "请在系统设置中开启通知权限，以确保能及时收到新消息提醒。",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (state.notificationPermission != NotificationPermissionStatus.GRANTED) {
                                YouChatPrimaryButton(
                                    text = "开启权限",
                                    height = 42.dp,
                                    onClick = onRequestPermission,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            YouChatSecondaryButton(
                                text = "前往系统设置",
                                height = 42.dp,
                                onClick = onOpenSystemSettings,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 2. Synced Preferences
            Column {
                SectionHeader("通知偏好（云端同步）")
                Spacer(Modifier.height(4.dp))
                SectionCard {
                    SettingsSwitchRow(
                        title = "接收新消息通知",
                        subtitle = "关闭后不再接收离线推送及应用内提醒",
                        checked = settings.enabled,
                        onCheckedChange = { onUpdateSettings(it, null, null, null) }
                    )
                    HairlineDivider(startIndent = 14.dp)
                    SettingsSwitchRow(
                        title = "显示消息预览",
                        subtitle = "关闭后仅提示「你收到一条新消息」",
                        checked = settings.showPreview,
                        enabled = settings.enabled,
                        onCheckedChange = { onUpdateSettings(null, it, null, null) }
                    )
                    HairlineDivider(startIndent = 14.dp)
                    SettingsSwitchRow(
                        title = "通知提示音",
                        subtitle = "收到消息或好友申请时播放提示音",
                        checked = settings.sound,
                        enabled = settings.enabled,
                        onCheckedChange = { onUpdateSettings(null, null, it, null) }
                    )
                    HairlineDivider(startIndent = 14.dp)
                    SettingsSwitchRow(
                        title = "好友申请提醒",
                        subtitle = "收到新申请或通过验证时提醒",
                        checked = settings.friendRequest,
                        enabled = settings.enabled,
                        onCheckedChange = { onUpdateSettings(null, null, null, it) }
                    )
                }
            }

            // 3. Muted conversations (uses displayTitle for both DM & Group)
            Column {
                SectionHeader("免打扰会话 · ${settings.mutedConversationIds.size}")
                Spacer(Modifier.height(4.dp))
                SectionCard {
                    if (settings.mutedConversationIds.isEmpty()) {
                        Text(
                            text = "暂无免打扰会话。可在聊天右上角菜单中一键开启。",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textTertiary,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        settings.mutedConversationIds.forEachIndexed { idx, cid ->
                            val conv = state.conversations.find { it.conversationId == cid }
                            val displayName = conv?.displayTitle ?: cid
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarCircle(
                                    name = displayName,
                                    size = 38.dp,
                                    avatarUrl = conv?.displayAvatarUrl,
                                    isGroup = conv?.isGroup == true
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                YouChatSecondaryButton(
                                    text = "恢复提醒",
                                    height = 34.dp,
                                    onClick = { onUnmuteConversation(cid) }
                                )
                            }
                            if (idx < settings.mutedConversationIds.lastIndex) {
                                HairlineDivider(startIndent = 64.dp)
                            }
                        }
                    }
                }
            }

            // 4. Push Diagnostics
            Column {
                SectionHeader("离线推送诊断")
                Spacer(Modifier.height(4.dp))
                SectionCard {
                    DiagnosticRow("推送通道", "$platformName / $channelDisplayName")
                    HairlineDivider(startIndent = 14.dp)
                    DiagnosticRow(
                        label = "设备 Token",
                        value = if (state.pushToken != null) "已获取" else "未获取",
                        highlight = state.pushToken != null
                    )
                    HairlineDivider(startIndent = 14.dp)
                    DiagnosticRow(
                        label = "服务端登记",
                        value = if (state.pushDeviceRegistered) "已登记（共 ${settings.registeredDeviceCount} 台）" else "未登记",
                        highlight = state.pushDeviceRegistered
                    )
                    HairlineDivider(startIndent = 14.dp)
                    DiagnosticRow(
                        label = "服务端凭据",
                        value = if (serverChannelReady) "已就绪" else "未配置",
                        highlight = serverChannelReady
                    )
                    if (!state.pushAvailabilityNote.isNullOrBlank()) {
                        HairlineDivider(startIndent = 14.dp)
                        Text(
                            text = state.pushAvailabilityNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.danger,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                    HairlineDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        YouChatSecondaryButton(
                            text = "刷新注册",
                            icon = AppIcons.Refresh,
                            height = 42.dp,
                            onClick = onRefreshRegistration,
                            modifier = Modifier.weight(1f)
                        )
                        YouChatPrimaryButton(
                            text = "测试推送",
                            loading = state.pushTesting,
                            enabled = !state.pushTesting && state.pushDeviceRegistered,
                            height = 42.dp,
                            onClick = onSendTestPush,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
    highlight: Boolean? = null
) {
    val colors = YouChatTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = when (highlight) {
                true -> colors.success
                false -> colors.textTertiary
                null -> colors.textPrimary
            }
        )
    }
}
