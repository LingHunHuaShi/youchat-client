package com.zzh.youchat.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.EmptyStateView
import com.zzh.youchat.ui.components.HairlineDivider
import com.zzh.youchat.ui.components.SectionCard
import com.zzh.youchat.ui.components.SectionHeader
import com.zzh.youchat.ui.components.StatusPill
import com.zzh.youchat.ui.components.YouChatPrimaryButton
import com.zzh.youchat.ui.components.YouChatSearchBar
import com.zzh.youchat.ui.components.YouChatTextField
import com.zzh.youchat.ui.components.YouChatTopBar
import com.zzh.youchat.ui.theme.YouChatTheme

@Composable
fun AddFriendScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onApply: (targetUid: String, greeting: String) -> Unit
) {
    val colors = YouChatTheme.colors
    var keyword by remember { mutableStateOf("") }
    var greeting by remember { mutableStateOf("你好，我是 ${state.currentUser?.displayName ?: ""}") }
    var hasSearched by remember { mutableStateOf(false) }
    val myUid = state.session?.uid
    val friendIds = remember(state.contacts) { state.contacts.map { it.contactId }.toSet() }

    fun triggerSearch() {
        if (keyword.isNotBlank() && !state.isLoading) {
            hasSearched = true
            onSearch(keyword.trim())
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        YouChatTopBar(title = "添加好友", onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                YouChatSearchBar(
                    value = keyword,
                    onValueChange = { keyword = it },
                    placeholder = "输入 UID / 邮箱 / 昵称",
                    onSearch = ::triggerSearch,
                    modifier = Modifier.weight(1f)
                )
                YouChatPrimaryButton(
                    text = "搜索",
                    enabled = keyword.isNotBlank() && !state.isLoading,
                    loading = state.isLoading,
                    height = 42.dp,
                    onClick = ::triggerSearch
                )
            }

            SectionCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    YouChatTextField(
                        value = greeting,
                        onValueChange = { greeting = it },
                        label = "验证消息（可选）",
                        placeholder = "介绍一下自己…",
                        singleLine = true
                    )
                }
            }

            if (state.searchResults.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        icon = if (hasSearched) AppIcons.Search else AppIcons.PersonAdd,
                        title = if (hasSearched) "未找到匹配用户" else "搜索新朋友",
                        subtitle = if (hasSearched) "核对 UID、邮箱或昵称后再试试" else "输入对方的 UID、邮箱或昵称发起好友申请"
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    item(key = "results_hdr") {
                        SectionHeader("搜索结果 · ${state.searchResults.size}")
                    }
                    item(key = "results_card") {
                        SectionCard {
                            state.searchResults.forEachIndexed { idx, user ->
                                val isSelf = user.uid == myUid
                                val isFriend = friendIds.contains(user.uid)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarCircle(
                                        name = user.displayName,
                                        size = 46.dp,
                                        online = user.online,
                                        avatarUrl = user.avatarUrl
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = user.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "UID: ${user.uid}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    when {
                                        isSelf -> StatusPill("我自己", colors.textSecondary, colors.surfaceSubtle)
                                        isFriend -> StatusPill("已是好友", colors.success, colors.successSoft)
                                        else -> YouChatPrimaryButton(
                                            text = "添加",
                                            height = 34.dp,
                                            onClick = { onApply(user.uid, greeting) },
                                            modifier = Modifier.wrapContentWidth()
                                        )
                                    }
                                }
                                if (idx < state.searchResults.lastIndex) {
                                    HairlineDivider(startIndent = 72.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
