package com.zzh.youchat.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zzh.youchat.data.local.LocalChatStore
import com.zzh.youchat.data.model.CaptchaDto
import com.zzh.youchat.network.RemoteImageCache
import com.zzh.youchat.platform.decodeImageBitmap
import com.zzh.youchat.ui.theme.YouChatTheme
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(ExperimentalEncodingApi::class)
@Composable
fun CaptchaImageBox(
    captcha: CaptchaDto?,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = YouChatTheme.colors
    val bitmap = remember(captcha?.captchaImg) {
        val raw = captcha?.captchaImg ?: return@remember null
        val commaIdx = raw.indexOf(',')
        val b64 = if (commaIdx >= 0) raw.substring(commaIdx + 1) else raw
        runCatching {
            decodeImageBitmap(Base64.decode(b64.trim()))
        }.getOrNull()
    }

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceSubtle)
            .border(0.8.dp, colors.hairline, RoundedCornerShape(12.dp))
            .clickable { onRefresh() },
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "点击刷新验证码",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Refresh,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(11.dp)
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Refresh,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "获取验证码",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
fun RemoteImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholder: @Composable () -> Unit = {}
) {
    val resolvedKey = url?.takeIf { it.isNotBlank() }?.let { RemoteImageCache.resolveUrl(it) }
    var bitmap by remember(resolvedKey) {
        mutableStateOf<ImageBitmap?>(resolvedKey?.let { RemoteImageCache.get(it) })
    }

    LaunchedEffect(resolvedKey) {
        if (resolvedKey != null && bitmap == null) {
            bitmap = RemoteImageCache.load(resolvedKey)
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        placeholder()
    }
}

private val AvatarGradients = listOf(
    listOf(Color(0xFF3B82F6), Color(0xFF1D4ED8)), // Cobalt
    listOf(Color(0xFF10B981), Color(0xFF047857)), // Emerald
    listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9)), // Violet
    listOf(Color(0xFFF97316), Color(0xFFEA580C)), // Coral
    listOf(Color(0xFF14B8A6), Color(0xFF0F766E)), // Teal
    listOf(Color(0xFF6366F1), Color(0xFF4338CA))  // Indigo
)

@Composable
fun AvatarCircle(
    name: String,
    size: Dp = 48.dp,
    online: Boolean? = null,
    avatarUrl: String? = null,
    isGroup: Boolean = false,
    showEditBadge: Boolean = false
) {
    val colors = YouChatTheme.colors
    val initials = name.trim().take(1).uppercase().ifEmpty { "Y" }
    val hash = name.hashCode().let { if (it == Int.MIN_VALUE) 0 else if (it < 0) -it else it }
    val gradient = AvatarGradients[hash % AvatarGradients.size]
    val shape = if (isGroup) RoundedCornerShape((size.value * 0.28f).dp) else CircleShape

    Box(modifier = Modifier.size(size)) {
        val initialsFallback: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(Brush.linearGradient(gradient)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (size.value * 0.40f).sp
                )
            }
        }
        if (!avatarUrl.isNullOrBlank()) {
            RemoteImage(
                url = avatarUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(shape),
                placeholder = initialsFallback
            )
        } else {
            initialsFallback()
        }

        if (showEditBadge) {
            val badgeSize = (size.value * 0.34f).coerceIn(22f, 28f).dp
            Box(
                modifier = Modifier
                    .size(badgeSize)
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .border(2.dp, colors.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Camera,
                    contentDescription = "更换头像",
                    tint = Color.White,
                    modifier = Modifier.size(badgeSize * 0.54f)
                )
            }
        } else if (online != null) {
            val dotSize = (size.value * 0.26f).coerceIn(10f, 14f).dp
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(if (online) colors.online else colors.textTertiary)
                    .border(2.dp, colors.surface, CircleShape)
            )
        }
    }
}

