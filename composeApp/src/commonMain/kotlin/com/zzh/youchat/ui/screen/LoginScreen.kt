package com.zzh.youchat.ui.screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.BrandLogoMark
import com.zzh.youchat.ui.components.CaptchaImageBox
import com.zzh.youchat.ui.components.SectionCard
import com.zzh.youchat.ui.components.ServerAddressDialog
import com.zzh.youchat.ui.components.YouChatPrimaryButton
import com.zzh.youchat.ui.components.YouChatTextField
import com.zzh.youchat.ui.theme.YouChatTheme

@Composable
fun LoginScreen(
    state: YouChatUiState,
    onRefreshCaptcha: () -> Unit,
    onLogin: (email: String, password: String, captchaCode: String) -> Unit,
    onNavigateRegister: () -> Unit,
    onUpdateServer: (String) -> Unit
) {
    val colors = YouChatTheme.colors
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        // Subtle ambient top cobalt glow
        Canvas(modifier = Modifier.fillMaxWidth().height(340.dp)) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.11f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, 0f),
                    radius = size.width * 0.85f
                ),
                radius = size.width * 0.85f,
                center = Offset(size.width * 0.5f, 0f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top subtle server pill chip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.surface.copy(alpha = if (colors.isDark) 0.72f else 0.88f))
                        .border(0.6.dp, colors.hairline, RoundedCornerShape(999.dp))
                        .clickable { showServerDialog = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Cloud,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "服务器",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                }
            }

            Spacer(Modifier.height(28.dp))
            BrandLogoMark(size = 64.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                text = "YouChat",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                color = colors.textPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "简洁、安全、跨端即时通讯",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )

            Spacer(Modifier.height(30.dp))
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
                        value = password,
                        onValueChange = { password = it },
                        label = "密码",
                        placeholder = "请输入登录密码",
                        singleLine = true,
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
                        text = "登录",
                        loading = state.isLoading,
                        enabled = email.isNotBlank() && password.length >= 8 && captchaCode.isNotBlank(),
                        height = 50.dp,
                        onClick = { onLogin(email, password, captchaCode) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "还没有账号？",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Text(
                    text = "立即注册",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accent,
                    modifier = Modifier
                        .clickable { onNavigateRegister() }
                        .padding(vertical = 4.dp, horizontal = 2.dp)
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = state.serverUrl,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { showServerDialog = true }
            )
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
}
