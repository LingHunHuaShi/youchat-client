package com.zzh.youchat.state

import com.zzh.youchat.data.local.LocalChatStore
import com.zzh.youchat.data.model.*
import com.zzh.youchat.network.*
import com.zzh.youchat.platform.LocalNotificationRequest
import com.zzh.youchat.platform.NotificationPermissionStatus
import com.zzh.youchat.platform.NotificationTapTarget
import com.zzh.youchat.platform.PushTokenInfo
import com.zzh.youchat.platform.createKeyValueStore
import com.zzh.youchat.platform.currentTimeMillis
import com.zzh.youchat.platform.generateClientMsgId
import com.zzh.youchat.platform.getPlatformNotificationManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class YouChatUiState(
    val serverUrl: String = LocalChatStore.DEFAULT_SERVER_URL,
    val session: AuthSessionDto? = null,
    val currentUser: UserDto? = null,
    val captcha: CaptchaDto? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val prefillEmail: String = "",
    val wsState: WsConnectionState = WsConnectionState.DISCONNECTED,
    val conversations: List<ConversationDto> = emptyList(),
    val messagesByConv: Map<String, List<ChatMessageDto>> = emptyMap(),
    val draftsByConv: Map<String, String> = emptyMap(),
    val contacts: List<ContactDto> = emptyList(),
    val incomingApplies: List<ContactApplyDto> = emptyList(),
    val outgoingApplies: List<ContactApplyDto> = emptyList(),
    val searchResults: List<UserDto> = emptyList(),
    val activeConversationId: String? = null,
    val pushSettings: PushSettingsDto = PushSettingsDto(),
    val notificationPermission: NotificationPermissionStatus = NotificationPermissionStatus.NOT_DETERMINED,
    val pushToken: PushTokenInfo? = null,
    val pushDeviceRegistered: Boolean = false,
    val pushAvailabilityNote: String? = null,
    val pushTesting: Boolean = false
) {
    val isLoggedIn: Boolean get() = session != null && session.token.isNotBlank()
    val totalUnread: Int get() = conversations.sumOf { it.unreadCount }
    val pendingApplyCount: Int get() = incomingApplies.count { it.status == "NOT_OPERATED" }
}

class YouChatAppState {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = LocalChatStore(createKeyValueStore())
    private val notificationManager = getPlatformNotificationManager()

    val platformName: String get() = notificationManager.platformName
    val pushProviderName: String get() = notificationManager.pushProviderName
    val pendingNotificationTap: StateFlow<NotificationTapTarget?> = notificationManager.pendingTapTarget

    private var permissionAutoPrompted: Boolean = false
    private var lastRegisteredTokenKey: String? = null

    private val _uiState = MutableStateFlow(
        YouChatUiState(
            serverUrl = store.getServerUrl(),
            session = store.getSession(),
            notificationPermission = notificationManager.permissionStatus.value,
            pushToken = notificationManager.pushToken.value,
            pushAvailabilityNote = notificationManager.pushAvailabilityNote.value
        )
    )
    val uiState: StateFlow<YouChatUiState> = _uiState.asStateFlow()

    private val api = YouChatApiClient(
        baseUrlProvider = { _uiState.value.serverUrl },
        sessionProvider = { _uiState.value.session },
        onSessionUpdated = { newSession ->
            store.saveSession(newSession)
            _uiState.update { it.copy(session = newSession) }
        },
        onSessionExpired = {
            handleLocalLogout("登录已过期，请重新登录")
        }
    )

    private val ws = YouChatWebSocketClient(
        httpClient = api.httpClient,
        json = api.json,
        baseUrlProvider = { _uiState.value.serverUrl },
        tokenProvider = { _uiState.value.session?.token }
    )

