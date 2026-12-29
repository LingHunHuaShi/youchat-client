package com.zzh.youchat.ui.components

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.ImageBitmap
import com.zzh.youchat.data.model.CaptchaDto
import com.zzh.youchat.network.RemoteImageCache
import com.zzh.youchat.platform.decodeImageBitmap
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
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
            .height(54.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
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
        } else {
            Text(
                text = "点击获取验证码",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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

@Composable
fun AvatarCircle(
    name: String,
    size: Dp = 48.dp,
    online: Boolean? = null,
    avatarUrl: String? = null
) {
    val initials = name.trim().take(1).uppercase().ifEmpty { "Y" }
    val palette = listOf(
        Color(0xFF1D6CE0), Color(0xFF0F9D58), Color(0xFF9C27B0),
        Color(0xFFE65100), Color(0xFF00838F), Color(0xFF5C6BC0)
    )
    val bgColor = palette[(name.hashCode().let { if (it < 0) -it else it }) % palette.size]

    Box(modifier = Modifier.size(size)) {
        val initialsFallback: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(bgColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (size.value * 0.42f).sp
                )
            }
        }
        if (!avatarUrl.isNullOrBlank()) {
            RemoteImage(
                url = avatarUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                placeholder = initialsFallback
            )
        } else {
            initialsFallback()
        }
        if (online != null) {
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(if (online) Color(0xFF22C55E) else Color(0xFF9CA3AF))
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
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
    var input by remember(currentUrl) { mutableStateOf(currentUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置服务器地址") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "默认指向 Cloud Run 线上服务，也可填入本地地址（如 http://10.0.2.2:8080）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Server URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(input.trim()) }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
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
