package com.zzh.youchat.state

import com.zzh.youchat.data.local.LocalChatStore
import com.zzh.youchat.data.model.*
import com.zzh.youchat.network.*
import com.zzh.youchat.platform.createKeyValueStore
import com.zzh.youchat.platform.currentTimeMillis
import com.zzh.youchat.platform.generateClientMsgId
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
    val activeConversationId: String? = null
) {
    val isLoggedIn: Boolean get() = session != null && session.token.isNotBlank()
    val totalUnread: Int get() = conversations.sumOf { it.unreadCount }
    val pendingApplyCount: Int get() = incomingApplies.count { it.status == "NOT_OPERATED" }
}

class YouChatAppState {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = LocalChatStore(createKeyValueStore())

    private val _uiState = MutableStateFlow(
        YouChatUiState(
            serverUrl = store.getServerUrl(),
            session = store.getSession()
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
        scope.launch {
            ws.connectionState.collect { state ->
                _uiState.update { it.copy(wsState = state) }
            }
        }
        scope.launch {
            ws.events.collect { event ->
                handleWsEvent(event)
            }
        }
        _uiState.value.session?.let { s ->
            hydrateCache(s.uid)
            ws.start(scope)
            refreshAll()
        }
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
        _uiState.update { it.copy(serverUrl = cleaned, infoMessage = "服务器地址已更新") }
        if (!_uiState.value.isLoggedIn) {
            fetchCaptcha()
        } else {
            ws.start(scope)
            refreshAll()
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
                    ws.start(scope)
                    refreshAll()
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
            _uiState.update { it.copy(isLoading = true) }
            runCatching { api.logout(rt) }
            handleLocalLogout(null)
            onComplete()
        }
    }

    private fun handleLocalLogout(banner: String?) {
        ws.stop()
        store.clearSession()
        _uiState.update {
            YouChatUiState(
                serverUrl = it.serverUrl,
                errorMessage = banner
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
        _uiState.update {
            it.copy(
                activeConversationId = conversationId,
                messagesByConv = it.messagesByConv + (conversationId to cached),
                draftsByConv = it.draftsByConv + (conversationId to draft)
            )
        }
        scope.launch {
            syncMessagesIncremental(conversationId)
            markActiveRead(conversationId)
        }
    }

    fun closeConversation() {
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
        _uiState.update { state ->
            val updatedConvs = state.conversations.map {
                if (it.conversationId == conversationId) it.copy(unreadCount = 0, lastReadSeq = maxSeq) else it
            }
            state.copy(conversations = updatedConvs)
        }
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
                if (_uiState.value.activeConversationId == msg.conversationId && msg.senderUid != uid) {
                    scope.launch { markActiveRead(msg.conversationId) }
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
                contacts = store.loadContacts(uid)
            )
        }
    }
}
