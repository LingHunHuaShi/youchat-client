package com.zzh.youchat.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.ConfirmDialog
import com.zzh.youchat.ui.components.HairlineDivider
import com.zzh.youchat.ui.components.SectionCard
import com.zzh.youchat.ui.components.SettingsRow
import com.zzh.youchat.ui.theme.YouChatTheme
import kotlinx.coroutines.delay

@Composable
fun MineTab(
    state: YouChatUiState,
    onEditProfile: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit
) {
    val colors = YouChatTheme.colors
    val clipboard = LocalClipboardManager.current
    var copiedUid by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    val user = state.currentUser
    val name = user?.displayName ?: state.session?.nickname ?: "未命名用户"
    val uid = user?.uid ?: state.session?.uid.orEmpty()
    val email = user?.email ?: state.session?.email.orEmpty()

    LaunchedEffect(copiedUid) {
        if (copiedUid) {
            delay(1800L)
            copiedUid = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Profile Hero Card
        SectionCard(cornerRadius = 20.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEditProfile() }
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AvatarCircle(
                    name = name,
                    size = 68.dp,
                    online = true,
                    avatarUrl = user?.avatarUrl
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(5.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (copiedUid) colors.successSoft else colors.surfaceSubtle)
                            .clickable(enabled = uid.isNotBlank()) {
                                clipboard.setText(AnnotatedString(uid))
                                copiedUid = true
                            }
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (copiedUid) "已复制 UID" else "UID: $uid",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (copiedUid) colors.success else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!copiedUid && uid.isNotBlank()) {
                            Icon(
                                imageVector = AppIcons.Copy,
                                contentDescription = "复制 UID",
                                tint = colors.textTertiary,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                    if (email.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = email,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!user?.introduction.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = user!!.introduction!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textTertiary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Grouped actions
        SectionCard {
            SettingsRow(
                title = "编辑资料与密码",
                icon = AppIcons.Edit,
                iconTint = colors.accent,
                iconBg = colors.accentSoft,
                onClick = onEditProfile
            )
            HairlineDivider(startIndent = 62.dp)
            SettingsRow(
                title = "通知与推送",
                icon = AppIcons.NotificationsActive,
                iconTint = colors.warning,
                iconBg = colors.warningSoft,
                value = if (state.pushSettings.enabled) "已开启" else "已关闭",
                onClick = onOpenNotificationSettings
            )
            HairlineDivider(startIndent = 62.dp)
            SettingsRow(
                title = "通用与服务器设置",
                icon = AppIcons.Settings,
                iconTint = colors.textSecondary,
                iconBg = colors.surfaceSubtle,
                onClick = onOpenSettings
            )
        }

        // Logout row card
        SectionCard {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showLogoutConfirm = true }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "退出登录",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.danger
                )
            }
        }

        Text(
            text = "YouChat · v1.1.0",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp)
        )
    }

    if (showLogoutConfirm) {
        ConfirmDialog(
            title = "退出登录",
            message = "退出后需要重新输入邮箱和密码登录当前账号，本地草稿与缓存仍会保留。",
            confirmText = "退出登录",
            isDestructive = true,
            onDismiss = { showLogoutConfirm = false },
            onConfirm = {
                showLogoutConfirm = false
                onLogout()
            }
        )
    }
}