    init {
        notificationManager.initialize()
        scope.launch {
            ws.connectionState.collect { state ->
                _uiState.update { it.copy(wsState = state) }
                notificationManager.updateWsConnected(state == WsConnectionState.CONNECTED)
            }
        }
        scope.launch {
            ws.events.collect { event ->
                handleWsEvent(event)
            }
        }
        scope.launch {
            notificationManager.permissionStatus.collect { status ->
                _uiState.update { it.copy(notificationPermission = status) }
            }
        }
        scope.launch {
            notificationManager.pushToken.collect { tokenInfo ->
                _uiState.update { it.copy(pushToken = tokenInfo) }
                if (tokenInfo != null && _uiState.value.isLoggedIn) {
                    registerCurrentPushDevice(tokenInfo)
                }
            }
        }
        scope.launch {
            notificationManager.pushAvailabilityNote.collect { note ->
                _uiState.update { it.copy(pushAvailabilityNote = note) }
            }
        }
        scope.launch {
            var wasForeground = notificationManager.isAppForeground.value
            notificationManager.isAppForeground.collect { isForeground ->
                if (isForeground && !wasForeground && _uiState.value.isLoggedIn) {
                    refreshAll()
                    _uiState.value.activeConversationId?.let { cid ->
                        notificationManager.cancelConversationNotifications(cid)
                        markActiveRead(cid)
                    }
                }
                wasForeground = isForeground
            }
        }
        _uiState.value.session?.let { s ->
            hydrateCache(s.uid)
            notificationManager.updateLocalSoundEnabled(_uiState.value.pushSettings.sound)
            ws.start(scope)
            refreshAll()
            maybePromptNotificationPermission()
            notificationManager.pushToken.value?.let { registerCurrentPushDevice(it) }
        }
    }

    fun consumeNotificationTap() {
        notificationManager.consumePendingTapTarget()
    }

    fun clearBanners() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun showError(message: String) {
        _uiState.update { it.copy(errorMessage = message, infoMessage = null) }
    }

