package com.zzh.youchat.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.zzh.youchat.platform.NotificationTapTarget
import com.zzh.youchat.platform.PlatformBackHandler
import com.zzh.youchat.state.YouChatAppState
import com.zzh.youchat.ui.components.YouChatToast
import com.zzh.youchat.ui.screen.*
import com.zzh.youchat.ui.theme.YouChatTheme
import kotlinx.coroutines.delay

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
    data class NotificationSettings(val fromSettings: Boolean = false) : Screen
}

@Composable
fun YouChatApp() {
    val appState = remember { YouChatAppState() }
    val state by appState.uiState.collectAsState()
    val pendingTap by appState.pendingNotificationTap.collectAsState()

    var currentScreen by remember {
        mutableStateOf<Screen>(if (state.isLoggedIn) Screen.Main else Screen.Login)
    }
    var mainTab by remember { mutableIntStateOf(0) }
    var isNavigatingBack by remember { mutableStateOf(false) }

    var activeToastMessage by remember { mutableStateOf<String?>(null) }
    var activeToastIsError by remember { mutableStateOf(false) }

    fun navigateTo(target: Screen) {
        isNavigatingBack = false
        currentScreen = target
    }

    fun navigateBack(target: Screen) {
        isNavigatingBack = true
        currentScreen = target
    }

    LaunchedEffect(state.isLoggedIn) {
        if (!state.isLoggedIn && currentScreen !is Screen.Login && currentScreen !is Screen.Register) {
            isNavigatingBack = true
            mainTab = 0
            currentScreen = Screen.Login
        }
    }

    LaunchedEffect(pendingTap, state.isLoggedIn) {
        val target = pendingTap ?: return@LaunchedEffect
        if (!state.isLoggedIn) return@LaunchedEffect
        when (target) {
            is NotificationTapTarget.Conversation -> {
                appState.openConversation(target.conversationId)
                navigateTo(Screen.ChatDetail(target.conversationId))
            }
            is NotificationTapTarget.FriendRequests -> {
                appState.closeConversation()
                appState.refreshApplies()
                mainTab = 1
                navigateTo(Screen.FriendRequests)
            }
        }
        appState.consumeNotificationTap()
    }

    LaunchedEffect(state.errorMessage, state.infoMessage) {
        val err = state.errorMessage
        val info = state.infoMessage
        val msg = err ?: info
        if (!msg.isNullOrBlank()) {
            activeToastIsError = !err.isNullOrBlank()
            activeToastMessage = msg
            appState.clearBanners()
            delay(2600L)
            if (activeToastMessage == msg) {
                activeToastMessage = null
            }
        }
    }

    PlatformBackHandler(
        enabled = currentScreen !is Screen.Main &&
            currentScreen !is Screen.Login &&
            currentScreen !is Screen.ChatDetail
    ) {
        when (val screen = currentScreen) {
            is Screen.Register -> navigateBack(Screen.Login)
            is Screen.GroupDetail -> {
                val cid = "group_${screen.gid}"
                if (state.activeConversationId == cid) {
                    navigateBack(Screen.ChatDetail(cid))
                } else {
                    navigateBack(Screen.Main)
                }
            }
            is Screen.MergedForwardDetail -> navigateBack(Screen.ChatDetail(screen.backConversationId))
            is Screen.NotificationSettings -> navigateBack(if (screen.fromSettings) Screen.Settings else Screen.Main)
            else -> navigateBack(Screen.Main)
        }
    }

    YouChatTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(YouChatTheme.colors.canvas)
        ) {
            AnimatedContent(
                targetState = currentScreen,
                transitionSpec = {
                    val isRootSwitch =
                        (initialState is Screen.Login && targetState is Screen.Main) ||
                            (initialState is Screen.Main && targetState is Screen.Login)
                    if (isRootSwitch) {
                        fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                    } else if (isNavigatingBack) {
                        (slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 4 } +
                            fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it } +
                                fadeOut(tween(160)))
                    } else {
                        (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it } +
                            fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } +
                                fadeOut(tween(160)))
                    }
                },
                label = "screen_transition"
            ) { screen ->
                when (screen) {
                    is Screen.Login -> LoginScreen(
                        state = state,
                        onRefreshCaptcha = appState::fetchCaptcha,
                        onLogin = { email, pwd, cap ->
                            appState.login(email, pwd, cap) {
                                mainTab = 0
                                navigateTo(Screen.Main)
                            }
                        },
                        onNavigateRegister = { navigateTo(Screen.Register) },
                        onUpdateServer = appState::updateServerUrl
                    )

                    is Screen.Register -> RegisterScreen(
                        state = state,
                        onBack = { navigateBack(Screen.Login) },
                        onRefreshCaptcha = appState::fetchCaptcha,
                        onRegister = { email, nick, pwd, cap ->
                            appState.register(email, nick, pwd, cap) {
                                navigateBack(Screen.Login)
                            }
                        }
                    )

                    is Screen.Main -> MainScreen(
                        state = state,
                        selectedTab = mainTab,
                        onSelectTab = { mainTab = it },
                        onRefreshAll = appState::refreshAll,
                        onOpenConversation = { cid ->
                            appState.openConversation(cid)
                            navigateTo(Screen.ChatDetail(cid))
                        },
                        onSearchMessages = { q -> appState.searchLocalMessages(q, conversationId = null) },
                        onTogglePin = appState::togglePinConversation,
                        onToggleMute = appState::toggleConversationMute,
                        onClearHistory = appState::clearConversationHistory,
                        onDeleteConversation = { cid -> appState.deleteConversation(cid, clearHistory = false) },
                        onStartChatWithFriend = { peerUid ->
                            appState.openDirectChat(peerUid) { cid ->
                                navigateTo(Screen.ChatDetail(cid))
                            }
                        },
                        onUpdateContactMeta = appState::updateContactMeta,
                        onBlockUser = appState::blockUser,
                        onDeleteFriend = appState::deleteFriend,
                        onNavigateAddFriend = { navigateTo(Screen.AddFriend) },
                        onNavigateFriendRequests = { navigateTo(Screen.FriendRequests) },
                        onNavigateCreateGroup = { navigateTo(Screen.CreateGroup) },
                        onNavigateGroupSearch = { navigateTo(Screen.GroupSearch) },
                        onNavigateGroupDetail = { gid -> navigateTo(Screen.GroupDetail(gid)) },
                        onNavigateBlacklist = { navigateTo(Screen.Blacklist) },
                        onNavigateProfileEdit = { navigateTo(Screen.ProfileEdit) },
                        onNavigateNotificationSettings = { navigateTo(Screen.NotificationSettings(fromSettings = false)) },
                        onNavigateSettings = { navigateTo(Screen.Settings) },
                        onLogout = {
                            appState.logout {
                                mainTab = 0
                                navigateBack(Screen.Login)
                            }
                        }
                    )

                    is Screen.ChatDetail -> ChatDetailScreen(
                        conversationId = screen.conversationId,
                        state = state,
                        onBack = {
                            appState.closeConversation()
                            navigateBack(Screen.Main)
                        },
                        onToggleMute = { appState.toggleConversationMute(screen.conversationId) },
                        onOpenGroupDetail = { gid -> navigateTo(Screen.GroupDetail(gid)) },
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
                            navigateTo(Screen.MergedForwardDetail(screen.conversationId, title, json))
                        },
                        onLoadReaders = { seq -> appState.loadMessageReaders(screen.conversationId, seq) },
                        onDismissReaders = appState::dismissMessageReaders
                    )

                    is Screen.AddFriend -> AddFriendScreen(
                        state = state,
                        onBack = { navigateBack(Screen.Main) },
                        onSearch = appState::searchUsers,
                        onApply = appState::applyFriend
                    )

                    is Screen.FriendRequests -> FriendRequestsScreen(
                        state = state,
                        onBack = { navigateBack(Screen.Main) },
                        onRefresh = appState::refreshApplies,
                        onHandle = appState::handleApply
                    )

                    is Screen.CreateGroup -> CreateGroupScreen(
                        state = state,
                        onBack = { navigateBack(Screen.Main) },
                        onCreate = { name, notice, approval, memberUids ->
                            appState.createGroup(name, notice, approval, memberUids) { created ->
                                val cid = created.conversationId.ifBlank { "group_${created.gid}" }
                                appState.openConversation(cid)
                                navigateTo(Screen.ChatDetail(cid))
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
                                navigateBack(Screen.ChatDetail(cid))
                            } else {
                                navigateBack(Screen.Main)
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
                                navigateBack(Screen.Main)
                            }
                        },
                        onDissolveGroup = {
                            appState.dissolveGroup(screen.gid) {
                                appState.closeConversation()
                                navigateBack(Screen.Main)
                            }
                        }
                    )

                    is Screen.GroupSearch -> GroupSearchScreen(
                        state = state,
                        onBack = { navigateBack(Screen.Main) },
                        onSearch = appState::searchGroups,
                        onJoinGroup = appState::requestJoinGroup
                    )

                    is Screen.Blacklist -> BlacklistScreen(
                        state = state,
                        onBack = { navigateBack(Screen.Main) },
                        onRefresh = appState::refreshBlacklist,
                        onUnblock = appState::unblockUser
                    )

                    is Screen.MergedForwardDetail -> MergedForwardDetailScreen(
                        title = screen.title,
                        itemsJson = screen.itemsJson,
                        onBack = { navigateBack(Screen.ChatDetail(screen.backConversationId)) }
                    )

                    is Screen.ProfileEdit -> ProfileEditScreen(
                        state = state,
                        mediaController = appState.mediaController,
                        onBack = { navigateBack(Screen.Main) },
                        onUploadAvatar = appState::uploadUserAvatar,
                        onSaveProfile = appState::updateProfile,
                        onChangePassword = { oldP, newP ->
                            appState.changePassword(oldP, newP) { navigateBack(Screen.Main) }
                        }
                    )

                    is Screen.Settings -> SettingsScreen(
                        state = state,
                        onBack = { navigateBack(Screen.Main) },
                        onOpenNotificationSettings = { navigateTo(Screen.NotificationSettings(fromSettings = true)) },
                        onUpdateServer = appState::updateServerUrl,
                        onClearCache = appState::clearLocalCache
                    )

                    is Screen.NotificationSettings -> NotificationSettingsScreen(
                        state = state,
                        pushProviderName = appState.pushProviderName,
                        platformName = appState.platformName,
                        onBack = { navigateBack(if (screen.fromSettings) Screen.Settings else Screen.Main) },
                        onRequestPermission = appState::requestNotificationPermission,
                        onOpenSystemSettings = appState::openSystemNotificationSettings,
                        onRefreshRegistration = appState::refreshPushRegistration,
                        onUpdateSettings = appState::updatePushSettings,
                        onUnmuteConversation = { cid -> appState.setConversationMuted(cid, false) },
                        onSendTestPush = appState::sendTestPush
                    )
                }
            }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                YouChatToast(
                    message = activeToastMessage,
                    isError = activeToastIsError,
                    onDismiss = { activeToastMessage = null }
                )
            }
        }
    }
}
