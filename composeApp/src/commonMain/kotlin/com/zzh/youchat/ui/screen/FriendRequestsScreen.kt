package com.zzh.youchat.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.EmptyStateView
import com.zzh.youchat.ui.components.SectionCard
import com.zzh.youchat.ui.components.StatusPill
import com.zzh.youchat.ui.components.YouChatDangerButton
import com.zzh.youchat.ui.components.YouChatIconButton
import com.zzh.youchat.ui.components.YouChatPrimaryButton
import com.zzh.youchat.ui.components.YouChatSecondaryButton
import com.zzh.youchat.ui.components.YouChatSegmentedControl
import com.zzh.youchat.ui.components.YouChatTopBar
import com.zzh.youchat.ui.theme.YouChatTheme

@Composable
fun FriendRequestsScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onHandle: (applyId: Long, action: String) -> Unit
) {
    val colors = YouChatTheme.colors
    var selectedSegment by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { onRefresh() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        YouChatTopBar(
            title = "新的朋友",
            onBack = onBack,
            actions = {
                YouChatIconButton(
                    icon = AppIcons.Refresh,
                    contentDescription = "刷新",
                    size = 34.dp,
                    iconSize = 18.dp,
                    containerColor = Color.Transparent,
                    contentColor = colors.textSecondary,
                    onClick = onRefresh
                )
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            YouChatSegmentedControl(
                options = listOf("收到的 (${state.incomingApplies.size})", "发出的 (${state.outgoingApplies.size})"),
                selectedIndex = selectedSegment,
                onSelect = { selectedSegment = it }
            )

            if (selectedSegment == 0) {
                if (state.incomingApplies.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        EmptyStateView(
                            icon = AppIcons.NotificationsActive,
                            title = "暂无收到的申请",
                            subtitle = "当有新朋友添加你时会显示在这里"
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.incomingApplies, key = { "in_${it.applyId}" }) { apply ->
                            val name = apply.peer?.displayName ?: apply.applicantId
                            val (statusText, statusFg, statusBg) = statusBadge(apply.status, colors)
                            SectionCard {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AvatarCircle(name = name, size = 44.dp, avatarUrl = apply.peer?.avatarUrl)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = apply.applyInfo?.takeIf { it.isNotBlank() } ?: "请求添加你为好友",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (apply.status != "NOT_OPERATED") {
                                            Spacer(Modifier.width(8.dp))
                                            StatusPill(statusText, statusFg, statusBg)
                                        }
                                    }

                                    if (apply.status == "NOT_OPERATED") {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            YouChatPrimaryButton(
                                                text = "同意",
                                                height = 38.dp,
                                                onClick = { onHandle(apply.applyId, "ACCEPT") },
                                                modifier = Modifier.weight(1f)
                                            )
                                            YouChatSecondaryButton(
                                                text = "拒绝",
                                                height = 38.dp,
                                                onClick = { onHandle(apply.applyId, "REJECT") },
                                                modifier = Modifier.weight(1f)
                                            )
                                            YouChatDangerButton(
                                                text = "拉黑",
                                                soft = true,
                                                height = 38.dp,
                                                onClick = { onHandle(apply.applyId, "BLOCK") }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (state.outgoingApplies.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        EmptyStateView(
                            icon = AppIcons.PersonAdd,
                            title = "暂无发出的申请",
                            subtitle = "主动发起的好友申请状态会在这里展示"
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.outgoingApplies, key = { "out_${it.applyId}" }) { apply ->
                            val name = apply.peer?.displayName ?: apply.contactId
                            val (statusText, statusFg, statusBg) = statusBadge(apply.status, colors)
                            SectionCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarCircle(name = name, size = 44.dp, avatarUrl = apply.peer?.avatarUrl)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = apply.applyInfo?.takeIf { it.isNotBlank() } ?: "已发送好友申请",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    StatusPill(statusText, statusFg, statusBg)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun statusBadge(status: String, colors: com.zzh.youchat.ui.theme.YouChatColors): Triple<String, Color, Color> =
    when (status) {
        "NOT_OPERATED" -> Triple("待处理", colors.warning, colors.warningSoft)
        "ACCEPTED" -> Triple("已同意", colors.success, colors.successSoft)
        "REJECTED" -> Triple("已拒绝", colors.textSecondary, colors.surfaceSubtle)
        "REJECTED_AND_BLACKLISTED" -> Triple("已拉黑", colors.danger, colors.dangerSoft)
        else -> Triple(status, colors.textSecondary, colors.surfaceSubtle)
    }
