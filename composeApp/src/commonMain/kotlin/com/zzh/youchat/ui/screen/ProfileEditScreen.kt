package com.zzh.youchat.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.zzh.youchat.state.YouChatUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("编辑资料") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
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
}
