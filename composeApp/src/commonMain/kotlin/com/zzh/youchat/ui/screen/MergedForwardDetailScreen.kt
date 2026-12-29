package com.zzh.youchat.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.zzh.youchat.data.model.ForwardItemDto
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.RemoteImage
import com.zzh.youchat.ui.components.formatTimestamp
import kotlinx.serialization.json.Json

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MergedForwardDetailScreen(
    title: String,
    itemsJson: String,
    onBack: () -> Unit
) {
    val parsedItems = remember(itemsJson) {
        val json = Json { ignoreUnknownKeys = true }
        runCatching { json.decodeFromString<List<ForwardItemDto>>(itemsJson) }.getOrDefault(emptyList())
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title.ifBlank { "聊天记录" }) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (parsedItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp)) {
                Text("暂无转发内容明细", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(parsedItems) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = item.senderName.ifBlank { item.senderUid },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = formatTimestamp(item.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (item.msgType == "IMAGE" && (!item.thumbnailUrl.isNullOrBlank() || !item.mediaUrl.isNullOrBlank())) {
                                RemoteImage(
                                    url = item.thumbnailUrl ?: item.mediaUrl,
                                    contentDescription = "转发图片",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.height(140.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                )
                            } else {
                                Text(
                                    text = when (item.msgType) {
                                        "VOICE" -> "[语音] ${item.content}"
                                        "VIDEO" -> "[视频] ${item.fileName ?: item.content}"
                                        "FILE" -> "[文件] ${item.fileName ?: item.content}"
                                        else -> item.content
                                    },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
