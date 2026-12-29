package com.zzh.youchat.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.zzh.youchat.platform.PlatformMediaController
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.AvatarCropDialog
import com.zzh.youchat.ui.components.SectionCard
import com.zzh.youchat.ui.components.SectionHeader
import com.zzh.youchat.ui.components.YouChatPrimaryButton
import com.zzh.youchat.ui.components.YouChatSecondaryButton
import com.zzh.youchat.ui.components.YouChatSegmentedControl
import com.zzh.youchat.ui.components.YouChatTextField
import com.zzh.youchat.ui.components.YouChatTopBar
import com.zzh.youchat.ui.theme.YouChatTheme

@Composable
fun ProfileEditScreen(
    state: YouChatUiState,
    mediaController: PlatformMediaController,
    onBack: () -> Unit,
    onUploadAvatar: (ByteArray) -> Unit,
    onSaveProfile: (nickName: String, introduction: String, gender: String, privacyLevel: String) -> Unit,
    onChangePassword: (oldPassword: String, newPassword: String) -> Unit
) {
    val colors = YouChatTheme.colors
    val user = state.currentUser
    var nickName by remember(user?.nickName) { mutableStateOf(user?.nickName.orEmpty()) }
    var intro by remember(user?.introduction) { mutableStateOf(user?.introduction.orEmpty()) }
    var gender by remember(user?.gender) { mutableStateOf(user?.gender ?: "UNKNOWN") }
    var privacy by remember(user?.privacyLevel) { mutableStateOf(user?.privacyLevel ?: "LEVEL_1") }

    var oldPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var showPwd by remember { mutableStateOf(false) }
    var cropSourceBytes by remember { mutableStateOf<ByteArray?>(null) }

    val genderValues = listOf("UNKNOWN", "MALE", "FEMALE")
    val genderLabels = listOf("保密", "男", "女")
    val privacyValues = listOf("LEVEL_0", "LEVEL_1", "LEVEL_2")
    val privacyLabels = listOf("直接通过", "需要验证", "拒绝添加")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        YouChatTopBar(title = "编辑资料", onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Centered Hero Avatar Picker
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.clickable(enabled = !state.uploadingMedia) {
                        mediaController.pickImage { media ->
                            if (media != null) cropSourceBytes = media.bytes
                        }
                    }
                ) {
                    AvatarCircle(
                        name = user?.displayName ?: state.session?.nickname ?: "我",
                        size = 84.dp,
                        avatarUrl = user?.avatarUrl,
                        showEditBadge = true
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (state.uploadingMedia) "正在上传头像…" else "点击更换头像",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accent
                )
            }

            // Basic Info Card
            Column {
                SectionHeader("基础信息")
                Spacer(Modifier.height(4.dp))
                SectionCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        YouChatTextField(
                            value = nickName,
                            onValueChange = { nickName = it },
                            label = "昵称",
                            placeholder = "输入你的昵称",
                            singleLine = true
                        )
                        YouChatTextField(
                            value = intro,
                            onValueChange = { intro = it },
                            label = "个人简介",
                            placeholder = "写一句简短的自我介绍…",
                            singleLine = false,
                            maxLines = 3
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "性别",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(start = 2.dp)
                            )
                            YouChatSegmentedControl(
                                options = genderLabels,
                                selectedIndex = genderValues.indexOf(gender).coerceAtLeast(0),
                                onSelect = { gender = genderValues[it] }
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "加好友策略",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(start = 2.dp)
                            )
                            YouChatSegmentedControl(
                                options = privacyLabels,
                                selectedIndex = privacyValues.indexOf(privacy).coerceAtLeast(1),
                                onSelect = { privacy = privacyValues[it] }
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        YouChatPrimaryButton(
                            text = "保存资料",
                            enabled = nickName.isNotBlank() && !state.isLoading,
                            loading = state.isLoading,
                            onClick = { onSaveProfile(nickName, intro, gender, privacy) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Security / Password Card
            Column {
                SectionHeader("账号安全")
                Spacer(Modifier.height(4.dp))
                SectionCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        YouChatTextField(
                            value = oldPassword,
                            onValueChange = { oldPassword = it },
                            label = "当前密码",
                            placeholder = "请输入当前密码",
                            singleLine = true,
                            visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                Box(
                                    modifier = Modifier.size(30.dp).clickable { showPwd = !showPwd },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (showPwd) AppIcons.VisibilityOff else AppIcons.Visibility,
                                        contentDescription = "显示或隐藏密码",
                                        tint = colors.textTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        )
                        YouChatTextField(
                            value = newPassword,
                            onValueChange = { newPassword = it },
                            label = "新密码",
                            placeholder = "至少 8 位字符",
                            singleLine = true,
                            isError = newPassword.isNotEmpty() && newPassword.length < 8,
                            supportingText = if (newPassword.isNotEmpty() && newPassword.length < 8) "新密码至少需要 8 位" else null,
                            visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                        )
                        YouChatSecondaryButton(
                            text = "更新密码",
                            icon = AppIcons.Lock,
                            enabled = oldPassword.isNotBlank() && newPassword.length >= 8 && !state.isLoading,
                            onClick = { onChangePassword(oldPassword, newPassword) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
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
