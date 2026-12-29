package com.zzh.youchat.ui.screen

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.zzh.youchat.ui.components.YouChatSecondaryButton
import com.zzh.youchat.ui.components.YouChatTextField
import com.zzh.youchat.ui.components.YouChatTopBar
import com.zzh.youchat.ui.theme.YouChatTheme

@Composable
fun GroupSearchScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onJoinGroup: (gid: String, reason: String) -> Unit
) {
    val colors = YouChatTheme.colors
    var keyword by remember { mutableStateOf("") }
    var hasSearched by remember { mutableStateOf(false) }
    var joinTargetGid by remember { mutableStateOf<String?>(null) }
    var joinReason by remember { mutableStateOf("") }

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
        YouChatTopBar(title = "搜索群聊", onBack = onBack)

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
                    placeholder = "输入群名称或群 ID",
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

            if (state.groupSearchResults.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        icon = if (hasSearched) AppIcons.Search else AppIcons.Group,
                        title = if (hasSearched) "未找到匹配群聊" else "发现群聊",
                        subtitle = if (hasSearched) "检查群名称或群 ID 后重试" else "输入群名称或群 ID 搜索并加入群聊"
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    item(key = "grp_hdr") {
                        SectionHeader("搜索结果 · ${state.groupSearchResults.size}")
                    }
                    item(key = "grp_card") {
                        SectionCard {
                            state.groupSearchResults.forEachIndexed { idx, g ->
                                val alreadyMember = state.groups.any { it.gid == g.gid }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarCircle(
                                        name = g.groupName,
                                        size = 46.dp,
                                        avatarUrl = g.avatarUrl,
                                        isGroup = true
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = g.groupName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (g.joinApprovalRequired) {
                                                StatusPill("需审批", colors.warning, colors.warningSoft)
                                            }
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "ID: ${g.gid} · ${g.memberCount} 位成员",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    if (alreadyMember) {
                                        StatusPill("已加入", colors.success, colors.successSoft)
                                    } else {
                                        YouChatPrimaryButton(
                                            text = if (g.joinApprovalRequired) "申请" else "加入",
                                            height = 34.dp,
                                            onClick = {
                                                if (g.joinApprovalRequired) {
                                                    joinReason = ""
                                                    joinTargetGid = g.gid
                                                } else {
                                                    onJoinGroup(g.gid, "")
                                                }
                                            }
                                        )
                                    }
                                }
                                if (idx < state.groupSearchResults.lastIndex) {
                                    HairlineDivider(startIndent = 72.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    joinTargetGid?.let { gid ->
        Dialog(
            onDismissRequest = { joinTargetGid = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                shape = RoundedCornerShape(22.dp),
                color = colors.surface,
                border = BorderStroke(0.6.dp, colors.hairline)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "申请加入群聊",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    YouChatTextField(
                        value = joinReason,
                        onValueChange = { joinReason = it },
                        label = "验证信息（可选）",
                        placeholder = "请填写申请理由…",
                        singleLine = false,
                        maxLines = 3
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        YouChatSecondaryButton(
                            text = "取消",
                            onClick = { joinTargetGid = null },
                            height = 44.dp,
                            modifier = Modifier.weight(1f)
                        )
                        YouChatPrimaryButton(
                            text = "发送申请",
                            onClick = {
                                onJoinGroup(gid, joinReason)
                                joinTargetGid = null
                            },
                            height = 44.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
