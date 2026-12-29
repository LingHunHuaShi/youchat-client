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
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddMenu by remember { mutableStateOf(false) }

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
                        Box {
                            IconButton(onClick = { showAddMenu = true }) {
                                Icon(AppIcons.Add, contentDescription = "更多操作")
                            }
                            DropdownMenu(
                                expanded = showAddMenu,
                                onDismissRequest = { showAddMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("添加好友") },
                                    leadingIcon = { Icon(AppIcons.PersonAdd, contentDescription = null) },
                                    onClick = { showAddMenu = false; onNavigateAddFriend() }
                                )
                                DropdownMenuItem(
                                    text = { Text("发起群聊") },
                                    leadingIcon = { Icon(AppIcons.Group, contentDescription = null) },
                                    onClick = { showAddMenu = false; onNavigateCreateGroup() }
                                )
                                DropdownMenuItem(
                                    text = { Text("搜索群聊") },
                                    leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                                    onClick = { showAddMenu = false; onNavigateGroupSearch() }
                                )
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0 || selectedTab == 1) {
                FloatingActionButton(onClick = { if (selectedTab == 0) onNavigateCreateGroup() else onNavigateAddFriend() }) {
                    Icon(
                        if (selectedTab == 0) AppIcons.Group else AppIcons.PersonAdd,
                        contentDescription = if (selectedTab == 0) "发起群聊" else "添加好友"
                    )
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
                                if (state.totalContactsBadge > 0) {
                                    Badge { Text(state.totalContactsBadge.toString()) }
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
