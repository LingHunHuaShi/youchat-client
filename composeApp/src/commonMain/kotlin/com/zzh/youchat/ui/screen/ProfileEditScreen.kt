package com.zzh.youchat.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.zzh.youchat.platform.PlatformMediaController
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.AvatarCropDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditScreen(
    state: YouChatUiState,
    mediaController: PlatformMediaController,
    onBack: () -> Unit,
    onUploadAvatar: (ByteArray) -> Unit,
    onSaveProfile: (nickName: String, introduction: String, gender: String, privacyLevel: String) -> Unit,
    onChangePassword: (oldPassword: String, newPassword: String) -> Unit
) {
    val user = state.currentUser
    var nickName by remember(user?.nickName) { mutableStateOf(user?.nickName.orEmpty()) }
    var intro by remember(user?.introduction) { mutableStateOf(user?.introduction.orEmpty()) }
    var gender by remember(user?.gender) { mutableStateOf(user?.gender ?: "UNKNOWN") }
    var privacy by remember(user?.privacyLevel) { mutableStateOf(user?.privacyLevel ?: "LEVEL_1") }

    var oldPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var cropSourceBytes by remember { mutableStateOf<ByteArray?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("编辑资料") },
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
                .padding(16.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AvatarCircle(
                    name = user?.displayName ?: state.session?.nickname ?: "我",
                    size = 68.dp,
                    avatarUrl = user?.avatarUrl
                )
                OutlinedButton(
                    enabled = !state.uploadingMedia,
                    onClick = {
                        mediaController.pickImage { media ->
                            if (media != null) cropSourceBytes = media.bytes
                        }
                    }
                ) {
                    Icon(AppIcons.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.uploadingMedia) "上传中..." else "更换头像")
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text("基础信息", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = nickName,
                onValueChange = { nickName = it },
                label = { Text("昵称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = intro,
                onValueChange = { intro = it },
                label = { Text("个人简介") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Text("加好友策略", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = privacy == "LEVEL_0", onClick = { privacy = "LEVEL_0" }, label = { Text("直接通过") })
                FilterChip(selected = privacy == "LEVEL_1", onClick = { privacy = "LEVEL_1" }, label = { Text("需要验证") })
                FilterChip(selected = privacy == "LEVEL_2", onClick = { privacy = "LEVEL_2" }, label = { Text("拒绝添加") })
            }
            Text("性别", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = gender == "UNKNOWN", onClick = { gender = "UNKNOWN" }, label = { Text("保密") })
                FilterChip(selected = gender == "MALE", onClick = { gender = "MALE" }, label = { Text("男") })
                FilterChip(selected = gender == "FEMALE", onClick = { gender = "FEMALE" }, label = { Text("女") })
            }
            Button(
                onClick = { onSaveProfile(nickName, intro, gender, privacy) },
                enabled = nickName.isNotBlank() && !state.isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("保存资料")
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Text("修改密码", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = oldPassword,
                onValueChange = { oldPassword = it },
                label = { Text("当前密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = newPassword,
                onValueChange = { newPassword = it },
                label = { Text("新密码（至少 8 位）") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = { onChangePassword(oldPassword, newPassword) },
                enabled = oldPassword.isNotBlank() && newPassword.length >= 8 && !state.isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("更新密码")
            }
        }
    }

    cropSourceBytes?.let { bytes ->
        AvatarCropDialog(
            imageBytes = bytes,
            title = "裁剪个人头像",
            onDismiss = { cropSourceBytes = null },
            onConfirm = { cropped ->
                cropSourceBytes = null
                onUploadAvatar(cropped)
            }
        )
    }
}