    fun updateServerUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        if (!cleaned.startsWith("http://") && !cleaned.startsWith("https://")) {
            showError("服务器地址须以 http:// 或 https:// 开头")
            return
        }
        store.saveServerUrl(cleaned)
        lastRegisteredTokenKey = null
        _uiState.update { it.copy(serverUrl = cleaned, pushDeviceRegistered = false, infoMessage = "服务器地址已更新") }
        if (!_uiState.value.isLoggedIn) {
            fetchCaptcha()
        } else {
            ws.start(scope)
            refreshAll()
            notificationManager.pushToken.value?.let { registerCurrentPushDevice(it, force = true) }
        }
    }

    fun fetchCaptcha() {
        scope.launch {
            when (val res = api.getCaptcha()) {
                is ApiResult.Success -> _uiState.update { it.copy(captcha = res.data) }
                is ApiResult.Failure -> showError("获取验证码失败：${res.message}")
            }
        }
    }

    fun register(
        email: String,
        nickName: String,
        password: String,
        captchaCode: String,
        onSuccess: () -> Unit
    ) {
        val uuid = _uiState.value.captcha?.captchaImgUuid
        if (uuid.isNullOrBlank()) {
            showError("请先加载验证码")
            return
        }
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val res = api.register(
                RegisterRequest(
                    email = email.trim(),
                    nickName = nickName.trim(),
                    password = password,
                    captchaImgUuid = uuid,
                    captchaCode = captchaCode.trim()
                )
            )
            _uiState.update { it.copy(isLoading = false) }
            when (res) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            prefillEmail = email.trim(),
                            infoMessage = "注册成功！UID: ${res.data}，请登录",
                            captcha = null
                        )
                    }
                    onSuccess()
                    fetchCaptcha()
                }
                is ApiResult.Failure -> {
                    showError(res.message)
                    fetchCaptcha()
                }
            }
        }
    }

    fun login(
        email: String,
        password: String,
        captchaCode: String,
        onSuccess: () -> Unit
    ) {
        val uuid = _uiState.value.captcha?.captchaImgUuid
        if (uuid.isNullOrBlank()) {
            showError("请先加载验证码")
            return
        }
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val res = api.login(
                LoginRequest(
                    email = email.trim(),
                    password = password,
                    captchaImgUuid = uuid,
                    captchaCode = captchaCode.trim()
                )
            )
            _uiState.update { it.copy(isLoading = false) }
            when (res) {
                is ApiResult.Success -> {
                    store.saveSession(res.data)
                    _uiState.update {
                        it.copy(
                            session = res.data,
                            currentUser = UserDto(
                                uid = res.data.uid,
                                nickName = res.data.nickname,
                                email = res.data.email
                            ),
                            infoMessage = "登录成功"
                        )
                    }
                    hydrateCache(res.data.uid)
                    notificationManager.updateLocalSoundEnabled(_uiState.value.pushSettings.sound)
                    ws.start(scope)
                    refreshAll()
                    maybePromptNotificationPermission()
                    notificationManager.refreshPushToken()
                    notificationManager.pushToken.value?.let { registerCurrentPushDevice(it, force = true) }
                    onSuccess()
                }
                is ApiResult.Failure -> {
                    showError(res.message)
                    fetchCaptcha()
                }
            }
        }
    }

    fun logout(onComplete: () -> Unit) {
        scope.launch {
            val rt = _uiState.value.session?.refreshToken
            val tokenPair = _uiState.value.pushToken?.let { it.provider to it.token } ?: store.getLastPushToken()
            _uiState.update { it.copy(isLoading = true) }
            if (tokenPair != null) {
                runCatching { api.unregisterPushDevice(tokenPair.first, tokenPair.second) }
            }
            store.clearLastPushToken()
            runCatching { api.logout(rt) }
            handleLocalLogout(null)
            onComplete()
        }
    }

    private fun handleLocalLogout(banner: String?) {
        ws.stop()
        store.clearSession()
        lastRegisteredTokenKey = null
        permissionAutoPrompted = false
        notificationManager.updateActiveConversation(null)
        notificationManager.cancelAllNotifications()
        notificationManager.updateAppBadge(0)
        _uiState.update {
            YouChatUiState(
                serverUrl = it.serverUrl,
                errorMessage = banner,
                notificationPermission = notificationManager.permissionStatus.value,
                pushToken = notificationManager.pushToken.value,
                pushAvailabilityNote = notificationManager.pushAvailabilityNote.value
            )
        }
        fetchCaptcha()
    }

    fun clearLocalCache() {
        val uid = _uiState.value.session?.uid ?: return
        store.clearUserCache(uid)
        _uiState.update {
            it.copy(
                conversations = emptyList(),
                messagesByConv = emptyMap(),
                contacts = emptyList(),
                draftsByConv = emptyMap(),
                infoMessage = "本地缓存已清理"
            )
        }
        refreshAll()
    }

    fun refreshAll() {
        if (!_uiState.value.isLoggedIn) return
        scope.launch {
            launch { refreshMe() }
            launch { refreshContacts() }
            launch { refreshApplies() }
            launch { refreshConversations() }
            launch { refreshPushSettings() }
            _uiState.value.activeConversationId?.let { cid ->
                launch { syncMessagesIncremental(cid) }
            }
        }
    }

    private suspend fun refreshMe() {
        when (val res = api.getMe()) {
            is ApiResult.Success -> _uiState.update { it.copy(currentUser = res.data) }
            is ApiResult.Failure -> Unit
        }
    }

    fun refreshContacts() {
        scope.launch {
            val uid = _uiState.value.session?.uid ?: return@launch
            when (val res = api.listContacts()) {
                is ApiResult.Success -> {
                    store.saveContacts(uid, res.data)
                    _uiState.update { it.copy(contacts = res.data) }
                }
                is ApiResult.Failure -> Unit
            }
        }
    }

    fun refreshApplies() {
        scope.launch {
            when (val res = api.listApplies()) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        incomingApplies = res.data.incoming,
                        outgoingApplies = res.data.outgoing
                    )
                }
                is ApiResult.Failure -> Unit
            }
        }
    }

    fun refreshConversations() {
        scope.launch {
            val uid = _uiState.value.session?.uid ?: return@launch
            when (val res = api.listConversations()) {
                is ApiResult.Success -> {
                    store.saveConversations(uid, res.data)
                    _uiState.update { it.copy(conversations = res.data) }
                    notificationManager.updateAppBadge(res.data.sumOf { it.unreadCount })
                }
                is ApiResult.Failure -> Unit
            }
        }
    }

    fun searchUsers(keyword: String) {
        if (keyword.isBlank()) {
            _uiState.update { it.copy(searchResults = emptyList()) }
            return
        }
        scope.launch {
            _uiState.update { it.copy(isLoading = true) }
            when (val res = api.searchUsers(keyword.trim())) {
                is ApiResult.Success -> _uiState.update { it.copy(isLoading = false, searchResults = res.data) }
                is ApiResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun applyFriend(targetUid: String, greeting: String) {
        scope.launch {
            when (val res = api.applyFriend(targetUid, greeting)) {
                is ApiResult.Success -> {
                    val msg = if (res.data.status == "ACCEPTED") "已成功添加好友" else "好友申请已发送"
                    _uiState.update { it.copy(infoMessage = msg) }
                    refreshApplies()
                    if (res.data.status == "ACCEPTED") {
                        refreshContacts()
                        refreshConversations()
                    }
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun handleApply(applyId: Long, action: String) {
        scope.launch {
            when (val res = api.handleApply(applyId, action)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "已处理好友申请") }
                    refreshApplies()
                    if (action == "ACCEPT") {
                        refreshContacts()
                        refreshConversations()
                    }
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun deleteFriend(contactUid: String) {
        scope.launch {
            when (val res = api.deleteFriend(contactUid)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "已删除好友") }
                    refreshContacts()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun updateProfile(nickName: String, introduction: String, gender: String, privacyLevel: String) {
        scope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val res = api.updateProfile(
                UpdateProfileRequest(
                    nickName = nickName.trim(),
                    introduction = introduction.trim(),
                    gender = gender,
                    privacyLevel = privacyLevel
                )
            )
            _uiState.update { it.copy(isLoading = false) }
            when (res) {
                is ApiResult.Success -> _uiState.update { it.copy(currentUser = res.data, infoMessage = "资料已更新") }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun changePassword(oldPassword: String, newPassword: String, onSuccess: () -> Unit) {
        scope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val res = api.changePassword(ChangePasswordRequest(oldPassword, newPassword))
            _uiState.update { it.copy(isLoading = false) }
            when (res) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "密码已修改") }
                    onSuccess()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun openDirectChat(peerUid: String, onReady: (String) -> Unit) {
        scope.launch {
            when (val res = api.openDirectConversation(peerUid)) {
                is ApiResult.Success -> {
                    refreshConversations()
                    openConversation(res.data.conversationId)
                    onReady(res.data.conversationId)
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun openConversation(conversationId: String) {
        val uid = _uiState.value.session?.uid ?: return
        val cached = store.loadMessages(uid, conversationId)
        val draft = store.getDraft(uid, conversationId)
        notificationManager.updateActiveConversation(conversationId)
        notificationManager.cancelConversationNotifications(conversationId)
        val hasConv = _uiState.value.conversations.any { it.conversationId == conversationId }
        _uiState.update {
            it.copy(
                activeConversationId = conversationId,
                messagesByConv = it.messagesByConv + (conversationId to cached),
                draftsByConv = it.draftsByConv + (conversationId to draft)
            )
        }
        scope.launch {
            if (!hasConv) {
                refreshConversations()
            }
            syncMessagesIncremental(conversationId)
            markActiveRead(conversationId)
        }
    }

    fun closeConversation() {
        notificationManager.updateActiveConversation(null)
        _uiState.update { it.copy(activeConversationId = null) }
    }

    fun saveDraft(conversationId: String, text: String) {
        val uid = _uiState.value.session?.uid ?: return
        store.saveDraft(uid, conversationId, text)
        _uiState.update { it.copy(draftsByConv = it.draftsByConv + (conversationId to text)) }
    }

    fun sendMessage(conversationId: String, content: String, retryClientMsgId: String? = null) {
        val uid = _uiState.value.session?.uid ?: return
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return

        val clientMsgId = retryClientMsgId ?: generateClientMsgId()
        val optimistic = ChatMessageDto(
            msgId = "local_$clientMsgId",
            conversationId = conversationId,
            seq = 0L,
            clientMsgId = clientMsgId,
            senderUid = uid,
            msgType = "TEXT",
            content = trimmed,
            createdAt = currentTimeMillis(),
            localStatus = MessageSendStatus.SENDING
        )
        upsertMessages(uid, conversationId, listOf(optimistic))
        if (retryClientMsgId == null) {
            saveDraft(conversationId, "")
        }

        scope.launch {
            val sentViaWs = ws.sendChatMessage(
                requestId = clientMsgId,
                conversationId = conversationId,
                clientMsgId = clientMsgId,
                content = trimmed
            )
            if (!sentViaWs) {
                // Reliable HTTP fallback
                when (val res = api.sendMessage(conversationId, SendMessageRequest(clientMsgId, trimmed))) {
                    is ApiResult.Success -> {
                        upsertMessages(uid, conversationId, listOf(res.data.copy(localStatus = MessageSendStatus.SENT)))
                        refreshConversations()
                    }
                    is ApiResult.Failure -> {
                        upsertMessages(uid, conversationId, listOf(optimistic.copy(localStatus = MessageSendStatus.FAILED)))
                        showError("发送失败：${res.message}")
                    }
                }
            }
        }
    }

    private suspend fun syncMessagesIncremental(conversationId: String) {
        val uid = _uiState.value.session?.uid ?: return
        val current = _uiState.value.messagesByConv[conversationId] ?: store.loadMessages(uid, conversationId)
        val maxSeq = current.maxOfOrNull { it.seq } ?: 0L
        val res = if (maxSeq > 0L) {
            api.listMessages(conversationId, afterSeq = maxSeq, limit = 100)
        } else {
            api.listMessages(conversationId, beforeSeq = null, limit = 50)
        }
        if (res is ApiResult.Success && res.data.isNotEmpty()) {
            val incoming = res.data.map { it.copy(localStatus = MessageSendStatus.SENT) }
            upsertMessages(uid, conversationId, incoming)
        }
    }

    private suspend fun markActiveRead(conversationId: String) {
        val msgs = _uiState.value.messagesByConv[conversationId].orEmpty()
        val maxSeq = msgs.maxOfOrNull { it.seq } ?: return
        if (maxSeq <= 0L) return
        ws.sendReadReceipt(conversationId, maxSeq)
        api.markRead(conversationId, maxSeq)
        var newUnreadTotal = 0
        _uiState.update { state ->
            val updatedConvs = state.conversations.map {
                if (it.conversationId == conversationId) it.copy(unreadCount = 0, lastReadSeq = maxSeq) else it
            }
            newUnreadTotal = updatedConvs.sumOf { it.unreadCount }
            state.copy(conversations = updatedConvs)
        }
        notificationManager.updateAppBadge(newUnreadTotal)
    }

    private fun handleWsEvent(event: WsEvent) {
        val uid = _uiState.value.session?.uid ?: return
        when (event) {
            is WsEvent.Connected -> {
                refreshAll()
            }
            is WsEvent.NewMessage -> {
                val msg = event.message.copy(localStatus = MessageSendStatus.SENT)
                upsertMessages(uid, msg.conversationId, listOf(msg))
                val isCurrentOpenForeground = _uiState.value.activeConversationId == msg.conversationId &&
                    notificationManager.isAppForeground.value
                if (msg.senderUid != uid) {
                    if (isCurrentOpenForeground) {
                        scope.launch { markActiveRead(msg.conversationId) }
                    } else {
                        val settings = _uiState.value.pushSettings
                        if (settings.enabled && !settings.mutedConversationIds.contains(msg.conversationId)) {
                            val senderName = _uiState.value.conversations
                                .find { it.conversationId == msg.conversationId }?.peer?.displayName
                                ?: _uiState.value.contacts.find { it.contactId == msg.senderUid }?.user?.displayName
                                ?: msg.senderUid
                            val title = if (settings.showPreview) senderName else "YouChat"
                            val body = if (settings.showPreview) {
                                if (msg.content.length > 140) msg.content.take(140) + "…" else msg.content
                            } else {
                                "你收到一条新消息"
                            }
                            notificationManager.showLocalNotification(
                                LocalNotificationRequest(
                                    id = "conv_${msg.conversationId}",
                                    type = "NEW_MESSAGE",
                                    title = title,
                                    body = body,
                                    conversationId = msg.conversationId,
                                    senderUid = msg.senderUid,
                                    sound = settings.sound,
                                    badgeCount = (_uiState.value.totalUnread + 1).coerceAtLeast(1)
                                )
                            )
                        }
                    }
                }
                refreshConversations()
            }
            is WsEvent.MessageAck -> {
                val msg = event.message.copy(localStatus = MessageSendStatus.SENT)
                upsertMessages(uid, msg.conversationId, listOf(msg))
                refreshConversations()
            }
            is WsEvent.ReadReceipt -> {
                refreshConversations()
            }
            is WsEvent.FriendRequest -> {
                _uiState.update { it.copy(infoMessage = "收到新的好友申请") }
                val settings = _uiState.value.pushSettings
                if (settings.enabled && settings.friendRequest) {
                    val applicantName = event.apply.peer?.displayName ?: event.apply.applicantId
                    val body = if (settings.showPreview) {
                        val info = event.apply.applyInfo?.trim().orEmpty()
                        if (info.isEmpty()) "$applicantName 请求添加你为好友" else "$applicantName：$info"
                    } else {
                        "你收到一条新的好友申请"
                    }
                    notificationManager.showLocalNotification(
                        LocalNotificationRequest(
                            id = "friend_req_${event.apply.applicantId}",
                            type = "FRIEND_REQUEST",
                            title = "新的好友申请",
                            body = body,
                            conversationId = null,
                            senderUid = event.apply.applicantId,
                            sound = settings.sound,
                            badgeCount = (_uiState.value.pendingApplyCount + 1).coerceAtLeast(1)
                        )
                    )
                }
                refreshApplies()
            }
            is WsEvent.FriendAccepted -> {
                _uiState.update { it.copy(infoMessage = "新的好友已通过验证") }
                refreshContacts()
                refreshConversations()
            }
            is WsEvent.ErrorFrame -> {
                showError(event.message)
                event.requestId?.let { rid ->
                    val cid = _uiState.value.activeConversationId ?: return@let
                    val failed = _uiState.value.messagesByConv[cid]?.find { it.clientMsgId == rid }
                    if (failed != null) {
                        upsertMessages(uid, cid, listOf(failed.copy(localStatus = MessageSendStatus.FAILED)))
                    }
                }
            }
        }
    }

    private fun maybePromptNotificationPermission() {
        if (!permissionAutoPrompted && notificationManager.permissionStatus.value == NotificationPermissionStatus.NOT_DETERMINED) {
            permissionAutoPrompted = true
            notificationManager.requestPermission()
        }
    }

    fun requestNotificationPermission() {
        notificationManager.requestPermission()
    }

    fun openSystemNotificationSettings() {
        notificationManager.openSystemNotificationSettings()
    }

    fun refreshPushRegistration() {
        notificationManager.refreshPermissionStatus()
        notificationManager.refreshPushToken()
        notificationManager.pushToken.value?.let { registerCurrentPushDevice(it, force = true) }
        scope.launch { refreshPushSettings() }
    }

    private fun registerCurrentPushDevice(tokenInfo: PushTokenInfo, force: Boolean = false) {
        val uid = _uiState.value.session?.uid ?: return
        val key = "${uid}|${_uiState.value.serverUrl}|${tokenInfo.provider}|${tokenInfo.token}|${tokenInfo.apnsEnvironment.orEmpty()}"
        if (!force && lastRegisteredTokenKey == key) return
        scope.launch {
            val res = api.registerPushDevice(
                RegisterPushDeviceRequest(
                    platform = tokenInfo.platform,
                    provider = tokenInfo.provider,
                    token = tokenInfo.token,
                    apnsEnvironment = tokenInfo.apnsEnvironment
                )
            )
            when (res) {
                is ApiResult.Success -> {
                    lastRegisteredTokenKey = key
                    store.saveLastPushToken(tokenInfo.provider, tokenInfo.token)
                    _uiState.update { state ->
                        state.copy(
                            pushDeviceRegistered = true,
                            pushSettings = state.pushSettings.copy(
                                fcmConfigured = res.data.fcmConfigured,
                                apnsConfigured = res.data.apnsConfigured
                            )
                        )
                    }
                    refreshPushSettings()
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(pushDeviceRegistered = false) }
                }
            }
        }
    }

    fun refreshPushSettings() {
        if (!_uiState.value.isLoggedIn) return
        scope.launch {
            val uid = _uiState.value.session?.uid ?: return@launch
            when (val res = api.getPushSettings()) {
                is ApiResult.Success -> {
                    store.savePushSettings(uid, res.data)
                    notificationManager.updateLocalSoundEnabled(res.data.sound)
                    _uiState.update { it.copy(pushSettings = res.data) }
                }
                is ApiResult.Failure -> Unit
            }
        }
    }

    fun updatePushSettings(
        enabled: Boolean? = null,
        showPreview: Boolean? = null,
        sound: Boolean? = null,
        friendRequest: Boolean? = null
    ) {
        val uid = _uiState.value.session?.uid ?: return
        val previous = _uiState.value.pushSettings
        val optimistic = previous.copy(
            enabled = enabled ?: previous.enabled,
            showPreview = showPreview ?: previous.showPreview,
            sound = sound ?: previous.sound,
            friendRequest = friendRequest ?: previous.friendRequest
        )
        _uiState.update { it.copy(pushSettings = optimistic) }
        notificationManager.updateLocalSoundEnabled(optimistic.sound)

        scope.launch {
            val res = api.updatePushSettings(
                UpdatePushSettingsRequest(
                    enabled = enabled,
                    showPreview = showPreview,
                    sound = sound,
                    friendRequest = friendRequest
                )
            )
            when (res) {
                is ApiResult.Success -> {
                    store.savePushSettings(uid, res.data)
                    notificationManager.updateLocalSoundEnabled(res.data.sound)
                    _uiState.update { it.copy(pushSettings = res.data) }
                }
                is ApiResult.Failure -> {
                    notificationManager.updateLocalSoundEnabled(previous.sound)
                    _uiState.update { it.copy(pushSettings = previous, errorMessage = "更新通知设置失败：${res.message}") }
                }
            }
        }
    }

    fun toggleConversationMute(conversationId: String) {
        val muted = _uiState.value.pushSettings.mutedConversationIds.contains(conversationId)
        setConversationMuted(conversationId, !muted)
    }

    fun setConversationMuted(conversationId: String, muted: Boolean) {
        val uid = _uiState.value.session?.uid ?: return
        val previous = _uiState.value.pushSettings
        val updatedMuted = previous.mutedConversationIds.toMutableList().apply {
            if (muted) {
                if (!contains(conversationId)) add(conversationId)
            } else {
                remove(conversationId)
            }
        }
        _uiState.update { it.copy(pushSettings = previous.copy(mutedConversationIds = updatedMuted)) }

        scope.launch {
            when (val res = api.setConversationMuted(conversationId, muted)) {
                is ApiResult.Success -> {
                    store.savePushSettings(uid, res.data)
                    _uiState.update {
                        it.copy(
                            pushSettings = res.data,
                            infoMessage = if (muted) "已开启消息免打扰" else "已取消消息免打扰"
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(pushSettings = previous, errorMessage = "设置免打扰失败：${res.message}") }
                }
            }
        }
    }

    fun sendTestPush() {
        scope.launch {
            _uiState.update { it.copy(pushTesting = true) }
            when (val res = api.sendTestPush()) {
                is ApiResult.Success -> {
                    val r = res.data
                    val msg = when {
                        r.deviceCount == 0 -> "当前账号尚未登记可推送设备"
                        r.sentCount > 0 -> "测试推送已发送（成功 ${r.sentCount}/${r.deviceCount}）"
                        r.notConfiguredCount > 0 -> "服务端尚未配置该平台的推送凭据（${r.details.joinToString()}）"
                        else -> "测试推送发送失败：${r.details.joinToString()}"
                    }
                    _uiState.update { it.copy(pushTesting = false, infoMessage = msg) }
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(pushTesting = false, errorMessage = "测试推送失败：${res.message}") }
                }
            }
        }
    }

    private fun upsertMessages(uid: String, conversationId: String, incoming: List<ChatMessageDto>) {
        val existing = _uiState.value.messagesByConv[conversationId] ?: store.loadMessages(uid, conversationId)
        val merged = store.mergeMessages(existing, incoming)
        store.saveMessages(uid, conversationId, merged)
        _uiState.update {
            it.copy(messagesByConv = it.messagesByConv + (conversationId to merged))
        }
    }

    private fun hydrateCache(uid: String) {
        _uiState.update {
            it.copy(
                conversations = store.loadConversations(uid),
                contacts = store.loadContacts(uid),
                pushSettings = store.loadPushSettings(uid) ?: PushSettingsDto()
            )
        }
    }
}
