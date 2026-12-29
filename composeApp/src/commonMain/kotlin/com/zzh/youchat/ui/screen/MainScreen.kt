package com.zzh.youchat.ui.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    state: YouChatUiState,
    onRefreshAll: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onStartChatWithFriend: (String) -> Unit,
    onDeleteFriend: (String) -> Unit,
    onNavigateAddFriend: () -> Unit,
    onNavigateFriendRequests: () -> Unit,
    onNavigateProfileEdit: () -> Unit,
    onNavigateNotificationSettings: () -> Unit,
    onNavigateSettings: () -> Unit,
    onLogout: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    val titles = listOf("聊天", "通讯录", "我的")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titles[selectedTab]) },
                actions = {
                    if (selectedTab != 2) {
                        IconButton(onClick = onRefreshAll) {
                            Icon(AppIcons.Refresh, contentDescription = "刷新")
                        }
                        IconButton(onClick = onNavigateAddFriend) {
                            Icon(AppIcons.PersonAdd, contentDescription = "添加好友")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0 || selectedTab == 1) {
                FloatingActionButton(onClick = onNavigateAddFriend) {
                    Icon(AppIcons.PersonAdd, contentDescription = "添加好友")
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (state.totalUnread > 0) {
                                    Badge {
                                        Text(if (state.totalUnread > 99) "99+" else state.totalUnread.toString())
                                    }
                                }
                            }
                        ) {
                            Icon(AppIcons.ChatBubbleOutline, contentDescription = "聊天")
                        }
                    },
                    label = { Text("聊天") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (state.pendingApplyCount > 0) {
                                    Badge { Text(state.pendingApplyCount.toString()) }
                                }
                            }
                        ) {
                            Icon(AppIcons.Contacts, contentDescription = "通讯录")
                        }
                    },
                    label = { Text("通讯录") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(AppIcons.Person, contentDescription = "我的") },
                    label = { Text("我的") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> ChatListTab(state = state, onOpenConversation = onOpenConversation)
                1 -> ContactsTab(
                    state = state,
                    onOpenRequests = onNavigateFriendRequests,
                    onStartChat = onStartChatWithFriend,
                    onDeleteFriend = onDeleteFriend
                )
                2 -> MineTab(
                    state = state,
                    onEditProfile = onNavigateProfileEdit,
                    onOpenNotificationSettings = onNavigateNotificationSettings,
                    onOpenSettings = onNavigateSettings,
                    onLogout = onLogout
                )
            }
        }
    }
}
