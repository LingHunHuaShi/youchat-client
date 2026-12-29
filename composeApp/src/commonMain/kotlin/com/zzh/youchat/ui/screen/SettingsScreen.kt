package com.zzh.youchat.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.BrandLogoMark
import com.zzh.youchat.ui.components.ConfirmDialog
import com.zzh.youchat.ui.components.HairlineDivider
import com.zzh.youchat.ui.components.SectionCard
import com.zzh.youchat.ui.components.SectionHeader
import com.zzh.youchat.ui.components.ServerAddressDialog
import com.zzh.youchat.ui.components.SettingsRow
import com.zzh.youchat.ui.components.YouChatTopBar
import com.zzh.youchat.ui.theme.YouChatTheme

@Composable
fun SettingsScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onUpdateServer: (String) -> Unit,
    onClearCache: () -> Unit
) {
    val colors = YouChatTheme.colors
    var showServerDialog by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        YouChatTopBar(title = "设置", onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                SectionHeader("偏好设置")
                Spacer(Modifier.height(4.dp))
                SectionCard {
                    SettingsRow(
                        title = "通知与推送",
                        subtitle = if (state.pushSettings.enabled) "已开启消息推送提醒" else "已暂停消息推送提醒",
                        icon = AppIcons.NotificationsActive,
                        iconTint = colors.warning,
                        iconBg = colors.warningSoft,
                        value = if (state.pushSettings.enabled) "已开启" else "已关闭",
                        onClick = onOpenNotificationSettings
                    )
                }
            }

            Column {
                SectionHeader("网络与存储")
                Spacer(Modifier.height(4.dp))
                SectionCard {
                    SettingsRow(
                        title = "服务器地址",
                        subtitle = state.serverUrl,
                        icon = AppIcons.Cloud,
                        iconTint = colors.accent,
                        iconBg = colors.accentSoft,
                        onClick = { showServerDialog = true }
                    )
                    HairlineDivider(startIndent = 62.dp)
                    SettingsRow(
                        title = "清理本地缓存",
                        subtitle = "清除本地聊天记录与联系人缓存，云端不受影响",
                        icon = AppIcons.DeleteOutline,
                        iconTint = colors.danger,
                        iconBg = colors.dangerSoft,
                        onClick = { showClearCacheConfirm = true }
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BrandLogoMark(size = 44.dp)
                Text(
                    text = "YouChat v1.1.0",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textSecondary
                )
                Text(
                    text = "Kotlin Multiplatform · Compose Multiplatform",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary
                )
            }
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

    if (showClearCacheConfirm) {
        ConfirmDialog(
            title = "清理本地缓存",
            message = "将清理本机缓存的聊天记录与联系人信息，云端 Firestore 数据不会受到影响。",
            confirmText = "立即清理",
            isDestructive = true,
            onDismiss = { showClearCacheConfirm = false },
            onConfirm = {
                showClearCacheConfirm = false
                onClearCache()
            }
        )
    }
}
