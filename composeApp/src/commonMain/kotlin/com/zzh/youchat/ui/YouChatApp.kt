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
    data object CreateGroup : Screen
    data class GroupDetail(val gid: String) : Screen
    data object GroupSearch : Screen
    data object Blacklist : Screen
    data class MergedForwardDetail(val backConversationId: String, val title: String, val itemsJson: String) : Screen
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

    LaunchedEffect(state.isLoggedIn) {
        if (!state.isLoggedIn && currentScreen !is Screen.Login && currentScreen !is Screen.Register) {
            currentScreen = Screen.Login
        }
    }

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
                        onSearchMessages = { q -> appState.searchLocalMessages(q, conversationId = null) },
                        onTogglePin = appState::togglePinConversation,
                        onToggleMute = appState::toggleConversationMute,
                        onClearHistory = appState::clearConversationHistory,
                        onDeleteConversation = { cid -> appState.deleteConversation(cid, clearHistory = false) },
                        onStartChatWithFriend = { peerUid ->
                            appState.openDirectChat(peerUid) { cid ->
                                currentScreen = Screen.ChatDetail(cid)
                            }
                        },
                        onUpdateContactMeta = appState::updateContactMeta,
                        onBlockUser = appState::blockUser,
                        onDeleteFriend = appState::deleteFriend,
                        onNavigateAddFriend = { currentScreen = Screen.AddFriend },
                        onNavigateFriendRequests = { currentScreen = Screen.FriendRequests },
                        onNavigateCreateGroup = { currentScreen = Screen.CreateGroup },
                        onNavigateGroupSearch = { currentScreen = Screen.GroupSearch },
                        onNavigateGroupDetail = { gid -> currentScreen = Screen.GroupDetail(gid) },
                        onNavigateBlacklist = { currentScreen = Screen.Blacklist },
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
                        onOpenGroupDetail = { gid -> currentScreen = Screen.GroupDetail(gid) },
                        onClearHistory = { appState.clearConversationHistory(screen.conversationId) },
                        onSearchInChat = { q -> appState.searchLocalMessages(q, conversationId = screen.conversationId) },
                        onLoadOlder = { appState.loadOlderMessages(screen.conversationId) },
                        onDraftChanged = { text ->
                            appState.saveDraft(screen.conversationId, text)
                            if (text.isNotBlank()) appState.notifyTyping(screen.conversationId)
                        },
                        onSend = { content, mentions ->
                            appState.sendMessage(screen.conversationId, content, mentionedUids = mentions)
                        },
                        onRetry = { msg ->
                            appState.sendMessage(screen.conversationId, msg.content, retryClientMsgId = msg.clientMsgId)
                        },
                        onPickImage = { appState.pickAndSendImage(screen.conversationId) },
                        onPickVideo = { appState.pickAndSendVideo(screen.conversationId) },
                        onPickFile = { appState.pickAndSendFile(screen.conversationId) },
                        onStartVoice = appState::startVoiceRecording,
                        onStopVoice = { appState.stopAndSendVoiceRecording(screen.conversationId) },
                        onCancelVoice = appState::cancelVoiceRecording,
                        onTogglePlayAudio = appState::togglePlayAudio,
                        onOpenVideo = appState::openVideoMessage,
                        onOpenFile = appState::openFileMessage,
                        onSetReply = appState::setReplyingTo,
                        onRecall = { msgId -> appState.recallMessage(screen.conversationId, msgId) },
                        onDeleteLocal = { msg -> appState.deleteMessageLocal(screen.conversationId, msg) },
                        onToggleSelect = appState::toggleMessageSelection,
                        onClearSelection = appState::clearMessageSelection,
                        onDeleteSelectedLocal = { appState.deleteSelectedMessagesLocal(screen.conversationId) },
                        onForward = { mode, msgIds, targetIds, title ->
                            appState.forwardMessages(mode, screen.conversationId, msgIds, targetIds, title)
                        },
                        onOpenMergedForward = { title, json ->
                            currentScreen = Screen.MergedForwardDetail(screen.conversationId, title, json)
                        },
                        onLoadReaders = { seq -> appState.loadMessageReaders(screen.conversationId, seq) },
                        onDismissReaders = appState::dismissMessageReaders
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

                    is Screen.CreateGroup -> CreateGroupScreen(
                        state = state,
                        onBack = { currentScreen = Screen.Main },
                        onCreate = { name, notice, approval, memberUids ->
                            appState.createGroup(name, notice, approval, memberUids) { created ->
                                val cid = created.conversationId.ifBlank { "group_${created.gid}" }
                                appState.openConversation(cid)
                                currentScreen = Screen.ChatDetail(cid)
                            }
                        }
                    )

                    is Screen.GroupDetail -> GroupDetailScreen(
                        gid = screen.gid,
                        state = state,
                        mediaController = appState.mediaController,
                        onBack = {
                            val cid = "group_${screen.gid}"
                            if (state.activeConversationId == cid) {
                                currentScreen = Screen.ChatDetail(cid)
                            } else {
                                currentScreen = Screen.Main
                            }
                        },
                        onRefresh = { appState.loadGroupDetail(screen.gid) },
                        onUpdateGroup = { name, notice, approval -> appState.updateGroup(screen.gid, name, notice, approval) },
                        onUploadAvatar = { bytes -> appState.uploadGroupAvatar(screen.gid, bytes) },
                        onInviteMembers = { uids -> appState.inviteGroupMembers(screen.gid, uids) },
                        onHandleRequest = { reqId, action -> appState.handleGroupRequest(screen.gid, reqId, action) },
                        onKickMember = { target -> appState.kickGroupMember(screen.gid, target) },
                        onUpdateRole = { target, role -> appState.updateGroupMemberRole(screen.gid, target, role) },
                        onTransferOwner = { newOwner -> appState.transferGroupOwner(screen.gid, newOwner) },
                        onUpdateMyNickname = { nick -> appState.updateMyGroupNickname(screen.gid, nick) },
                        onClearHistory = { appState.clearConversationHistory("group_${screen.gid}") },
                        onLeaveGroup = {
                            appState.leaveGroup(screen.gid) {
                                appState.closeConversation()
                                currentScreen = Screen.Main
                            }
                        },
                        onDissolveGroup = {
                            appState.dissolveGroup(screen.gid) {
                                appState.closeConversation()
                                currentScreen = Screen.Main
                            }
                        }
                    )

                    is Screen.GroupSearch -> GroupSearchScreen(
                        state = state,
                        onBack = { currentScreen = Screen.Main },
                        onSearch = appState::searchGroups,
                        onJoinGroup = appState::requestJoinGroup
                    )

                    is Screen.Blacklist -> BlacklistScreen(
                        state = state,
                        onBack = { currentScreen = Screen.Main },
                        onRefresh = appState::refreshBlacklist,
                        onUnblock = appState::unblockUser
                    )

                    is Screen.MergedForwardDetail -> MergedForwardDetailScreen(
                        title = screen.title,
                        itemsJson = screen.itemsJson,
                        onBack = { currentScreen = Screen.ChatDetail(screen.backConversationId) }
                    )

                    is Screen.ProfileEdit -> ProfileEditScreen(
                        state = state,
                        mediaController = appState.mediaController,
                        onBack = { currentScreen = Screen.Main },
                        onUploadAvatar = appState::uploadUserAvatar,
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
