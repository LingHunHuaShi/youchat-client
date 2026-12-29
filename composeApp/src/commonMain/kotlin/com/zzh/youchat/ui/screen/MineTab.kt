package com.zzh.youchat.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle

@Composable
fun MineTab(
    state: YouChatUiState,
    onEditProfile: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit
) {
    val user = state.currentUser
    val name = user?.displayName ?: state.session?.nickname ?: "未命名用户"
    val uid = user?.uid ?: state.session?.uid.orEmpty()
    val email = user?.email ?: state.session?.email.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AvatarCircle(name = name, size = 60.dp, online = true, avatarUrl = user?.avatarUrl)
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "UID: $uid",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!user?.introduction.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(user!!.introduction!!, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        ListItem(
            headlineContent = { Text("编辑资料与修改密码") },
            leadingContent = { Icon(AppIcons.Edit, contentDescription = null) },
            modifier = Modifier.clickable { onEditProfile() }
        )
        HorizontalDivider()
        ListItem(
            headlineContent = { Text("通知与推送设置") },
            leadingContent = { Icon(AppIcons.NotificationsActive, contentDescription = null) },
            modifier = Modifier.clickable { onOpenNotificationSettings() }
        )
        HorizontalDivider()
        ListItem(
            headlineContent = { Text("设置与服务器") },
            leadingContent = { Icon(AppIcons.Settings, contentDescription = null) },
            modifier = Modifier.clickable { onOpenSettings() }
        )
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onLogout,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("退出登录")
        }
    }
}