@Composable
fun ServerAddressDialog(
    currentUrl: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val colors = YouChatTheme.colors
    var input by remember(currentUrl) { mutableStateOf(currentUrl) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(22.dp),
            color = colors.surface,
            border = BorderStroke(0.6.dp, colors.hairline)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconBadge(
                        icon = AppIcons.Cloud,
                        tint = colors.accent,
                        background = colors.accentSoft,
                        size = 38.dp
                    )
                    Column {
                        Text(
                            text = "服务器地址",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "默认连接云端线上服务",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }

                YouChatTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = "Server URL",
                    placeholder = "https://youchat-im.cloud.run",
                    singleLine = true,
                    supportingText = "本地调试示例：http://10.0.2.2:8080"
                )

                if (input.trim() != LocalChatStore.DEFAULT_SERVER_URL) {
                    Text(
                        text = "恢复默认地址",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent,
                        modifier = Modifier
                            .clickable { input = LocalChatStore.DEFAULT_SERVER_URL }
                            .padding(vertical = 2.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    YouChatSecondaryButton(
                        text = "取消",
                        onClick = onDismiss,
                        height = 44.dp,
                        modifier = Modifier.weight(1f)
                    )
                    YouChatPrimaryButton(
                        text = "保存",
                        enabled = input.isNotBlank(),
                        onClick = { onConfirm(input.trim()) },
                        height = 44.dp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

fun formatTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return runCatching {
        val dt = Instant.fromEpochMilliseconds(epochMs)
            .toLocalDateTime(TimeZone.currentSystemDefault())
        val hh = dt.hour.toString().padStart(2, '0')
        val mm = dt.minute.toString().padStart(2, '0')
        val mo = dt.monthNumber.toString().padStart(2, '0')
        val d = dt.dayOfMonth.toString().padStart(2, '0')
        "$mo-$d $hh:$mm"
    }.getOrDefault("")
}

fun formatConversationTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return runCatching {
        val tz = TimeZone.currentSystemDefault()
        val now = Clock.System.now().toLocalDateTime(tz)
        val dt = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(tz)
        val hh = dt.hour.toString().padStart(2, '0')
        val mm = dt.minute.toString().padStart(2, '0')
        when {
            dt.date == now.date -> "$hh:$mm"
            dt.date == now.date.minus(DatePeriod(days = 1)) -> "昨天"
            dt.year == now.year -> "${dt.monthNumber.toString().padStart(2, '0')}-${dt.dayOfMonth.toString().padStart(2, '0')}"
            else -> "${dt.year}/${dt.monthNumber.toString().padStart(2, '0')}/${dt.dayOfMonth.toString().padStart(2, '0')}"
        }
    }.getOrDefault("")
}

fun formatMessageClock(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return runCatching {
        val dt = Instant.fromEpochMilliseconds(epochMs)
            .toLocalDateTime(TimeZone.currentSystemDefault())
        val hh = dt.hour.toString().padStart(2, '0')
        val mm = dt.minute.toString().padStart(2, '0')
        "$hh:$mm"
    }.getOrDefault("")
}

fun formatTimeDivider(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return runCatching {
        val tz = TimeZone.currentSystemDefault()
        val now = Clock.System.now().toLocalDateTime(tz)
        val dt = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(tz)
        val hh = dt.hour.toString().padStart(2, '0')
        val mm = dt.minute.toString().padStart(2, '0')
        when {
            dt.date == now.date -> "$hh:$mm"
            dt.date == now.date.minus(DatePeriod(days = 1)) -> "昨天 $hh:$mm"
            dt.year == now.year -> "${dt.monthNumber}月${dt.dayOfMonth}日 $hh:$mm"
            else -> "${dt.year}年${dt.monthNumber}月${dt.dayOfMonth}日 $hh:$mm"
        }
    }.getOrDefault("")
}

fun formatFileSize(bytes: Long?): String {
    val b = bytes ?: return ""
    if (b < 1024L) return "${b} B"
    val kb = b / 1024.0
    if (kb < 1024.0) return "${((kb * 10).toInt() / 10.0)} KB"
    val mb = kb / 1024.0
    return "${((mb * 10).toInt() / 10.0)} MB"
}

fun formatDurationMs(durationMs: Long?): String {
    val ms = (durationMs ?: 0L).coerceAtLeast(0L)
    val secs = ((ms + 500L) / 1000L).coerceAtLeast(1L)
    return if (secs < 60L) "${secs}\"" else "${secs / 60}'${(secs % 60).toString().padStart(2, '0')}\""
}
