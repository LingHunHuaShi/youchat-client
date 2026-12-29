package com.zzh.youchat.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.zzh.youchat.platform.NotificationTapTarget
import com.zzh.youchat.state.YouChatAppState
import com.zzh.youchat.ui.screen.*
import com.zzh.youchat.ui.theme.YouChatTheme

sealed interface Screen {
    data object Login : Screen
    data object Register : Screen
    data object Main : Screen
    data class ChatDetail(val conversationId: String) : Screen
    data object AddFriend : Screen
    data object FriendRequests : Screen
    data object ProfileEdit : Screen
    data object Settings : Screen
    data object NotificationSettings : Screen
}

@Composable
fun YouChatApp() {
    val appState = remember { YouChatAppState() }
    val state by appState.uiState.collectAsState()
    val pendingTap by appState.pendingNotificationTap.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentScreen by remember {
        mutableStateOf<Screen>(if (state.isLoggedIn) Screen.Main else Screen.Login)
    }

    // Ensure session expiration always navigates back to Login
    LaunchedEffect(state.isLoggedIn) {
        if (!state.isLoggedIn && currentScreen !is Screen.Login && currentScreen !is Screen.Register) {
            currentScreen = Screen.Login
        }
    }

    // Route notification taps (cold start, background resume, or switching active chat)
    LaunchedEffect(pendingTap, state.isLoggedIn) {
        val target = pendingTap ?: return@LaunchedEffect
        if (!state.isLoggedIn) return@LaunchedEffect
        when (target) {
            is NotificationTapTarget.Conversation -> {
                appState.openConversation(target.conversationId)
                currentScreen = Screen.ChatDetail(target.conversationId)
            }
            is NotificationTapTarget.FriendRequests -> {
                appState.closeConversation()
                appState.refreshApplies()
                currentScreen = Screen.FriendRequests
            }
        }
        appState.consumeNotificationTap()
    }

    LaunchedEffect(state.errorMessage, state.infoMessage) {
        val msg = state.errorMessage ?: state.infoMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            appState.clearBanners()
        }
    }

    YouChatTheme {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            modifier = Modifier.fillMaxSize()
        ) { outerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(outerPadding)) {
                when (val screen = currentScreen) {
                    is Screen.Login -> LoginScreen(
                        state = state,
                        onRefreshCaptcha = appState::fetchCaptcha,
                        onLogin = { email, pwd, cap ->
                            appState.login(email, pwd, cap) {
                                currentScreen = Screen.Main
                            }
                        },
                        onNavigateRegister = { currentScreen = Screen.Register },
                        onUpdateServer = appState::updateServerUrl
                    )

                    is Screen.Register -> RegisterScreen(
                        state = state,
                        onBack = { currentScreen = Screen.Login },
                        onRefreshCaptcha = appState::fetchCaptcha,
                        onRegister = { email, nick, pwd, cap ->
                            appState.register(email, nick, pwd, cap) {
                                currentScreen = Screen.Login
                            }
                        }
                    )

                    is Screen.Main -> MainScreen(
                        state = state,
                        onRefreshAll = appState::refreshAll,
                        onOpenConversation = { cid ->
                            appState.openConversation(cid)
                            currentScreen = Screen.ChatDetail(cid)
                        },
                        onStartChatWithFriend = { peerUid ->
                            appState.openDirectChat(peerUid) { cid ->
                                currentScreen = Screen.ChatDetail(cid)
                            }
                        },
                        onDeleteFriend = appState::deleteFriend,
                        onNavigateAddFriend = { currentScreen = Screen.AddFriend },
                        onNavigateFriendRequests = { currentScreen = Screen.FriendRequests },
                        onNavigateProfileEdit = { currentScreen = Screen.ProfileEdit },
                        onNavigateNotificationSettings = { currentScreen = Screen.NotificationSettings },
                        onNavigateSettings = { currentScreen = Screen.Settings },
                        onLogout = {
                            appState.logout {
                                currentScreen = Screen.Login
                            }
                        }
                    )

                    is Screen.ChatDetail -> ChatDetailScreen(
                        conversationId = screen.conversationId,
                        state = state,
                        onBack = {
                            appState.closeConversation()
                            currentScreen = Screen.Main
                        },
                        onToggleMute = { appState.toggleConversationMute(screen.conversationId) },
                        onDraftChanged = { text -> appState.saveDraft(screen.conversationId, text) },
                        onSend = { content -> appState.sendMessage(screen.conversationId, content) },
                        onRetry = { msg ->
                            appState.sendMessage(screen.conversationId, msg.content, retryClientMsgId = msg.clientMsgId)
                        }
                    )

                    is Screen.AddFriend -> AddFriendScreen(
                        state = state,
                        onBack = { currentScreen = Screen.Main },
                        onSearch = appState::searchUsers,
                        onApply = appState::applyFriend
                    )

                    is Screen.FriendRequests -> FriendRequestsScreen(
                        state = state,
                        onBack = { currentScreen = Screen.Main },
                        onRefresh = appState::refreshApplies,
                        onHandle = appState::handleApply
                    )

                    is Screen.ProfileEdit -> ProfileEditScreen(
                        state = state,
                        onBack = { currentScreen = Screen.Main },
                        onSaveProfile = appState::updateProfile,
                        onChangePassword = { oldP, newP ->
                            appState.changePassword(oldP, newP) { currentScreen = Screen.Main }
                        }
                    )

                    is Screen.Settings -> SettingsScreen(
                        state = state,
                        onBack = { currentScreen = Screen.Main },
                        onOpenNotificationSettings = { currentScreen = Screen.NotificationSettings },
                        onUpdateServer = appState::updateServerUrl,
                        onClearCache = appState::clearLocalCache
                    )

                    is Screen.NotificationSettings -> NotificationSettingsScreen(
                        state = state,
                        pushProviderName = appState.pushProviderName,
                        platformName = appState.platformName,
                        onBack = { currentScreen = Screen.Main },
                        onRequestPermission = appState::requestNotificationPermission,
                        onOpenSystemSettings = appState::openSystemNotificationSettings,
                        onRefreshRegistration = appState::refreshPushRegistration,
                        onUpdateSettings = appState::updatePushSettings,
                        onUnmuteConversation = { cid -> appState.setConversationMuted(cid, false) },
                        onSendTestPush = appState::sendTestPush
                    )
                }
            }
        }
    }
}
