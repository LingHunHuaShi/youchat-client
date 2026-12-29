package com.zzh.youchat.ui.screen

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.zzh.youchat.network.WsConnectionState
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.HairlineDivider
import com.zzh.youchat.ui.components.YouChatBottomBar
import com.zzh.youchat.ui.components.YouChatIconButton
import com.zzh.youchat.ui.components.YouChatMainHeader
import com.zzh.youchat.ui.theme.YouChatTheme

@Composable
fun MainScreen(
    state: YouChatUiState,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onRefreshAll: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onSearchMessages: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onToggleMute: (String) -> Unit,
    onClearHistory: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onStartChatWithFriend: (String) -> Unit,
    onUpdateContactMeta: (String, String, String) -> Unit,
    onBlockUser: (String) -> Unit,
    onDeleteFriend: (String) -> Unit,
    onNavigateAddFriend: () -> Unit,
    onNavigateFriendRequests: () -> Unit,
    onNavigateCreateGroup: () -> Unit,
    onNavigateGroupSearch: () -> Unit,
    onNavigateGroupDetail: (String) -> Unit,
    onNavigateBlacklist: () -> Unit,
    onNavigateProfileEdit: () -> Unit,
    onNavigateNotificationSettings: () -> Unit,
    onNavigateSettings: () -> Unit,
    onLogout: () -> Unit
) {
    val colors = YouChatTheme.colors
    var showAddMenu by remember { mutableStateOf(false) }

    val titles = listOf("消息", "通讯录", "我的")
    val connDotColor = when (state.wsState) {
        WsConnectionState.CONNECTED -> colors.online
        WsConnectionState.CONNECTING -> colors.warning
        WsConnectionState.DISCONNECTED -> colors.danger
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        YouChatMainHeader(
            title = titles[selectedTab],
            subtitleSlot = {
                if (selectedTab == 0) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(connDotColor)
                    )
                }
            },
            actions = {
                when (selectedTab) {
                    0 -> {
                        YouChatIconButton(
                            icon = AppIcons.Refresh,
                            contentDescription = "刷新",
                            onClick = onRefreshAll,
                            containerColor = colors.surface,
                            contentColor = colors.textSecondary
                        )
                        Box {
                            YouChatIconButton(
                                icon = AppIcons.Add,
                                contentDescription = "更多操作",
                                onClick = { showAddMenu = true },
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            )
                            MaterialTheme(
                                shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(16.dp))
                            ) {
                                DropdownMenu(
                                    expanded = showAddMenu,
                                    onDismissRequest = { showAddMenu = false },
                                    containerColor = colors.surface
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("添加好友", color = colors.textPrimary) },
                                        leadingIcon = {
                                            Icon(AppIcons.PersonAdd, contentDescription = null, tint = colors.accent)
                                        },
                                        onClick = { showAddMenu = false; onNavigateAddFriend() }
                                    )
                                    HairlineDivider(startIndent = 12.dp, endIndent = 12.dp)
                                    DropdownMenuItem(
                                        text = { Text("发起群聊", color = colors.textPrimary) },
                                        leadingIcon = {
                                            Icon(AppIcons.Group, contentDescription = null, tint = colors.accent)
                                        },
                                        onClick = { showAddMenu = false; onNavigateCreateGroup() }
                                    )
                                    HairlineDivider(startIndent = 12.dp, endIndent = 12.dp)
                                    DropdownMenuItem(
                                        text = { Text("搜索群聊", color = colors.textPrimary) },
                                        leadingIcon = {
                                            Icon(AppIcons.Search, contentDescription = null, tint = colors.accent)
                                        },
                                        onClick = { showAddMenu = false; onNavigateGroupSearch() }
                                    )
                                }
                            }
                        }
                    }
                    1 -> {
                        YouChatIconButton(
                            icon = AppIcons.PersonAdd,
                            contentDescription = "添加好友",
                            onClick = onNavigateAddFriend,
                            containerColor = colors.surface,
                            contentColor = colors.textPrimary
                        )
                        YouChatIconButton(
                            icon = AppIcons.Group,
                            contentDescription = "发起群聊",
                            onClick = onNavigateCreateGroup,
                            containerColor = colors.accentSoft,
                            contentColor = colors.accent
                        )
                    }
                    else -> {
                        YouChatIconButton(
                            icon = AppIcons.Settings,
                            contentDescription = "设置",
                            onClick = onNavigateSettings,
                            containerColor = colors.surface,
                            contentColor = colors.textPrimary
                        )
                    }
                }
            }
        )

        Crossfade(
            targetState = selectedTab,
            animationSpec = tween(160),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = "main_tab_crossfade"
        ) { tab ->
            when (tab) {
                0 -> ChatListTab(
                    state = state,
                    onOpenConversation = onOpenConversation,
                    onSearchMessages = onSearchMessages,
                    onTogglePin = onTogglePin,
                    onToggleMute = onToggleMute,
                    onClearHistory = onClearHistory,
                    onDeleteConversation = onDeleteConversation,
                    onCreateGroup = onNavigateCreateGroup
                )
                1 -> ContactsTab(
                    state = state,
                    onOpenRequests = onNavigateFriendRequests,
                    onOpenGroupSearch = onNavigateGroupSearch,
                    onCreateGroup = onNavigateCreateGroup,
                    onOpenGroupDetail = onNavigateGroupDetail,
                    onOpenGroupChat = onOpenConversation,
                    onOpenBlacklist = onNavigateBlacklist,
                    onStartChat = onStartChatWithFriend,
                    onUpdateContactMeta = onUpdateContactMeta,
                    onBlockUser = onBlockUser,
                    onDeleteFriend = onDeleteFriend
                )
                else -> MineTab(
                    state = state,
                    onEditProfile = onNavigateProfileEdit,
                    onOpenNotificationSettings = onNavigateNotificationSettings,
                    onOpenSettings = onNavigateSettings,
                    onLogout = onLogout
                )
            }
        }

        YouChatBottomBar(
            selectedTab = selectedTab,
            totalUnread = state.totalUnread,
            totalContactsBadge = state.totalContactsBadge,
            onSelectTab = onSelectTab
        )
    }
}
