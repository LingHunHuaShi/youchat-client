package com.zzh.youchat.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.CaptchaImageBox

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
    onRefreshCaptcha: () -> Unit,
    onRegister: (email: String, nickName: String, password: String, captchaCode: String) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var nickName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var captchaCode by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val passwordMismatch = confirmPassword.isNotEmpty() && password != confirmPassword
    val canSubmit = !state.isLoading &&
        email.contains("@") &&
        nickName.isNotBlank() &&
        password.length >= 8 &&
        confirmPassword == password &&
        captchaCode.isNotBlank()

    LaunchedEffect(Unit) {
        onRefreshCaptcha()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("注册账号") },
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
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it.trim() },
                label = { Text("邮箱") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = nickName,
                onValueChange = { nickName = it },
                label = { Text("昵称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码（至少 8 位）") },
                singleLine = true,
                isError = password.isNotEmpty() && password.length < 8,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "显示或隐藏密码"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it },
                label = { Text("确认密码") },
                singleLine = true,
                isError = passwordMismatch,
                supportingText = if (passwordMismatch) {
                    { Text("两次输入的密码不一致") }
                } else null,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = captchaCode,
                    onValueChange = { captchaCode = it.trim() },
                    label = { Text("验证码") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                CaptchaImageBox(
                    captcha = state.captcha,
                    onRefresh = {
                        captchaCode = ""
                        onRefreshCaptcha()
                    },
                    modifier = Modifier.width(142.dp).padding(top = 6.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onRegister(email, nickName, password, captchaCode) },
                enabled = canSubmit,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("完成注册", fontSize = 16.sp)
                }
            }
            Text(
                text = "已有账号？返回登录",
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 8.dp)
                    .clickable { onBack() }
            )
        }
    }
}
