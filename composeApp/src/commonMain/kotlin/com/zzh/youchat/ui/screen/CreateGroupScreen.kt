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
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGroupScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
    onCreate: (groupName: String, groupNotice: String, joinApprovalRequired: Boolean, memberUids: List<String>) -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    var groupNotice by remember { mutableStateOf("") }
    var joinApprovalRequired by remember { mutableStateOf(false) }
    var selectedUids by remember { mutableStateOf(setOf<String>()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("发起群聊") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(
                        enabled = groupName.isNotBlank() && !state.isLoading,
                        onClick = {
                            onCreate(groupName, groupNotice, joinApprovalRequired, selectedUids.toList())
                        }
                    ) {
                        Text("创建(${selectedUids.size + 1})")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = groupName,
                onValueChange = { groupName = it },
                label = { Text("群名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = groupNotice,
                onValueChange = { groupNotice = it },
                label = { Text("群公告（可选）") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("入群需要群主/管理员审批", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = joinApprovalRequired,
                    onCheckedChange = { joinApprovalRequired = it }
                )
            }
            HorizontalDivider()
            Text(
                text = "选择初始好友（已选 ${selectedUids.size} 人）",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                items(state.contacts, key = { it.contactId }) { contact ->
                    val checked = selectedUids.contains(contact.contactId)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedUids = if (checked) selectedUids - contact.contactId
                                else selectedUids + contact.contactId
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (checked) AppIcons.CheckBox else AppIcons.CheckBoxOutlineBlank,
                            contentDescription = null,
                            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(12.dp))
                        AvatarCircle(
                            name = contact.displayName,
                            size = 40.dp,
                            online = contact.user?.online,
                            avatarUrl = contact.user?.avatarUrl
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(contact.displayName, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = contact.contactId,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(start = 76.dp))
                }
            }
        }
    }
}
