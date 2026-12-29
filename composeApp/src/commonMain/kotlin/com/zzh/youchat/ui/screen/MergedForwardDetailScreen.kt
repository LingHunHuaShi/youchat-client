package com.zzh.youchat.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zzh.youchat.data.model.ForwardItemDto
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.EmptyStateView
import com.zzh.youchat.ui.components.RemoteImage
import com.zzh.youchat.ui.components.SectionCard
import com.zzh.youchat.ui.components.YouChatTopBar
import com.zzh.youchat.ui.components.formatTimeDivider
import com.zzh.youchat.ui.theme.YouChatTheme
import kotlinx.serialization.json.Json

@Composable
fun MergedForwardDetailScreen(
    title: String,
    itemsJson: String,
    onBack: () -> Unit
) {
    val colors = YouChatTheme.colors
    val parsedItems = remember(itemsJson) {
        val json = Json { ignoreUnknownKeys = true }
        runCatching { json.decodeFromString<List<ForwardItemDto>>(itemsJson) }.getOrDefault(emptyList())
    }
    var fullImageUrl by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        YouChatTopBar(
            title = title.ifBlank { "聊天记录" },
            subtitle = if (parsedItems.isNotEmpty()) "共 ${parsedItems.size} 条记录" else null,
            onBack = onBack
        )

        if (parsedItems.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                EmptyStateView(
                    icon = AppIcons.ChatBubbleOutline,
                    title = "暂无转发明细",
                    subtitle = "该条聊天记录不包含可展示的消息内容"
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(parsedItems) { item ->
                    val sender = item.senderName.ifBlank { item.senderUid }
                    SectionCard {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            AvatarCircle(name = sender, size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = sender,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.accent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = formatTimeDivider(item.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textTertiary
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                if (item.msgType.equals("IMAGE", ignoreCase = true) &&
                                    (!item.thumbnailUrl.isNullOrBlank() || !item.mediaUrl.isNullOrBlank())
                                ) {
                                    val thumb = item.thumbnailUrl ?: item.mediaUrl
                                    val orig = item.mediaUrl ?: thumb
                                    RemoteImage(
                                        url = thumb,
                                        contentDescription = "转发图片",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .height(160.dp)
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { if (!orig.isNullOrBlank()) fullImageUrl = orig }
                                    )
                                } else {
                                    Text(
                                        text = when (item.msgType.uppercase()) {
                                            "VOICE" -> "[语音] ${item.content}"
                                            "VIDEO" -> "[视频] ${item.fileName ?: item.content}"
                                            "FILE" -> "[文件] ${item.fileName ?: item.content}"
                                            else -> item.content
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fullImageUrl?.let { url ->
        Dialog(
            onDismissRequest = { fullImageUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { fullImageUrl = null },
                contentAlignment = Alignment.Center
            ) {
                RemoteImage(
                    url = url,
                    contentDescription = "查看原图",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .clickable { fullImageUrl = null },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppIcons.Close, contentDescription = "关闭", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
