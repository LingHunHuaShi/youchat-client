package com.zzh.youchat.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.zzh.youchat.data.model.ConversationDto
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.CircularCheck
import com.zzh.youchat.ui.components.HairlineDivider
import com.zzh.youchat.ui.components.YouChatPrimaryButton
import com.zzh.youchat.ui.components.YouChatSearchBar
import com.zzh.youchat.ui.components.YouChatSecondaryButton
import com.zzh.youchat.ui.components.YouChatTextField
import com.zzh.youchat.ui.theme.YouChatTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardTargetDialog(
    mode: String,
    conversations: List<ConversationDto>,
    onDismiss: () -> Unit,
    onConfirm: (targetConversationIds: List<String>, title: String?) -> Unit
) {
    val colors = YouChatTheme.colors
    var selected by remember { mutableStateOf(setOf<String>()) }
    var mergedTitle by remember { mutableStateOf("聊天记录") }
    var query by remember { mutableStateOf("") }

    val available = remember(conversations, query) {
        conversations
            .filterNot { it.dissolved }
            .filter { query.isBlank() || it.displayTitle.contains(query, ignoreCase = true) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        scrimColor = colors.scrim,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.hairline)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (mode == "MERGED") "合并转发给" else "转发给",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )

            YouChatSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "搜索会话",
                modifier = Modifier.fillMaxWidth()
            )

            if (mode == "MERGED") {
                YouChatTextField(
                    value = mergedTitle,
                    onValueChange = { mergedTitle = it },
                    label = "转发标题",
                    placeholder = "聊天记录",
                    singleLine = true
                )
            }

            if (available.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("没有可选会话", style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceSubtle)
                ) {
                    itemsIndexed(available, key = { _, c -> c.conversationId }) { idx, conv ->
                        val checked = selected.contains(conv.conversationId)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (checked) selected - conv.conversationId
                                    else selected + conv.conversationId
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularCheck(checked = checked)
                            Spacer(Modifier.width(12.dp))
                            AvatarCircle(
                                name = conv.displayTitle,
                                size = 38.dp,
                                avatarUrl = conv.displayAvatarUrl,
                                isGroup = conv.isGroup
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = conv.displayTitle,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textPrimary
                            )
                        }
                        if (idx < available.lastIndex) {
                            HairlineDivider(startIndent = 98.dp)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                YouChatSecondaryButton(
                    text = "取消",
                    onClick = onDismiss,
                    height = 46.dp,
                    modifier = Modifier.weight(1f)
                )
                YouChatPrimaryButton(
                    text = if (selected.isEmpty()) "发送" else "发送 (${selected.size})",
                    enabled = selected.isNotEmpty(),
                    height = 46.dp,
                    onClick = {
                        onConfirm(
                            selected.toList(),
                            if (mode == "MERGED") mergedTitle.trim().ifBlank { "聊天记录" } else null
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
