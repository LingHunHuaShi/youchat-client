package com.zzh.youchat.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.CaptchaImageBox
import com.zzh.youchat.ui.components.ServerAddressDialog

@Composable
fun LoginScreen(
    state: YouChatUiState,
    onRefreshCaptcha: () -> Unit,
    onLogin: (email: String, password: String, captchaCode: String) -> Unit,
    onNavigateRegister: () -> Unit,
    onUpdateServer: (String) -> Unit
) {
    var email by remember(state.prefillEmail) { mutableStateOf(state.prefillEmail) }
    var password by remember { mutableStateOf("") }
    var captchaCode by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var showServerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (state.captcha == null) {
            onRefreshCaptcha()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp)
            .imePadding(),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "欢迎使用 YouChat",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "安全、跨端的实时即时通讯",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(32.dp))

        OutlinedTextField(
            value = email,
            onValueChange = { email = it.trim() },
            label = { Text("邮箱") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("密码") },
            singleLine = true,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = "显示或隐藏密码"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))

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
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "没有账号？立即注册",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.clickable { onNavigateRegister() }
            )
            Text(
                text = "服务器设置",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.clickable { showServerDialog = true }
            )
        }
        Spacer(Modifier.height(24.dp))

        Button(
            onClick = { onLogin(email, password, captchaCode) },
            enabled = !state.isLoading && email.isNotBlank() && password.length >= 8 && captchaCode.isNotBlank(),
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
                Text("登录", fontSize = 16.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "当前服务器：${state.serverUrl}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
