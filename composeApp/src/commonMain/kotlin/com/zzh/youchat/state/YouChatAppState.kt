package com.zzh.youchat.state

import com.zzh.youchat.data.local.LocalChatStore
import com.zzh.youchat.data.local.YouChatLocalRepository
import com.zzh.youchat.data.model.*
import com.zzh.youchat.db.YouChatDatabase
import com.zzh.youchat.network.*
import com.zzh.youchat.platform.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.encodeToString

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
    val hasMoreHistoryByConv: Map<String, Boolean> = emptyMap(),
    val contacts: List<ContactDto> = emptyList(),
    val blacklist: List<ContactDto> = emptyList(),
    val incomingApplies: List<ContactApplyDto> = emptyList(),
    val outgoingApplies: List<ContactApplyDto> = emptyList(),
    val searchResults: List<UserDto> = emptyList(),
    val groups: List<GroupDetailDto> = emptyList(),
    val groupMembersByGid: Map<String, List<GroupMemberDto>> = emptyMap(),
    val groupRequestsByGid: Map<String, List<GroupJoinRequestDto>> = emptyMap(),
    val pendingGroupRequests: List<GroupJoinRequestDto> = emptyList(),
    val groupSearchResults: List<GroupDetailDto> = emptyList(),
    val localSearchResults: List<LocalSearchResult> = emptyList(),
    val inChatSearchResults: List<LocalSearchResult> = emptyList(),
    val replyingToMessage: ChatMessageDto? = null,
    val multiSelectMessageIds: Set<String> = emptySet(),
    val typingUsersByConv: Map<String, List<String>> = emptyMap(),
    val readSeqsByConv: Map<String, Map<String, Long>> = emptyMap(),
    val selectedMessageReaders: MessageReadReceiptDto? = null,
    val uploadingMedia: Boolean = false,
    val isRecordingVoice: Boolean = false,
    val playingAudioId: String? = null,
    val pendingOutboxCount: Int = 0,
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
    val pendingGroupRequestCount: Int get() = pendingGroupRequests.count { it.status == "PENDING" }
    val totalContactsBadge: Int get() = pendingApplyCount + pendingGroupRequestCount
}

class YouChatAppState {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val localRepo = YouChatLocalRepository(createKeyValueStore(), YouChatDatabase(createSqlDriver()))
    private val notificationManager = getPlatformNotificationManager()
    val mediaController: PlatformMediaController = getPlatformMediaController()

    val platformName: String get() = notificationManager.platformName
    val pushProviderName: String get() = notificationManager.pushProviderName
    val pendingNotificationTap: StateFlow<NotificationTapTarget?> = notificationManager.pendingTapTarget

    private var permissionAutoPrompted: Boolean = false
    private var lastRegisteredTokenKey: String? = null
    private val lastTypingSentAt = mutableMapOf<String, Long>()
    private val typingExpiryByConv = mutableMapOf<String, MutableMap<String, Pair<String, Long>>>()
    private val outboxBackoffMs = longArrayOf(2_000L, 5_000L, 15_000L, 30_000L, 60_000L)
    private var flushingOutbox = false

    private val _uiState = MutableStateFlow(
        YouChatUiState(
            serverUrl = localRepo.getServerUrl(),
            session = localRepo.getSession(),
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
            val normalized = newSession.withComputedExpiry(currentTimeMillis())
            localRepo.saveSession(normalized)
            _uiState.update { it.copy(session = normalized) }
        },
        onSessionExpired = {
            triggerSessionExpired()
        },
        deviceIdProvider = { localRepo.getOrCreateDeviceId() }
    )

    private val ws = YouChatWebSocketClient(
        httpClient = api.httpClient,
        json = api.json,
        baseUrlProvider = { _uiState.value.serverUrl },
        tokenProvider = { forceRefresh, failedToken ->
            when (val res = api.ensureValidAccessToken(forceRefresh = forceRefresh, failedToken = failedToken)) {
                is RefreshOutcome.Refreshed -> res.session.token
                is RefreshOutcome.AuthInvalid, is RefreshOutcome.AlreadyLoggedOut -> null
                is RefreshOutcome.TransientFailure -> _uiState.value.session?.token?.takeIf { it.isNotBlank() }
            }
        }
    )

