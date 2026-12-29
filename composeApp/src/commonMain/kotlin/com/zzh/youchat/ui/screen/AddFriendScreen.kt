package com.zzh.youchat.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AvatarCircle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFriendScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onApply: (targetUid: String, greeting: String) -> Unit
) {
    var keyword by remember { mutableStateOf("") }
    var greeting by remember { mutableStateOf("你好，我是 ${state.currentUser?.displayName ?: ""}") }
    val myUid = state.session?.uid
    val friendIds = remember(state.contacts) { state.contacts.map { it.contactId }.toSet() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("添加好友") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    label = { Text("输入 UID / 邮箱 / 昵称") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onSearch(keyword) },
                    enabled = keyword.isNotBlank() && !state.isLoading
                ) {
                    Text("搜索")
                }
            }

            OutlinedTextField(
                value = greeting,
                onValueChange = { greeting = it },
                label = { Text("验证消息（可选）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.searchResults, key = { it.uid }) { user ->
                    val isSelf = user.uid == myUid
                    val isFriend = friendIds.contains(user.uid)
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarCircle(name = user.displayName, size = 44.dp, online = user.online)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "UID: ${user.uid}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            when {
                                isSelf -> Text("我自己", style = MaterialTheme.typography.labelMedium)
                                isFriend -> Text("已是好友", style = MaterialTheme.typography.labelMedium)
                                else -> Button(onClick = { onApply(user.uid, greeting) }) {
                                    Text("添加")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
