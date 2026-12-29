package com.zzh.youchat.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.CircularCheck
import com.zzh.youchat.ui.components.EmptyStateView
import com.zzh.youchat.ui.components.HairlineDivider
import com.zzh.youchat.ui.components.SectionCard
import com.zzh.youchat.ui.components.SectionHeader
import com.zzh.youchat.ui.components.SettingsSwitchRow
import com.zzh.youchat.ui.components.YouChatTextField
import com.zzh.youchat.ui.components.YouChatTopBar
import com.zzh.youchat.ui.theme.YouChatTheme

@Composable
fun CreateGroupScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
    onCreate: (groupName: String, groupNotice: String, joinApprovalRequired: Boolean, memberUids: List<String>) -> Unit
) {
    val colors = YouChatTheme.colors
    var groupName by remember { mutableStateOf("") }
    var groupNotice by remember { mutableStateOf("") }
    var joinApprovalRequired by remember { mutableStateOf(false) }
    var selectedUids by remember { mutableStateOf(setOf<String>()) }

    val canCreate = groupName.isNotBlank() && !state.isLoading

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        YouChatTopBar(
            title = "发起群聊",
            onBack = onBack,
            actions = {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (canCreate) colors.accent else colors.surfaceSubtle)
                        .clickable(enabled = canCreate) {
                            onCreate(groupName, groupNotice, joinApprovalRequired, selectedUids.toList())
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "创建 (${selectedUids.size + 1})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (canCreate) Color.White else colors.textTertiary
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "group_info") {
                SectionCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        YouChatTextField(
                            value = groupName,
                            onValueChange = { groupName = it },
                            label = "群名称",
                            placeholder = "给群聊起个名字",
                            singleLine = true
                        )
                        YouChatTextField(
                            value = groupNotice,
                            onValueChange = { groupNotice = it },
                            label = "群公告（可选）",
                            placeholder = "写一句群介绍或规则…",
                            singleLine = false,
                            maxLines = 3
                        )
                    }
                    HairlineDivider()
                    SettingsSwitchRow(
                        title = "入群审批",
                        subtitle = "新成员加入需群主或管理员同意",
                        checked = joinApprovalRequired,
                        onCheckedChange = { joinApprovalRequired = it }
                    )
                }
            }

            item(key = "selected_strip") {
                AnimatedVisibility(
                    visible = selectedUids.isNotEmpty(),
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    val chosen = state.contacts.filter { selectedUids.contains(it.contactId) }
                    Column {
                        SectionHeader("已选择 · ${chosen.size} 人")
                        Spacer(Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(chosen, key = { "chip_${it.contactId}" }) { c ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.accentSoft)
                                        .clickable { selectedUids = selectedUids - c.contactId }
                                        .padding(start = 4.dp, end = 9.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AvatarCircle(name = c.displayName, size = 24.dp, avatarUrl = c.user?.avatarUrl)
                                    Text(
                                        text = c.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.accent,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = AppIcons.Close,
                                        contentDescription = "移除",
                                        tint = colors.accent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "friends_hdr") {
                SectionHeader("选择初始好友")
            }

            if (state.contacts.isEmpty()) {
                item(key = "no_contacts") {
                    SectionCard {
                        EmptyStateView(
                            icon = AppIcons.Group,
                            title = "暂无好友可选",
                            subtitle = "你也可以先直接创建群聊，稍后再邀请成员"
                        )
                    }
                }
            } else {
                item(key = "friends_card") {
                    SectionCard {
                        state.contacts.forEachIndexed { idx, contact ->
                            val checked = selectedUids.contains(contact.contactId)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedUids = if (checked) selectedUids - contact.contactId
                                        else selectedUids + contact.contactId
                                    }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularCheck(checked = checked)
                                Spacer(Modifier.width(12.dp))
                                AvatarCircle(
                                    name = contact.displayName,
                                    size = 42.dp,
                                    online = contact.user?.online,
                                    avatarUrl = contact.user?.avatarUrl
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contact.displayName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = contact.contactId,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (idx < state.contacts.lastIndex) {
                                HairlineDivider(startIndent = 102.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}