    init {
        RemoteImageCache.apiClient = api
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
            mediaController.isRecordingVoice.collect { recording ->
                _uiState.update { it.copy(isRecordingVoice = recording) }
            }
        }
        scope.launch {
            mediaController.isPlayingAudioId.collect { playingId ->
                _uiState.update { it.copy(playingAudioId = playingId) }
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
                    scope.launch {
                        val currentSession = _uiState.value.session
                        val halfLifeMs = if (currentSession != null && currentSession.expiresIn > 0L) {
                            (currentSession.expiresIn * 1000L) / 2L
                        } else {
                            null
                        }
                        api.ensureValidAccessToken(leadTimeMs = halfLifeMs)
                        if (!_uiState.value.isLoggedIn) return@launch
                        ws.reconnectIfDisconnected()
                        refreshAll()
                        flushOutbox()
                        _uiState.value.activeConversationId?.let { cid ->
                            notificationManager.cancelConversationNotifications(cid)
                            markActiveRead(cid)
                        }
                    }
                }
                wasForeground = isForeground
            }
        }
        // Periodic token keep-alive ticker (every 15 minutes)
        scope.launch {
            while (isActive) {
                delay(15 * 60_000L)
                if (_uiState.value.isLoggedIn) {
                    api.ensureValidAccessToken()
                }
            }
        }
        // Periodic offline outbox retry ticker
        scope.launch {
            while (isActive) {
                delay(5_000L)
                if (_uiState.value.isLoggedIn) {
                    flushOutbox()
                }
            }
        }
        _uiState.value.session?.let { s ->
            hydrateCache(s.uid)
            notificationManager.updateLocalSoundEnabled(_uiState.value.pushSettings.sound)
            ws.start(scope)
            refreshAll()
            flushOutbox()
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
        localRepo.saveServerUrl(cleaned)
        RemoteImageCache.clear()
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
                    captchaCode = captchaCode.trim(),
                    deviceId = localRepo.getOrCreateDeviceId()
                )
            )
            _uiState.update { it.copy(isLoading = false) }
            when (res) {
                is ApiResult.Success -> {
                    val normalizedSession = res.data.withComputedExpiry(currentTimeMillis())
                    localRepo.saveSession(normalizedSession)
                    _uiState.update {
                        it.copy(
                            session = normalizedSession,
                            currentUser = UserDto(
                                uid = normalizedSession.uid,
                                nickName = normalizedSession.nickname,
                                email = normalizedSession.email
                            ),
                            infoMessage = "登录成功"
                        )
                    }
                    hydrateCache(normalizedSession.uid)
                    notificationManager.updateLocalSoundEnabled(_uiState.value.pushSettings.sound)
                    ws.start(scope)
                    refreshAll()
                    flushOutbox()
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
            val tokenPair = _uiState.value.pushToken?.let { it.provider to it.token } ?: localRepo.getLastPushToken()
            _uiState.update { it.copy(isLoading = true) }
            if (tokenPair != null) {
                runCatching { api.unregisterPushDevice(tokenPair.first, tokenPair.second) }
            }
            localRepo.clearLastPushToken()
            runCatching { api.logout(rt) }
            handleLocalLogout(null)
            onComplete()
        }
    }

    private fun triggerSessionExpired() {
        var shouldLogout = false
        while (true) {
            val prev = _uiState.value
            if (prev.session == null) break
            if (_uiState.compareAndSet(prev, prev.copy(session = null))) {
                shouldLogout = true
                break
            }
        }
        if (shouldLogout) {
            localRepo.clearSession()
            scope.launch {
                handleLocalLogout("登录已过期，请重新登录")
            }
        }
    }

    private fun handleLocalLogout(banner: String?) {
        ws.stop()
        mediaController.stopAudio()
        mediaController.cancelVoiceRecording()
        RemoteImageCache.clear()
        localRepo.clearSession()
        lastRegisteredTokenKey = null
        permissionAutoPrompted = false
        typingExpiryByConv.clear()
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
        RemoteImageCache.clear()
        localRepo.clearUserCache(uid)
        _uiState.update {
            it.copy(
                conversations = emptyList(),
                messagesByConv = emptyMap(),
                contacts = emptyList(),
                groups = emptyList(),
                draftsByConv = emptyMap(),
                localSearchResults = emptyList(),
                inChatSearchResults = emptyList(),
                pendingOutboxCount = 0,
                infoMessage = "本地缓存已清理"
            )
        }
        refreshAll()
    }

    fun refreshAll() {
        if (!_uiState.value.isLoggedIn) return
        scope.launch {
            val pre = api.ensureValidAccessToken()
            if (pre is RefreshOutcome.AuthInvalid || pre is RefreshOutcome.AlreadyLoggedOut) {
                return@launch
            }
            launch { refreshMe() }
            launch { refreshContacts() }
            launch { refreshBlacklist() }
            launch { refreshApplies() }
            launch { refreshGroups() }
            launch { refreshPendingGroupRequests() }
            launch { refreshConversations() }
            launch { refreshPushSettings() }
            _uiState.value.activeConversationId?.let { cid ->
                launch { syncMessagesIncremental(cid) }
                launch { loadReadState(cid) }
            }
        }
    }

    private suspend fun refreshMe() {
        when (val res = api.getMe()) {
            is ApiResult.Success -> _uiState.update { it.copy(currentUser = res.data) }
            is ApiResult.Failure -> Unit
        }
    }

    // --- Contacts & Relationships ---
    fun refreshContacts() {
        scope.launch {
            val uid = _uiState.value.session?.uid ?: return@launch
            when (val res = api.listContacts()) {
                is ApiResult.Success -> {
                    localRepo.saveContacts(uid, res.data)
                    _uiState.update { it.copy(contacts = res.data) }
                }
                is ApiResult.Failure -> Unit
            }
        }
    }

    fun refreshBlacklist() {
        scope.launch {
            when (val res = api.listBlacklist()) {
                is ApiResult.Success -> _uiState.update { it.copy(blacklist = res.data) }
                is ApiResult.Failure -> Unit
            }
        }
    }

    fun updateContactMeta(contactUid: String, remark: String, groupName: String) {
        scope.launch {
            when (val res = api.updateContact(contactUid, UpdateContactRequest(remark.trim(), groupName.trim()))) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "备注与分组已更新") }
                    refreshContacts()
                    refreshConversations()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun blockUser(targetUid: String) {
        scope.launch {
            when (val res = api.blockUser(targetUid)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "已加入黑名单") }
                    refreshContacts()
                    refreshBlacklist()
                    refreshConversations()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun unblockUser(targetUid: String) {
        scope.launch {
            when (val res = api.unblockUser(targetUid)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "已移出黑名单") }
                    refreshBlacklist()
                    refreshContacts()
                }
                is ApiResult.Failure -> showError(res.message)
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
                    } else if (action == "BLOCK") {
                        refreshBlacklist()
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

    // --- Profile & User Avatar ---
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

    fun uploadUserAvatar(croppedJpegBytes: ByteArray) {
        scope.launch {
            _uiState.update { it.copy(uploadingMedia = true) }
            val thumb = createImageThumbnail(croppedJpegBytes, 180)
            val uploaded = uploadMediaInternal(
                kind = "AVATAR",
                fileName = "avatar_${currentTimeMillis()}.jpg",
                mimeType = "image/jpeg",
                bytes = croppedJpegBytes,
                thumbBytes = thumb,
                width = 512,
                height = 512,
                durationMs = null
            )
            if (uploaded != null) {
                when (val res = api.updateMyAvatar(uploaded.mediaId)) {
                    is ApiResult.Success -> {
                        RemoteImageCache.clear()
                        _uiState.update { it.copy(uploadingMedia = false, currentUser = res.data, infoMessage = "头像已更新") }
                    }
                    is ApiResult.Failure -> {
                        _uiState.update { it.copy(uploadingMedia = false) }
                        showError(res.message)
                    }
                }
            } else {
                _uiState.update { it.copy(uploadingMedia = false) }
            }
        }
    }

    fun changePassword(oldPassword: String, newPassword: String, onSuccess: () -> Unit) {
        scope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val res = api.changePassword(
                ChangePasswordRequest(
                    oldPassword = oldPassword,
                    newPassword = newPassword,
                    currentRefreshToken = _uiState.value.session?.refreshToken
                )
            )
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

    // --- Groups ---
    fun refreshGroups() {
        scope.launch {
            val uid = _uiState.value.session?.uid ?: return@launch
            when (val res = api.listMyGroups()) {
                is ApiResult.Success -> {
                    localRepo.saveGroups(uid, res.data)
                    _uiState.update { it.copy(groups = res.data) }
                }
                is ApiResult.Failure -> Unit
            }
        }
    }

    fun refreshPendingGroupRequests() {
        scope.launch {
            when (val res = api.listPendingGroupRequests()) {
                is ApiResult.Success -> _uiState.update { it.copy(pendingGroupRequests = res.data) }
                is ApiResult.Failure -> Unit
            }
        }
    }

    fun loadGroupDetail(gid: String) {
        scope.launch {
            launch {
                when (val res = api.getGroupDetail(gid)) {
                    is ApiResult.Success -> _uiState.update { st ->
                        val updated = st.groups.filterNot { it.gid == gid } + res.data
                        st.copy(groups = updated)
                    }
                    is ApiResult.Failure -> Unit
                }
            }
            launch {
                when (val res = api.listGroupMembers(gid)) {
                    is ApiResult.Success -> _uiState.update { st ->
                        st.copy(groupMembersByGid = st.groupMembersByGid + (gid to res.data))
                    }
                    is ApiResult.Failure -> Unit
                }
            }
            launch {
                when (val res = api.listGroupRequests(gid)) {
                    is ApiResult.Success -> _uiState.update { st ->
                        st.copy(groupRequestsByGid = st.groupRequestsByGid + (gid to res.data))
                    }
                    is ApiResult.Failure -> Unit
                }
            }
        }
    }

    fun searchGroups(keyword: String) {
        if (keyword.isBlank()) {
            _uiState.update { it.copy(groupSearchResults = emptyList()) }
            return
        }
        scope.launch {
            _uiState.update { it.copy(isLoading = true) }
            when (val res = api.searchGroups(keyword.trim())) {
                is ApiResult.Success -> _uiState.update { it.copy(isLoading = false, groupSearchResults = res.data) }
                is ApiResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
            }
        }
    }

    fun createGroup(
        groupName: String,
        groupNotice: String,
        joinApprovalRequired: Boolean,
        memberUids: List<String>,
        onCreated: (GroupDetailDto) -> Unit
    ) {
        scope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val res = api.createGroup(
                CreateGroupRequest(
                    groupName = groupName.trim(),
                    groupNotice = groupNotice.trim(),
                    joinApprovalRequired = joinApprovalRequired,
                    memberUids = memberUids
                )
            )
            _uiState.update { it.copy(isLoading = false) }
            when (res) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "群聊已创建") }
                    refreshGroups()
                    refreshConversations()
                    onCreated(res.data)
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun updateGroup(gid: String, name: String?, notice: String?, joinApprovalRequired: Boolean?) {
        scope.launch {
            val res = api.updateGroup(
                gid,
                UpdateGroupRequest(
                    groupName = name?.trim(),
                    groupNotice = notice?.trim(),
                    joinApprovalRequired = joinApprovalRequired
                )
            )
            when (res) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "群资料已更新") }
                    loadGroupDetail(gid)
                    refreshGroups()
                    refreshConversations()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun uploadGroupAvatar(gid: String, croppedJpegBytes: ByteArray) {
        scope.launch {
            _uiState.update { it.copy(uploadingMedia = true) }
            val thumb = createImageThumbnail(croppedJpegBytes, 180)
            val uploaded = uploadMediaInternal(
                kind = "GROUP_AVATAR",
                fileName = "group_${gid}_${currentTimeMillis()}.jpg",
                mimeType = "image/jpeg",
                bytes = croppedJpegBytes,
                thumbBytes = thumb,
                width = 512,
                height = 512,
                durationMs = null
            )
            if (uploaded != null) {
                when (val res = api.updateGroupAvatar(gid, uploaded.mediaId)) {
                    is ApiResult.Success -> {
                        RemoteImageCache.clear()
                        _uiState.update { it.copy(uploadingMedia = false, infoMessage = "群头像已更新") }
                        loadGroupDetail(gid)
                        refreshGroups()
                        refreshConversations()
                    }
                    is ApiResult.Failure -> {
                        _uiState.update { it.copy(uploadingMedia = false) }
                        showError(res.message)
                    }
                }
            } else {
                _uiState.update { it.copy(uploadingMedia = false) }
            }
        }
    }

    fun inviteGroupMembers(gid: String, memberUids: List<String>) {
        if (memberUids.isEmpty()) return
        scope.launch {
            when (val res = api.inviteGroupMembers(gid, memberUids)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "已邀请成员/提交入群申请") }
                    loadGroupDetail(gid)
                    refreshConversations()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun requestJoinGroup(gid: String, reason: String) {
        scope.launch {
            when (val res = api.joinGroup(gid, reason.trim())) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "入群操作已提交") }
                    refreshGroups()
                    refreshConversations()
                    refreshPendingGroupRequests()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun handleGroupRequest(gid: String, requestId: String, action: String) {
        scope.launch {
            when (val res = api.handleGroupRequest(gid, requestId, action)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = if (action == "APPROVE") "已同意入群" else "已拒绝入群") }
                    loadGroupDetail(gid)
                    refreshPendingGroupRequests()
                    refreshConversations()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun kickGroupMember(gid: String, targetUid: String) {
        scope.launch {
            when (val res = api.kickGroupMember(gid, targetUid)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "已移出成员") }
                    loadGroupDetail(gid)
                    refreshConversations()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun updateGroupMemberRole(gid: String, targetUid: String, role: String) {
        scope.launch {
            when (val res = api.updateGroupMemberRole(gid, targetUid, role)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "成员角色已更新") }
                    loadGroupDetail(gid)
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun transferGroupOwner(gid: String, newOwnerUid: String) {
        scope.launch {
            when (val res = api.transferGroupOwner(gid, newOwnerUid)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "群主已转让") }
                    loadGroupDetail(gid)
                    refreshGroups()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun updateMyGroupNickname(gid: String, nickname: String) {
        scope.launch {
            when (val res = api.updateMyGroupNickname(gid, nickname.trim())) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "群昵称已更新") }
                    loadGroupDetail(gid)
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun leaveGroup(gid: String, onDone: () -> Unit) {
        scope.launch {
            when (val res = api.leaveGroup(gid)) {
                is ApiResult.Success -> {
                    val uid = _uiState.value.session?.uid
                    val cid = "group_$gid"
                    if (uid != null) {
                        localRepo.deleteConversation(uid, cid, clearMessages = false)
                    }
                    _uiState.update { it.copy(infoMessage = "已退出群聊") }
                    refreshGroups()
                    refreshConversations()
                    onDone()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun dissolveGroup(gid: String, onDone: () -> Unit) {
        scope.launch {
            when (val res = api.dissolveGroup(gid)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = "群聊已解散") }
                    refreshGroups()
                    refreshConversations()
                    onDone()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    // --- Conversations ---
    fun refreshConversations() {
        scope.launch {
            val uid = _uiState.value.session?.uid ?: return@launch
            when (val res = api.listConversations()) {
                is ApiResult.Success -> {
                    localRepo.saveConversations(uid, res.data)
                    val sorted = localRepo.loadConversations(uid).ifEmpty { res.data }
                    _uiState.update { it.copy(conversations = sorted) }
                    notificationManager.updateAppBadge(sorted.sumOf { it.unreadCount })
                }
                is ApiResult.Failure -> Unit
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
        val cached = localRepo.loadLatestPage(uid, conversationId, limit = 40)
        val draft = localRepo.getDraft(uid, conversationId)
        notificationManager.updateActiveConversation(conversationId)
        notificationManager.cancelConversationNotifications(conversationId)
        val conv = _uiState.value.conversations.find { it.conversationId == conversationId }
        _uiState.update {
            it.copy(
                activeConversationId = conversationId,
                messagesByConv = it.messagesByConv + (conversationId to cached),
                draftsByConv = it.draftsByConv + (conversationId to draft),
                hasMoreHistoryByConv = it.hasMoreHistoryByConv + (conversationId to true),
                replyingToMessage = null,
                multiSelectMessageIds = emptySet(),
                inChatSearchResults = emptyList(),
                selectedMessageReaders = null
            )
        }
        scope.launch {
            if (conv == null) {
                refreshConversations()
            } else if (conv.isGroup && !conv.groupId.isNullOrBlank()) {
                loadGroupDetail(conv.groupId)
            }
            syncMessagesIncremental(conversationId)
            loadReadState(conversationId)
            markActiveRead(conversationId)
        }
    }

    fun closeConversation() {
        mediaController.stopAudio()
        notificationManager.updateActiveConversation(null)
        _uiState.update {
            it.copy(
                activeConversationId = null,
                replyingToMessage = null,
                multiSelectMessageIds = emptySet(),
                inChatSearchResults = emptyList(),
                selectedMessageReaders = null
            )
        }
    }

    fun togglePinConversation(conversationId: String) {
        val current = _uiState.value.conversations.find { it.conversationId == conversationId } ?: return
        val newPinned = !current.pinned
        scope.launch {
            when (val res = api.pinConversation(conversationId, newPinned)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(infoMessage = if (newPinned) "已置顶会话" else "已取消置顶") }
                    refreshConversations()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun clearConversationHistory(conversationId: String) {
        val uid = _uiState.value.session?.uid ?: return
        scope.launch {
            when (val res = api.clearConversationHistory(conversationId)) {
                is ApiResult.Success -> {
                    localRepo.clearConversationMessages(uid, conversationId)
                    _uiState.update {
                        it.copy(
                            messagesByConv = it.messagesByConv + (conversationId to emptyList()),
                            hasMoreHistoryByConv = it.hasMoreHistoryByConv + (conversationId to false),
                            infoMessage = "聊天记录已清空"
                        )
                    }
                    refreshConversations()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun deleteConversation(conversationId: String, clearHistory: Boolean = false) {
        val uid = _uiState.value.session?.uid ?: return
        scope.launch {
            when (val res = api.deleteConversation(conversationId, clearHistory)) {
                is ApiResult.Success -> {
                    localRepo.deleteConversation(uid, conversationId, clearMessages = clearHistory)
                    _uiState.update {
                        it.copy(
                            conversations = it.conversations.filterNot { c -> c.conversationId == conversationId },
                            messagesByConv = if (clearHistory) it.messagesByConv - conversationId else it.messagesByConv,
                            infoMessage = "会话已删除"
                        )
                    }
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun saveDraft(conversationId: String, text: String) {
        val uid = _uiState.value.session?.uid ?: return
        localRepo.saveDraft(uid, conversationId, text)
        _uiState.update { it.copy(draftsByConv = it.draftsByConv + (conversationId to text)) }
    }

    // --- Local FTS4 Search ---
    fun searchLocalMessages(query: String, conversationId: String? = null) {
        val uid = _uiState.value.session?.uid ?: return
        if (query.isBlank()) {
            if (conversationId == null) {
                _uiState.update { it.copy(localSearchResults = emptyList()) }
            } else {
                _uiState.update { it.copy(inChatSearchResults = emptyList()) }
            }
            return
        }
        val hits = localRepo.searchMessages(uid, query, conversationId = conversationId, limit = 50)
        if (conversationId == null) {
            _uiState.update { it.copy(localSearchResults = hits) }
        } else {
            _uiState.update { it.copy(inChatSearchResults = hits) }
        }
    }

    fun clearLocalSearch(inChat: Boolean) {
        _uiState.update {
            if (inChat) it.copy(inChatSearchResults = emptyList())
            else it.copy(localSearchResults = emptyList())
        }
    }

    // --- Pagination ---
    fun loadOlderMessages(conversationId: String) {
        val uid = _uiState.value.session?.uid ?: return
        val current = _uiState.value.messagesByConv[conversationId].orEmpty()
        val oldestSeq = current.filter { it.seq > 0L }.minOfOrNull { it.seq } ?: 0L
        scope.launch {
            val pageSize = 40
            val localOlder = if (oldestSeq > 0L) {
                localRepo.loadOlderPage(uid, conversationId, oldestSeq, limit = pageSize)
            } else emptyList()

            if (localOlder.size >= pageSize) {
                val merged = mergeMessageLists(localOlder, current)
                _uiState.update {
                    it.copy(
                        messagesByConv = it.messagesByConv + (conversationId to merged),
                        hasMoreHistoryByConv = it.hasMoreHistoryByConv + (conversationId to true)
                    )
                }
                return@launch
            }

            val fetchBefore = (localOlder + current).filter { it.seq > 0L }.minOfOrNull { it.seq }
            val res = api.listMessages(conversationId, beforeSeq = fetchBefore, limit = pageSize)
            if (res is ApiResult.Success) {
                val remote = res.data.map { it.copy(localStatus = MessageSendStatus.SENT) }
                if (remote.isNotEmpty()) {
                    localRepo.upsertMessages(uid, remote)
                }
                val merged = mergeMessageLists(remote + localOlder, current)
                _uiState.update {
                    it.copy(
                        messagesByConv = it.messagesByConv + (conversationId to merged),
                        hasMoreHistoryByConv = it.hasMoreHistoryByConv + (conversationId to (remote.size >= pageSize))
                    )
                }
            }
        }
    }

    // --- Messaging & Offline Outbox ---
    fun setReplyingTo(message: ChatMessageDto?) {
        _uiState.update { it.copy(replyingToMessage = message) }
    }

    fun toggleMessageSelection(msgId: String) {
        _uiState.update { st ->
            val next = if (st.multiSelectMessageIds.contains(msgId)) {
                st.multiSelectMessageIds - msgId
            } else {
                st.multiSelectMessageIds + msgId
            }
            st.copy(multiSelectMessageIds = next)
        }
    }

    fun clearMessageSelection() {
        _uiState.update { it.copy(multiSelectMessageIds = emptySet()) }
    }

    fun sendMessage(
        conversationId: String,
        content: String,
        mentionedUids: List<String>? = null,
        retryClientMsgId: String? = null
    ) {
        val uid = _uiState.value.session?.uid ?: return
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return
        val replyTarget = if (retryClientMsgId == null) _uiState.value.replyingToMessage else null
        val clientMsgId = retryClientMsgId ?: generateClientMsgId()
        val req = SendMessageRequest(
            clientMsgId = clientMsgId,
            content = trimmed,
            msgType = "TEXT",
            replyToMsgId = replyTarget?.msgId?.takeIf { !it.startsWith("local_") },
            mentionedUids = mentionedUids?.takeIf { it.isNotEmpty() }
        )
        val optimistic = ChatMessageDto(
            msgId = "local_$clientMsgId",
            conversationId = conversationId,
            seq = 0L,
            clientMsgId = clientMsgId,
            senderUid = uid,
            msgType = "TEXT",
            content = trimmed,
            createdAt = currentTimeMillis(),
            localStatus = MessageSendStatus.SENDING,
            replyToMsgId = replyTarget?.msgId,
            replyToSeq = replyTarget?.seq,
            replyToSenderUid = replyTarget?.senderUid,
            replyToPreview = replyTarget?.content?.take(80),
            mentionedUids = req.mentionedUids
        )
        persistAndEnqueue(uid, optimistic, req)
        if (retryClientMsgId == null) {
            saveDraft(conversationId, "")
            _uiState.update { it.copy(replyingToMessage = null) }
        }
        if (_uiState.value.session?.needsProactiveRefresh(currentTimeMillis()) == true) {
            scope.launch { api.ensureValidAccessToken() }
        }
        scope.launch { dispatchOutboxRequest(uid, req, conversationId, optimistic) }
    }

    private fun persistAndEnqueue(uid: String, optimistic: ChatMessageDto, req: SendMessageRequest) {
        val now = currentTimeMillis()
        localRepo.upsertMessages(uid, listOf(optimistic))
        localRepo.enqueueOutbox(
            uid = uid,
            clientMsgId = req.clientMsgId,
            conversationId = optimistic.conversationId,
            msgType = req.msgType,
            content = req.content,
            payloadJson = api.json.encodeToString(req),
            nowMs = now
        )
        val pendingCount = localRepo.listAllOutbox(uid).size
        _uiState.update { st ->
            val current = st.messagesByConv[optimistic.conversationId].orEmpty()
            st.copy(
                messagesByConv = st.messagesByConv + (optimistic.conversationId to mergeMessageLists(current, listOf(optimistic))),
                pendingOutboxCount = pendingCount
            )
        }
    }

    private suspend fun dispatchOutboxRequest(
        uid: String,
        req: SendMessageRequest,
        conversationId: String,
        fallbackOptimistic: ChatMessageDto?
    ) {
        val sentViaWs = ws.sendChatMessage(
            requestId = req.clientMsgId,
            conversationId = conversationId,
            clientMsgId = req.clientMsgId,
            content = req.content,
            msgType = req.msgType,
            mediaId = req.mediaId,
            replyToMsgId = req.replyToMsgId,
            mentionedUids = req.mentionedUids
        )
        if (!sentViaWs) {
            when (val res = api.sendMessage(conversationId, req)) {
                is ApiResult.Success -> {
                    localRepo.removeOutbox(uid, req.clientMsgId)
                    val confirmed = res.data.copy(localStatus = MessageSendStatus.SENT)
                    persistIncomingMessages(uid, conversationId, listOf(confirmed))
                    _uiState.update { it.copy(pendingOutboxCount = localRepo.listAllOutbox(uid).size) }
                    refreshConversations()
                }
                is ApiResult.Failure -> {
                    val existingItem = localRepo.listAllOutbox(uid).find { it.clientMsgId == req.clientMsgId }
                    val retryCount = (existingItem?.retryCount ?: 0) + 1
                    val delayMs = outboxBackoffMs[(retryCount - 1).coerceIn(0, outboxBackoffMs.lastIndex)]
                    localRepo.markOutboxFailed(uid, req.clientMsgId, retryCount, currentTimeMillis() + delayMs, res.message)
                    if (fallbackOptimistic != null) {
                        persistIncomingMessages(uid, conversationId, listOf(fallbackOptimistic.copy(localStatus = MessageSendStatus.FAILED)))
                    }
                    _uiState.update { it.copy(pendingOutboxCount = localRepo.listAllOutbox(uid).size) }
                }
            }
        }
    }

    private fun flushOutbox() {
        val uid = _uiState.value.session?.uid ?: return
        if (flushingOutbox) return
        scope.launch {
            flushingOutbox = true
            try {
                val ready = localRepo.listReadyOutbox(uid, currentTimeMillis(), limit = 20)
                _uiState.update { it.copy(pendingOutboxCount = localRepo.listAllOutbox(uid).size) }
                for (item in ready) {
                    val req = runCatching { api.json.decodeFromString<SendMessageRequest>(item.payloadJson) }.getOrNull()
                    if (req == null) {
                        localRepo.removeOutbox(uid, item.clientMsgId)
                        continue
                    }
                    localRepo.markOutboxSending(uid, item.clientMsgId, item.retryCount, currentTimeMillis())
                    val fallback = _uiState.value.messagesByConv[item.conversationId]?.find { it.clientMsgId == item.clientMsgId }
                    dispatchOutboxRequest(uid, req, item.conversationId, fallback)
                }
            } finally {
                flushingOutbox = false
            }
        }
    }

    // --- Rich Media Sending & Playback ---
    fun pickAndSendImage(conversationId: String) {
        mediaController.pickImage { media ->
            if (media != null) sendPickedMediaMessage(conversationId, "IMAGE", media)
        }
    }

    fun pickAndSendVideo(conversationId: String) {
        mediaController.pickVideo { media ->
            if (media != null) sendPickedMediaMessage(conversationId, "VIDEO", media)
        }
    }

    fun pickAndSendFile(conversationId: String) {
        mediaController.pickFile { media ->
            if (media != null) sendPickedMediaMessage(conversationId, "FILE", media)
        }
    }

    fun startVoiceRecording() {
        mediaController.startVoiceRecording { ok, err ->
            if (!ok && !err.isNullOrBlank()) showError(err)
        }
    }

    fun stopAndSendVoiceRecording(conversationId: String) {
        mediaController.stopVoiceRecording { media ->
            if (media != null) sendPickedMediaMessage(conversationId, "VOICE", media)
        }
    }

    fun cancelVoiceRecording() {
        mediaController.cancelVoiceRecording()
    }

    private fun sendPickedMediaMessage(conversationId: String, kind: String, media: PickedMedia) {
        val uid = _uiState.value.session?.uid ?: return
        if (_uiState.value.session?.needsProactiveRefresh(currentTimeMillis()) == true) {
            scope.launch { api.ensureValidAccessToken() }
        }
        scope.launch {
            _uiState.update { it.copy(uploadingMedia = true) }
            val thumbBytes = media.thumbnailBytes ?: if (kind == "IMAGE") createImageThumbnail(media.bytes, 360) else null
            val uploaded = uploadMediaInternal(
                kind = kind,
                fileName = media.fileName,
                mimeType = media.mimeType,
                bytes = media.bytes,
                thumbBytes = thumbBytes,
                width = media.width,
                height = media.height,
                durationMs = media.durationMs
            )
            _uiState.update { it.copy(uploadingMedia = false) }
            if (uploaded == null) return@launch

            val replyTarget = _uiState.value.replyingToMessage
            val clientMsgId = generateClientMsgId()
            val label = when (kind) {
                "IMAGE" -> "[图片]"
                "VOICE" -> "[语音]"
                "VIDEO" -> "[视频]"
                "FILE" -> media.fileName
                else -> media.fileName
            }
            val req = SendMessageRequest(
                clientMsgId = clientMsgId,
                content = label,
                msgType = kind,
                mediaId = uploaded.mediaId,
                replyToMsgId = replyTarget?.msgId?.takeIf { !it.startsWith("local_") }
            )
            val optimistic = ChatMessageDto(
                msgId = "local_$clientMsgId",
                conversationId = conversationId,
                seq = 0L,
                clientMsgId = clientMsgId,
                senderUid = uid,
                msgType = kind,
                content = label,
                createdAt = currentTimeMillis(),
                localStatus = MessageSendStatus.SENDING,
                mediaId = uploaded.mediaId,
                mediaUrl = uploaded.downloadUrl,
                thumbnailUrl = uploaded.thumbnailUrl,
                fileName = media.fileName,
                mimeType = media.mimeType,
                fileSize = media.bytes.size.toLong(),
                mediaWidth = media.width,
                mediaHeight = media.height,
                mediaDurationMs = media.durationMs,
                replyToMsgId = replyTarget?.msgId,
                replyToPreview = replyTarget?.content?.take(80)
            )
            persistAndEnqueue(uid, optimistic, req)
            _uiState.update { it.copy(replyingToMessage = null) }
            dispatchOutboxRequest(uid, req, conversationId, optimistic)
        }
    }

    private suspend fun uploadMediaInternal(
        kind: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        thumbBytes: ByteArray?,
        width: Int?,
        height: Int?,
        durationMs: Long?
    ): MediaObjectDto? {
        val presignRes = api.presignMedia(
            PresignMediaRequest(
                kind = kind,
                fileName = fileName,
                mimeType = mimeType,
                sizeBytes = bytes.size.toLong(),
                width = width,
                height = height,
                durationMs = durationMs,
                hasThumbnail = thumbBytes != null && thumbBytes.isNotEmpty()
            )
        )
        val presign = when (presignRes) {
            is ApiResult.Success -> presignRes.data
            is ApiResult.Failure -> {
                showError("申请上传地址失败：${presignRes.message}")
                return null
            }
        }
        val mainPut = api.putDirectUpload(presign.uploadUrl, presign.uploadHeaders, bytes)
        if (mainPut is ApiResult.Failure) {
            showError("上传文件失败：${mainPut.message}")
            return null
        }
        if (thumbBytes != null && !presign.thumbnailUploadUrl.isNullOrBlank()) {
            val thumbPut = api.putDirectUpload(
                presign.thumbnailUploadUrl,
                presign.thumbnailUploadHeaders.orEmpty(),
                thumbBytes
            )
            if (thumbPut is ApiResult.Failure) {
                // Non-fatal: server will fallback to main object
            }
        }
        return when (val done = api.completeMedia(presign.mediaId)) {
            is ApiResult.Success -> done.data
            is ApiResult.Failure -> {
                showError("确认上传失败：${done.message}")
                null
            }
        }
    }

    fun togglePlayAudio(message: ChatMessageDto) {
        val id = message.msgId.ifBlank { message.clientMsgId }
        if (_uiState.value.playingAudioId == id) {
            mediaController.stopAudio()
            return
        }
        val rawUrl = message.mediaUrl ?: return
        scope.launch {
            api.ensureValidAccessToken()
            val fullUrl = api.resolveUrl(rawUrl)
            val hdrs = api.authHeadersFor(fullUrl)
            mediaController.playAudio(id, fullUrl, hdrs)
        }
    }

    fun openVideoMessage(message: ChatMessageDto) {
        val rawUrl = message.mediaUrl ?: return
        scope.launch {
            api.ensureValidAccessToken()
            val fullUrl = api.resolveUrl(rawUrl)
            mediaController.openVideo(fullUrl, message.fileName ?: "video.mp4", api.authHeadersFor(fullUrl))
        }
    }

    fun openFileMessage(message: ChatMessageDto) {
        val rawUrl = message.mediaUrl ?: return
        scope.launch {
            _uiState.update { it.copy(infoMessage = "正在下载文件...") }
            when (val res = api.downloadBytes(rawUrl)) {
                is ApiResult.Success -> {
                    mediaController.openFile(
                        bytes = res.data,
                        fileName = message.fileName ?: "file.bin",
                        mimeType = message.mimeType ?: "application/octet-stream"
                    )
                }
                is ApiResult.Failure -> showError("下载失败：${res.message}")
            }
        }
    }

    // --- Recall / Forward / Delete Local / Typing / Read Receipts ---
    fun recallMessage(conversationId: String, msgId: String) {
        val uid = _uiState.value.session?.uid ?: return
        scope.launch {
            when (val res = api.recallMessage(conversationId, msgId)) {
                is ApiResult.Success -> {
                    localRepo.markRecalled(
                        uid = uid,
                        conversationId = conversationId,
                        msgId = msgId,
                        content = res.data.content,
                        recalledByUid = res.data.recalledByUid,
                        recalledAt = res.data.recalledAt
                    )
                    applyRecalledInState(conversationId, msgId, res.data.content, res.data.recalledByUid, res.data.recalledAt)
                    refreshConversations()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun forwardMessages(
        mode: String,
        sourceConversationId: String,
        messageIds: List<String>,
        targetConversationIds: List<String>,
        title: String? = null
    ) {
        if (messageIds.isEmpty() || targetConversationIds.isEmpty()) return
        scope.launch {
            when (val res = api.forwardMessages(
                ForwardMessagesRequest(
                    mode = mode,
                    sourceConversationId = sourceConversationId,
                    messageIds = messageIds,
                    targetConversationIds = targetConversationIds,
                    title = title
                )
            )) {
                is ApiResult.Success -> {
                    val uid = _uiState.value.session?.uid
                    if (uid != null) {
                        res.data.groupBy { it.conversationId }.forEach { (cid, msgs) ->
                            persistIncomingMessages(uid, cid, msgs.map { it.copy(localStatus = MessageSendStatus.SENT) })
                        }
                    }
                    _uiState.update { it.copy(multiSelectMessageIds = emptySet(), infoMessage = "已转发") }
                    refreshConversations()
                }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun deleteMessageLocal(conversationId: String, message: ChatMessageDto) {
        val uid = _uiState.value.session?.uid ?: return
        localRepo.deleteMessageLocal(uid, message)
        val key = localRepo.messageKey(message)
        _uiState.update { st ->
            val filtered = st.messagesByConv[conversationId].orEmpty().filterNot { localRepo.messageKey(it) == key }
            st.copy(
                messagesByConv = st.messagesByConv + (conversationId to filtered),
                multiSelectMessageIds = st.multiSelectMessageIds - message.msgId
            )
        }
    }

    fun deleteSelectedMessagesLocal(conversationId: String) {
        val selected = _uiState.value.multiSelectMessageIds
        if (selected.isEmpty()) return
        val targets = _uiState.value.messagesByConv[conversationId].orEmpty().filter { selected.contains(it.msgId) }
        targets.forEach { deleteMessageLocal(conversationId, it) }
        _uiState.update { it.copy(multiSelectMessageIds = emptySet()) }
    }

    fun notifyTyping(conversationId: String) {
        val now = currentTimeMillis()
        val prev = lastTypingSentAt[conversationId] ?: 0L
        if (now - prev < 3_000L) return
        lastTypingSentAt[conversationId] = now
        scope.launch { ws.sendTyping(conversationId, true) }
    }

    fun loadReadState(conversationId: String) {
        scope.launch {
            when (val res = api.getReadState(conversationId)) {
                is ApiResult.Success -> _uiState.update { st ->
                    st.copy(readSeqsByConv = st.readSeqsByConv + (conversationId to res.data))
                }
                is ApiResult.Failure -> Unit
            }
        }
    }

    fun loadMessageReaders(conversationId: String, seq: Long) {
        if (seq <= 0L) return
        scope.launch {
            when (val res = api.getMessageReaders(conversationId, seq)) {
                is ApiResult.Success -> _uiState.update { it.copy(selectedMessageReaders = res.data) }
                is ApiResult.Failure -> showError(res.message)
            }
        }
    }

    fun dismissMessageReaders() {
        _uiState.update { it.copy(selectedMessageReaders = null) }
    }

    // --- Incremental sync & Read Receipts ---
    private suspend fun syncMessagesIncremental(conversationId: String) {
        val uid = _uiState.value.session?.uid ?: return
        val maxSeq = localRepo.getMaxSeq(uid, conversationId)
        val res = if (maxSeq > 0L) {
            api.listMessages(conversationId, afterSeq = maxSeq, limit = 100)
        } else {
            api.listMessages(conversationId, beforeSeq = null, limit = 40)
        }
        if (res is ApiResult.Success && res.data.isNotEmpty()) {
            val incoming = res.data.map { it.copy(localStatus = MessageSendStatus.SENT) }
            persistIncomingMessages(uid, conversationId, incoming)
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
                if (it.conversationId == conversationId) it.copy(unreadCount = 0, mentionCount = 0, lastReadSeq = maxSeq) else it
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
                flushOutbox()
            }
            is WsEvent.NewMessage -> {
                val msg = event.message.copy(localStatus = MessageSendStatus.SENT)
                persistIncomingMessages(uid, msg.conversationId, listOf(msg))
                val isCurrentOpenForeground = _uiState.value.activeConversationId == msg.conversationId &&
                    notificationManager.isAppForeground.value
                if (msg.senderUid != uid) {
                    if (isCurrentOpenForeground) {
                        scope.launch { markActiveRead(msg.conversationId) }
                    } else {
                        val settings = _uiState.value.pushSettings
                        val mentionedMe = msg.mentionedUids?.any { it == uid || it == "ALL" } == true
                        val isMuted = settings.mutedConversationIds.contains(msg.conversationId)
                        if (settings.enabled && (!isMuted || mentionedMe)) {
                            val conv = _uiState.value.conversations.find { it.conversationId == msg.conversationId }
                            val title = if (settings.showPreview) {
                                conv?.displayTitle
                                    ?: _uiState.value.contacts.find { it.contactId == msg.senderUid }?.displayName
                                    ?: msg.senderUid
                            } else "YouChat"
                            val bodyPrefix = if (mentionedMe) "[有人@你] " else ""
                            val body = if (settings.showPreview) {
                                val raw = msg.content.ifBlank { "[新消息]" }
                                bodyPrefix + if (raw.length > 140) raw.take(140) + "…" else raw
                            } else {
                                if (mentionedMe) "[有人@你] 你收到一条新消息" else "你收到一条新消息"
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
                localRepo.removeOutbox(uid, msg.clientMsgId)
                persistIncomingMessages(uid, msg.conversationId, listOf(msg))
                _uiState.update { it.copy(pendingOutboxCount = localRepo.listAllOutbox(uid).size) }
                refreshConversations()
            }
            is WsEvent.MessageRecalled -> {
                localRepo.markRecalled(uid, event.conversationId, event.msgId, event.content, event.recalledByUid, event.recalledAt)
                applyRecalledInState(event.conversationId, event.msgId, event.content, event.recalledByUid, event.recalledAt)
                refreshConversations()
            }
            is WsEvent.ReadReceipt -> {
                _uiState.update { st ->
                    val existing = st.readSeqsByConv[event.conversationId].orEmpty().toMutableMap()
                    val prev = existing[event.readerUid] ?: 0L
                    if (event.readSeq > prev) {
                        existing[event.readerUid] = event.readSeq
                    }
                    st.copy(readSeqsByConv = st.readSeqsByConv + (event.conversationId to existing))
                }
                refreshConversations()
            }
            is WsEvent.Typing -> {
                val e = event.event
                if (e.uid == uid) return
                val cid = e.conversationId
                val map = typingExpiryByConv.getOrPut(cid) { mutableMapOf() }
                val now = currentTimeMillis()
                if (e.typing) {
                    map[e.uid] = (e.nickName.ifBlank { e.uid }) to (now + 5_000L)
                    scope.launch {
                        delay(5_200L)
                        pruneTyping(cid)
                    }
                } else {
                    map.remove(e.uid)
                }
                pruneTyping(cid)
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
            is WsEvent.GroupUpdated -> {
                refreshGroups()
                refreshConversations()
                loadGroupDetail(event.gid)
            }
            is WsEvent.GroupJoinRequest -> {
                _uiState.update { it.copy(infoMessage = "收到新的入群申请") }
                refreshPendingGroupRequests()
                loadGroupDetail(event.request.gid)
            }
            is WsEvent.GroupMemberRemoved -> {
                if (event.uid == uid) {
                    _uiState.update { it.copy(infoMessage = "你已被移出群聊") }
                    refreshGroups()
                    refreshConversations()
                } else {
                    loadGroupDetail(event.gid)
                    refreshConversations()
                }
            }
            is WsEvent.GroupDismissed -> {
                _uiState.update { it.copy(infoMessage = "群聊已解散") }
                refreshGroups()
                refreshConversations()
            }
            is WsEvent.ErrorFrame -> {
                showError(event.message)
                event.requestId?.let { rid ->
                    val cid = _uiState.value.activeConversationId ?: return@let
                    val failed = _uiState.value.messagesByConv[cid]?.find { it.clientMsgId == rid }
                    if (failed != null) {
                        persistIncomingMessages(uid, cid, listOf(failed.copy(localStatus = MessageSendStatus.FAILED)))
                    }
                }
            }
        }
    }

    private fun pruneTyping(cid: String) {
        val now = currentTimeMillis()
        val map = typingExpiryByConv[cid] ?: return
        map.entries.removeAll { it.value.second <= now }
        _uiState.update { st ->
            st.copy(typingUsersByConv = st.typingUsersByConv + (cid to map.values.map { it.first }))
        }
    }

    private fun applyRecalledInState(
        conversationId: String,
        msgId: String,
        content: String,
        recalledByUid: String?,
        recalledAt: Long?
    ) {
        _uiState.update { st ->
            val updated = st.messagesByConv[conversationId].orEmpty().map { m ->
                if (m.msgId == msgId) {
                    m.copy(
                        recalled = true,
                        content = content,
                        recalledByUid = recalledByUid,
                        recalledAt = recalledAt,
                        mediaUrl = null,
                        thumbnailUrl = null,
                        forwardItemsJson = null
                    )
                } else m
            }
            st.copy(messagesByConv = st.messagesByConv + (conversationId to updated))
        }
    }

    // --- Push ---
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
                    localRepo.saveLastPushToken(tokenInfo.provider, tokenInfo.token)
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
                    localRepo.savePushSettings(uid, res.data)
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
                    localRepo.savePushSettings(uid, res.data)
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
                    localRepo.savePushSettings(uid, res.data)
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

    private fun persistIncomingMessages(uid: String, conversationId: String, incoming: List<ChatMessageDto>) {
        localRepo.upsertMessages(uid, incoming)
        val existing = _uiState.value.messagesByConv[conversationId]
            ?: localRepo.loadLatestPage(uid, conversationId, limit = 40)
        val merged = mergeMessageLists(existing, incoming)
        _uiState.update {
            it.copy(messagesByConv = it.messagesByConv + (conversationId to merged))
        }
    }

    private fun mergeMessageLists(
        existing: List<ChatMessageDto>,
        incoming: List<ChatMessageDto>
    ): List<ChatMessageDto> {
        val map = LinkedHashMap<String, ChatMessageDto>()
        for (m in existing) {
            map[localRepo.messageKey(m)] = m
        }
        for (m in incoming) {
            map[localRepo.messageKey(m)] = m
        }
        return map.values.sortedWith(
            compareBy<ChatMessageDto>(
                { if (it.seq > 0L) 0 else 1 },
                { if (it.seq > 0L) it.seq else it.createdAt },
                { it.createdAt }
            )
        )
    }

    private fun hydrateCache(uid: String) {
        _uiState.update {
            it.copy(
                conversations = localRepo.loadConversations(uid),
                contacts = localRepo.loadContacts(uid),
                groups = localRepo.loadGroups(uid),
                pushSettings = localRepo.loadPushSettings(uid) ?: PushSettingsDto(),
                pendingOutboxCount = localRepo.listAllOutbox(uid).size
            )
        }
    }
}
