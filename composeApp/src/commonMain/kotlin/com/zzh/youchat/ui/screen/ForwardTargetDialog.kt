package com.zzh.youchat.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zzh.youchat.data.model.ConversationDto
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle

@Composable
fun ForwardTargetDialog(
    mode: String,
    conversations: List<ConversationDto>,
    onDismiss: () -> Unit,
    onConfirm: (targetConversationIds: List<String>, title: String?) -> Unit
) {
    var selected by remember { mutableStateOf(setOf<String>()) }
    var mergedTitle by remember { mutableStateOf("聊天记录") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (mode == "MERGED") "合并转发给" else "转发给") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mode == "MERGED") {
                    OutlinedTextField(
                        value = mergedTitle,
                        onValueChange = { mergedTitle = it },
                        label = { Text("转发标题") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                    items(conversations.filterNot { it.dissolved }, key = { it.conversationId }) { conv ->
                        val checked = selected.contains(conv.conversationId)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (checked) selected - conv.conversationId
                                    else selected + conv.conversationId
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (checked) AppIcons.CheckBox else AppIcons.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(10.dp))
                            AvatarCircle(
                                name = conv.displayTitle,
                                size = 36.dp,
                                avatarUrl = conv.displayAvatarUrl
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(conv.displayTitle, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selected.isNotEmpty(),
                onClick = {
                    onConfirm(selected.toList(), if (mode == "MERGED") mergedTitle.trim().ifBlank { "聊天记录" } else null)
                }
            ) {
                Text("发送(${selected.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
