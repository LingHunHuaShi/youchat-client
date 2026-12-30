package com.zzh.youchat.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.dp
import com.zzh.youchat.platform.NotificationTapTarget
import com.zzh.youchat.platform.PlatformBackHandler
import com.zzh.youchat.state.YouChatAppState
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.YouChatToast
import com.zzh.youchat.ui.screen.*
import com.zzh.youchat.ui.theme.YouChatTheme
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs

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
    var skipNextTransition by remember { mutableStateOf(false) }

    var containerWidthPx by remember { mutableFloatStateOf(0f) }
    var isSwipingBack by remember { mutableStateOf(false) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }

    var activeToastMessage by remember { mutableStateOf<String?>(null) }
    var activeToastIsError by remember { mutableStateOf(false) }

    fun parentScreenFor(screen: Screen): Screen? = when (screen) {
        is Screen.Login, is Screen.Main -> null
        is Screen.Register -> Screen.Login
        is Screen.ChatDetail -> Screen.Main
        is Screen.GroupDetail -> {
            val cid = "group_${screen.gid}"
            if (state.activeConversationId == cid) Screen.ChatDetail(cid) else Screen.Main
        }
        is Screen.MergedForwardDetail -> Screen.ChatDetail(screen.backConversationId)
        is Screen.NotificationSettings -> if (screen.fromSettings) Screen.Settings else Screen.Main
        else -> Screen.Main
    }

    fun navigateTo(target: Screen) {
        skipNextTransition = false
        isNavigatingBack = false
        currentScreen = target
    }

    fun navigateBack(target: Screen) {
        skipNextTransition = false
        isNavigatingBack = true
        currentScreen = target
    }

    LaunchedEffect(currentScreen) {
        skipNextTransition = false
    }

    LaunchedEffect(state.isLoggedIn) {
        if (!state.isLoggedIn && currentScreen !is Screen.Login && currentScreen !is Screen.Register) {
            skipNextTransition = false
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

    val parentScreen = parentScreenFor(currentScreen)

    PlatformBackHandler(
        enabled = currentScreen !is Screen.Main &&
            currentScreen !is Screen.Login &&
            currentScreen !is Screen.ChatDetail
    ) {
        parentScreenFor(currentScreen)?.let { navigateBack(it) }
    }

    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val edgeThresholdPx = with(density) { 40.dp.toPx() }
    val velocityThresholdPx = with(density) { 650.dp.toPx() }
    val touchSlop = viewConfig.touchSlop

    val latestScreen by rememberUpdatedState(currentScreen)
    val latestParent by rememberUpdatedState(parentScreen)
    val latestWidthPx by rememberUpdatedState(containerWidthPx)
    val canSwipeBack = parentScreen != null

    YouChatTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(YouChatTheme.colors.canvas)
                .onSizeChanged { containerWidthPx = it.width.toFloat() }
                .pointerInput(canSwipeBack) {
                    if (!canSwipeBack) return@pointerInput
                    while (currentCoroutineContext().isActive) {
                        var locked = false
                        var cancelled = false
                        var shouldCommit = false

                        awaitPointerEventScope {
                            val down = awaitFirstDown(
                                requireUnconsumed = false,
                                pass = PointerEventPass.Initial
                            )
                            val width = latestWidthPx
                            if (down.position.x > edgeThresholdPx || width <= 0f) {
                                return@awaitPointerEventScope
                            }

                            val pointerId = down.id
                            val velocityTracker = VelocityTracker()

                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break

                                if (!locked) {
                                    if (!change.pressed) {
                                        break
                                    }
                                    val dx = change.position.x - down.position.x
                                    val dy = change.position.y - down.position.y
                                    if ((abs(dy) > touchSlop && abs(dy) >= abs(dx)) || dx < -touchSlop) {
                                        break
                                    }
                                    if (dx > touchSlop && dx > abs(dy) * 1.25f) {
                                        locked = true
                                        isSwipingBack = true
                                        dragOffsetPx = dx.coerceAtLeast(0f)
                                        keyboardController?.hide()
                                        focusManager.clearFocus()
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    }
                                } else {
                                    if (change.pressed) {
                                        dragOffsetPx = (change.position.x - down.position.x).coerceIn(0f, width)
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        change.consume()
                                    } else {
                                        change.consume()
                                        val vx = velocityTracker.calculateVelocity().x
                                        shouldCommit = dragOffsetPx > width * 0.30f || vx > velocityThresholdPx
                                        break
                                    }
                                }
                            }
                        }

                        if (locked) {
                            try {
                                val width = latestWidthPx.coerceAtLeast(1f)
                                val targetParent = latestParent
                                val commit = shouldCommit && !cancelled && targetParent != null
                                val targetOffset = if (commit) width else 0f
                                animate(
                                    initialValue = dragOffsetPx,
                                    targetValue = targetOffset,
                                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                                ) { value, _ ->
                                    dragOffsetPx = value
                                }
                                if (commit && targetParent != null) {
                                    if (latestScreen is Screen.ChatDetail) {
                                        appState.closeConversation()
                                    }
                                    skipNextTransition = true
                                    isNavigatingBack = true
                                    currentScreen = targetParent
                                }
                            } finally {
                                isSwipingBack = false
                                dragOffsetPx = 0f
                            }
                        }
                    }
                }
        ) {
            val swipeProgress = (dragOffsetPx / containerWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
            val showUnderlay = isSwipingBack && parentScreen != null

            if (showUnderlay && parentScreen != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = -containerWidthPx * 0.24f * (1f - swipeProgress)
                        }
                ) {
                    RenderScreen(
                        screen = parentScreen,
                        appState = appState,
                        state = state,
                        mainTab = mainTab,
                        onSelectTab = { mainTab = it },
                        onNavigateTo = ::navigateTo,
                        onNavigateBack = ::navigateBack
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.24f * (1f - swipeProgress)))
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = if (showUnderlay) dragOffsetPx else 0f
                    }
            ) {
                if (showUnderlay) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset(x = (-14).dp)
                            .width(14.dp)
                            .fillMaxHeight()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.18f * (1f - swipeProgress))
                                    )
                                )
                            )
                    )
                }

                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = {
                        if (skipNextTransition) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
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
                        }
                    },
                    label = "screen_transition"
                ) { screen ->
                    RenderScreen(
                        screen = screen,
                        appState = appState,
                        state = state,
                        mainTab = mainTab,
                        onSelectTab = { mainTab = it },
                        onNavigateTo = ::navigateTo,
                        onNavigateBack = ::navigateBack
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

@Composable
private fun RenderScreen(
    screen: Screen,
    appState: YouChatAppState,
    state: YouChatUiState,
    mainTab: Int,
    onSelectTab: (Int) -> Unit,
    onNavigateTo: (Screen) -> Unit,
    onNavigateBack: (Screen) -> Unit
) {
    when (screen) {
        is Screen.Login -> LoginScreen(
            state = state,
            onRefreshCaptcha = appState::fetchCaptcha,
            onLogin = { email, pwd, cap ->
                appState.login(email, pwd, cap) {
                    onSelectTab(0)
                    onNavigateTo(Screen.Main)
                }
            },
            onNavigateRegister = { onNavigateTo(Screen.Register) },
            onUpdateServer = appState::updateServerUrl
        )

        is Screen.Register -> RegisterScreen(
            state = state,
            onBack = { onNavigateBack(Screen.Login) },
            onRefreshCaptcha = appState::fetchCaptcha,
            onRegister = { email, nick, pwd, cap ->
                appState.register(email, nick, pwd, cap) {
                    onNavigateBack(Screen.Login)
                }
            }
        )

        is Screen.Main -> MainScreen(
            state = state,
            selectedTab = mainTab,
            onSelectTab = onSelectTab,
            onRefreshAll = appState::refreshAll,
            onOpenConversation = { cid ->
                appState.openConversation(cid)
                onNavigateTo(Screen.ChatDetail(cid))
            },
            onSearchMessages = { q -> appState.searchLocalMessages(q, conversationId = null) },
            onTogglePin = appState::togglePinConversation,
            onToggleMute = appState::toggleConversationMute,
            onClearHistory = appState::clearConversationHistory,
            onDeleteConversation = { cid -> appState.deleteConversation(cid, clearHistory = false) },
            onStartChatWithFriend = { peerUid ->
                appState.openDirectChat(peerUid) { cid ->
                    onNavigateTo(Screen.ChatDetail(cid))
                }
            },
            onUpdateContactMeta = appState::updateContactMeta,
            onBlockUser = appState::blockUser,
            onDeleteFriend = appState::deleteFriend,
            onNavigateAddFriend = { onNavigateTo(Screen.AddFriend) },
            onNavigateFriendRequests = { onNavigateTo(Screen.FriendRequests) },
            onNavigateCreateGroup = { onNavigateTo(Screen.CreateGroup) },
            onNavigateGroupSearch = { onNavigateTo(Screen.GroupSearch) },
            onNavigateGroupDetail = { gid -> onNavigateTo(Screen.GroupDetail(gid)) },
            onNavigateBlacklist = { onNavigateTo(Screen.Blacklist) },
            onNavigateProfileEdit = { onNavigateTo(Screen.ProfileEdit) },
            onNavigateNotificationSettings = { onNavigateTo(Screen.NotificationSettings(fromSettings = false)) },
            onNavigateSettings = { onNavigateTo(Screen.Settings) },
            onLogout = {
                appState.logout {
                    onSelectTab(0)
                    onNavigateBack(Screen.Login)
                }
            }
        )

        is Screen.ChatDetail -> ChatDetailScreen(
            conversationId = screen.conversationId,
            state = state,
            onBack = {
                appState.closeConversation()
                onNavigateBack(Screen.Main)
            },
            onToggleMute = { appState.toggleConversationMute(screen.conversationId) },
            onOpenGroupDetail = { gid -> onNavigateTo(Screen.GroupDetail(gid)) },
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
                onNavigateTo(Screen.MergedForwardDetail(screen.conversationId, title, json))
            },
            onLoadReaders = { seq -> appState.loadMessageReaders(screen.conversationId, seq) },
            onDismissReaders = appState::dismissMessageReaders
        )

        is Screen.AddFriend -> AddFriendScreen(
            state = state,
            onBack = { onNavigateBack(Screen.Main) },
            onSearch = appState::searchUsers,
            onApply = appState::applyFriend
        )

        is Screen.FriendRequests -> FriendRequestsScreen(
            state = state,
            onBack = { onNavigateBack(Screen.Main) },
            onRefresh = appState::refreshApplies,
            onHandle = appState::handleApply
        )

        is Screen.CreateGroup -> CreateGroupScreen(
            state = state,
            onBack = { onNavigateBack(Screen.Main) },
            onCreate = { name, notice, approval, memberUids ->
                appState.createGroup(name, notice, approval, memberUids) { created ->
                    val cid = created.conversationId.ifBlank { "group_${created.gid}" }
                    appState.openConversation(cid)
                    onNavigateTo(Screen.ChatDetail(cid))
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
                    onNavigateBack(Screen.ChatDetail(cid))
                } else {
                    onNavigateBack(Screen.Main)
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
                    onNavigateBack(Screen.Main)
                }
            },
            onDissolveGroup = {
                appState.dissolveGroup(screen.gid) {
                    appState.closeConversation()
                    onNavigateBack(Screen.Main)
                }
            }
        )

        is Screen.GroupSearch -> GroupSearchScreen(
            state = state,
            onBack = { onNavigateBack(Screen.Main) },
            onSearch = appState::searchGroups,
            onJoinGroup = appState::requestJoinGroup
        )

        is Screen.Blacklist -> BlacklistScreen(
            state = state,
            onBack = { onNavigateBack(Screen.Main) },
            onRefresh = appState::refreshBlacklist,
            onUnblock = appState::unblockUser
        )

        is Screen.MergedForwardDetail -> MergedForwardDetailScreen(
            title = screen.title,
            itemsJson = screen.itemsJson,
            onBack = { onNavigateBack(Screen.ChatDetail(screen.backConversationId)) }
        )

        is Screen.ProfileEdit -> ProfileEditScreen(
            state = state,
            mediaController = appState.mediaController,
            onBack = { onNavigateBack(Screen.Main) },
            onUploadAvatar = appState::uploadUserAvatar,
            onSaveProfile = appState::updateProfile,
            onChangePassword = { oldP, newP ->
                appState.changePassword(oldP, newP) { onNavigateBack(Screen.Main) }
            }
        )

        is Screen.Settings -> SettingsScreen(
            state = state,
            onBack = { onNavigateBack(Screen.Main) },
            onOpenNotificationSettings = { onNavigateTo(Screen.NotificationSettings(fromSettings = true)) },
            onUpdateServer = appState::updateServerUrl,
            onClearCache = appState::clearLocalCache
        )

        is Screen.NotificationSettings -> NotificationSettingsScreen(
            state = state,
            pushProviderName = appState.pushProviderName,
            platformName = appState.platformName,
            onBack = { onNavigateBack(if (screen.fromSettings) Screen.Settings else Screen.Main) },
            onRequestPermission = appState::requestNotificationPermission,
            onOpenSystemSettings = appState::openSystemNotificationSettings,
            onRefreshRegistration = appState::refreshPushRegistration,
            onUpdateSettings = appState::updatePushSettings,
            onUnmuteConversation = { cid -> appState.setConversationMuted(cid, false) },
            onSendTestPush = appState::sendTestPush
        )
    }
}
