package com.zzh.youchat.ui.screen

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.CaptchaImageBox
import com.zzh.youchat.ui.components.SectionCard
import com.zzh.youchat.ui.components.YouChatPrimaryButton
import com.zzh.youchat.ui.components.YouChatTextField
import com.zzh.youchat.ui.components.YouChatTopBar
import com.zzh.youchat.ui.theme.YouChatTheme

@Composable
fun RegisterScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
    onRefreshCaptcha: () -> Unit,
    onRegister: (email: String, nickName: String, password: String, captchaCode: String) -> Unit
) {
    val colors = YouChatTheme.colors
    var email by remember { mutableStateOf("") }
    var nickName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var captchaCode by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val passwordTooShort = password.isNotEmpty() && password.length < 8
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(260.dp)) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.accent.copy(alpha = if (colors.isDark) 0.14f else 0.09f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.25f, 0f),
                    radius = size.width * 0.78f
                ),
                radius = size.width * 0.78f,
                center = Offset(size.width * 0.25f, 0f)
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            YouChatTopBar(
                title = "",
                onBack = onBack,
                containerColor = Color.Transparent,
                showDivider = false
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
                    Text(
                        text = "创建账号",
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "只需一步，即刻开启连接",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }

                Spacer(Modifier.height(22.dp))
                SectionCard(cornerRadius = 22.dp) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        YouChatTextField(
                            value = email,
                            onValueChange = { email = it.trim() },
                            label = "邮箱",
                            placeholder = "name@example.com",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true
                        )
                        YouChatTextField(
                            value = nickName,
                            onValueChange = { nickName = it },
                            label = "昵称",
                            placeholder = "设置你的显示昵称",
                            singleLine = true
                        )
                        YouChatTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = "密码",
                            placeholder = "至少 8 位字符",
                            singleLine = true,
                            isError = passwordTooShort,
                            supportingText = if (passwordTooShort) "密码长度至少需要 8 位" else null,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clickable { passwordVisible = !passwordVisible },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (passwordVisible) AppIcons.VisibilityOff else AppIcons.Visibility,
                                        contentDescription = "显示或隐藏密码",
                                        tint = colors.textTertiary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        )
                        YouChatTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = "确认密码",
                            placeholder = "再次输入密码",
                            singleLine = true,
                            isError = passwordMismatch,
                            supportingText = if (passwordMismatch) "两次输入的密码不一致" else null,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                        )
                        Column {
                            Text(
                                text = "验证码",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                YouChatTextField(
                                    value = captchaCode,
                                    onValueChange = { captchaCode = it.trim() },
                                    placeholder = "输入右侧字符",
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                CaptchaImageBox(
                                    captcha = state.captcha,
                                    onRefresh = {
                                        captchaCode = ""
                                        onRefreshCaptcha()
                                    },
                                    modifier = Modifier.width(124.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        YouChatPrimaryButton(
                            text = "完成注册",
                            loading = state.isLoading,
                            enabled = canSubmit,
                            height = 50.dp,
                            onClick = { onRegister(email, nickName, password, captchaCode) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "已有账号？",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Text(
                        text = "返回登录",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accent,
                        modifier = Modifier
                            .clickable { onBack() }
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                    )
                }
            }
        }
    }
}
