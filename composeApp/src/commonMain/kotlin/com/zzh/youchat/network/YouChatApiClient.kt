package com.zzh.youchat.network

import com.zzh.youchat.data.model.*
import com.zzh.youchat.platform.createHttpClientEngine
import com.zzh.youchat.platform.currentTimeMillis
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.request.*
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Failure(val code: Int, val message: String) : ApiResult<Nothing>()
}

sealed class RefreshOutcome {
    data class Refreshed(val session: AuthSessionDto) : RefreshOutcome()
    data class AuthInvalid(val code: Int, val message: String) : RefreshOutcome()
    data class TransientFailure(val code: Int, val message: String) : RefreshOutcome()
    data object AlreadyLoggedOut : RefreshOutcome()
}

class YouChatApiClient(
    private val baseUrlProvider: () -> String,
    private val sessionProvider: () -> AuthSessionDto?,
    private val onSessionUpdated: (AuthSessionDto) -> Unit,
    private val onSessionExpired: () -> Unit,
    private val deviceIdProvider: () -> String? = { null },
    private val clock: () -> Long = { currentTimeMillis() }
) {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    val httpClient = HttpClient(createHttpClientEngine()) {
        install(ContentNegotiation) {
            json(this@YouChatApiClient.json)
        }
        install(WebSockets)
        install(HttpTimeout) {
            requestTimeoutMillis = 60_000
            socketTimeoutMillis = 60_000
            connectTimeoutMillis = 15_000
        }
    }

    private val refreshMutex = Mutex()

    fun resolveUrl(urlOrPath: String): String {
        val raw = urlOrPath.trim()
        if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            return raw
        }
        val base = baseUrlProvider().trim().trimEnd('/')
        return if (raw.startsWith("/")) "$base$raw" else "$base/$raw"
    }

    private fun isOwnServerUrl(fullUrl: String): Boolean {
        val base = baseUrlProvider().trim().trimEnd('/')
        return base.isNotEmpty() && fullUrl.startsWith(base, ignoreCase = true)
    }

    fun authHeadersFor(urlOrPath: String): Map<String, String> {
        val full = resolveUrl(urlOrPath)
        val token = sessionProvider()?.token
        return if (!token.isNullOrBlank() && isOwnServerUrl(full)) {
            mapOf(HttpHeaders.Authorization to "Bearer $token")
        } else {
            emptyMap()
        }
    }

    private fun apiUrl(path: String): String {
        val base = baseUrlProvider().trim().trimEnd('/')
        return "$base/api$path"
    }

    private fun HttpRequestBuilder.bearer(token: String) {
        header(HttpHeaders.Authorization, "Bearer $token")
    }

    // --- Auth & Users ---
    suspend fun getCaptcha(): ApiResult<CaptchaDto> = executePublic {
        httpClient.get(apiUrl("/auth/captcha"))
    }

    suspend fun register(req: RegisterRequest): ApiResult<String> = executePublic {
        httpClient.post(apiUrl("/auth/register")) {
            contentType(ContentType.Application.Json)
            setBody(req)
        }
    }

    suspend fun login(req: LoginRequest): ApiResult<AuthSessionDto> = executePublic {
        httpClient.post(apiUrl("/auth/login")) {
            contentType(ContentType.Application.Json)
            setBody(req)
        }
    }

    suspend fun logout(refreshToken: String? = null): ApiResult<String> = executeAuthorized { token ->
        val latestRefreshToken = sessionProvider()?.refreshToken ?: refreshToken
        httpClient.post(apiUrl("/auth/logout")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(LogoutRequest(latestRefreshToken))
        }
    }

    suspend fun getMe(): ApiResult<UserDto> = executeAuthorized { token ->
        httpClient.get(apiUrl("/auth/me")) { bearer(token) }
    }

    suspend fun searchUsers(keyword: String): ApiResult<List<UserDto>> = executeAuthorized { token ->
        httpClient.get(apiUrl("/users/search")) {
            bearer(token)
            parameter("keyword", keyword)
            parameter("limit", 20)
        }
    }

    suspend fun updateProfile(req: UpdateProfileRequest): ApiResult<UserDto> = executeAuthorized { token ->
        httpClient.put(apiUrl("/users/me")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(req)
        }
    }

    suspend fun updateMyAvatar(mediaId: String): ApiResult<UserDto> = executeAuthorized { token ->
        httpClient.put(apiUrl("/users/me/avatar")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(UpdateAvatarRequest(mediaId = mediaId))
        }
    }

    suspend fun changePassword(req: ChangePasswordRequest): ApiResult<String> = executeAuthorized { token ->
        httpClient.put(apiUrl("/users/me/password")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(req)
        }
    }

    // --- Contacts & Relationships ---
    suspend fun listContacts(): ApiResult<List<ContactDto>> = executeAuthorized { token ->
        httpClient.get(apiUrl("/contacts")) { bearer(token) }
    }

    suspend fun listBlacklist(): ApiResult<List<ContactDto>> = executeAuthorized { token ->
        httpClient.get(apiUrl("/contacts/blacklist")) { bearer(token) }
    }

    suspend fun listFriendGroups(): ApiResult<List<String>> = executeAuthorized { token ->
        httpClient.get(apiUrl("/contacts/groups")) { bearer(token) }
    }

    suspend fun updateContact(contactUid: String, req: UpdateContactRequest): ApiResult<ContactDto> = executeAuthorized { token ->
        httpClient.put(apiUrl("/contacts/$contactUid")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(req)
        }
    }

    suspend fun blockUser(targetUid: String): ApiResult<String> = executeAuthorized { token ->
        httpClient.post(apiUrl("/contacts/$targetUid/block")) { bearer(token) }
    }

    suspend fun unblockUser(targetUid: String): ApiResult<String> = executeAuthorized { token ->
        httpClient.delete(apiUrl("/contacts/$targetUid/block")) { bearer(token) }
    }

    suspend fun applyFriend(targetUid: String, applyInfo: String): ApiResult<ContactApplyDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/contacts/apply")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(ContactApplyRequest(targetUid, applyInfo))
        }
    }

    suspend fun listApplies(): ApiResult<ContactApplyListDto> = executeAuthorized { token ->
        httpClient.get(apiUrl("/contacts/applies")) { bearer(token) }
    }

    suspend fun handleApply(applyId: Long, action: String): ApiResult<ContactApplyDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/contacts/applies/$applyId/handle")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(HandleApplyRequest(action))
        }
    }

    suspend fun deleteFriend(contactUid: String): ApiResult<String> = executeAuthorized { token ->
        httpClient.delete(apiUrl("/contacts/$contactUid")) { bearer(token) }
    }

    // --- Groups ---
    suspend fun listMyGroups(): ApiResult<List<GroupDetailDto>> = executeAuthorized { token ->
        httpClient.get(apiUrl("/groups")) { bearer(token) }
    }

    suspend fun searchGroups(keyword: String): ApiResult<List<GroupDetailDto>> = executeAuthorized { token ->
        httpClient.get(apiUrl("/groups/search")) {
            bearer(token)
            parameter("keyword", keyword)
            parameter("limit", 20)
        }
    }

    suspend fun getGroupDetail(gid: String): ApiResult<GroupDetailDto> = executeAuthorized { token ->
        httpClient.get(apiUrl("/groups/$gid")) { bearer(token) }
    }

    suspend fun createGroup(req: CreateGroupRequest): ApiResult<GroupDetailDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/groups")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(req)
        }
    }

    suspend fun updateGroup(gid: String, req: UpdateGroupRequest): ApiResult<GroupDetailDto> = executeAuthorized { token ->
        httpClient.put(apiUrl("/groups/$gid")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(req)
        }
    }

    suspend fun updateGroupAvatar(gid: String, mediaId: String): ApiResult<GroupDetailDto> = executeAuthorized { token ->
        httpClient.put(apiUrl("/groups/$gid/avatar")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(UpdateAvatarRequest(mediaId = mediaId))
        }
    }

    suspend fun dissolveGroup(gid: String): ApiResult<String> = executeAuthorized { token ->
        httpClient.delete(apiUrl("/groups/$gid")) { bearer(token) }
    }

    suspend fun listGroupMembers(gid: String): ApiResult<List<GroupMemberDto>> = executeAuthorized { token ->
        httpClient.get(apiUrl("/groups/$gid/members")) { bearer(token) }
    }

    suspend fun inviteGroupMembers(gid: String, memberUids: List<String>, reason: String = ""): ApiResult<JsonElement> = executeAuthorized { token ->
        httpClient.post(apiUrl("/groups/$gid/invite")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(InviteGroupMembersRequest(memberUids, reason))
        }
    }

    suspend fun joinGroup(gid: String, reason: String = ""): ApiResult<JsonElement> = executeAuthorized { token ->
        httpClient.post(apiUrl("/groups/$gid/join")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(JoinGroupRequestBody(reason))
        }
    }

    suspend fun listGroupRequests(gid: String): ApiResult<List<GroupJoinRequestDto>> = executeAuthorized { token ->
        httpClient.get(apiUrl("/groups/$gid/requests")) { bearer(token) }
    }

    suspend fun listPendingGroupRequests(): ApiResult<List<GroupJoinRequestDto>> = executeAuthorized { token ->
        httpClient.get(apiUrl("/groups/requests/pending")) { bearer(token) }
    }

    suspend fun handleGroupRequest(gid: String, requestId: String, action: String): ApiResult<GroupJoinRequestDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/groups/$gid/requests/$requestId/handle")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(HandleGroupRequestBody(action))
        }
    }

    suspend fun kickGroupMember(gid: String, targetUid: String): ApiResult<String> = executeAuthorized { token ->
        httpClient.delete(apiUrl("/groups/$gid/members/$targetUid")) { bearer(token) }
    }

    suspend fun leaveGroup(gid: String): ApiResult<String> = executeAuthorized { token ->
        httpClient.post(apiUrl("/groups/$gid/leave")) { bearer(token) }
    }

    suspend fun transferGroupOwner(gid: String, newOwnerUid: String): ApiResult<String> = executeAuthorized { token ->
        httpClient.post(apiUrl("/groups/$gid/transfer")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(TransferOwnerRequest(newOwnerUid))
        }
    }

    suspend fun updateGroupMemberRole(gid: String, targetUid: String, role: String): ApiResult<GroupMemberDto> = executeAuthorized { token ->
        httpClient.put(apiUrl("/groups/$gid/members/$targetUid/role")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(UpdateMemberRoleRequest(role))
        }
    }

    suspend fun updateMyGroupNickname(gid: String, nicknameInGroup: String): ApiResult<GroupMemberDto> = executeAuthorized { token ->
        httpClient.put(apiUrl("/groups/$gid/members/me")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(UpdateGroupMemberMeRequest(nicknameInGroup))
        }
    }

    // --- Conversations & Messages ---
    suspend fun listConversations(): ApiResult<List<ConversationDto>> = executeAuthorized { token ->
        httpClient.get(apiUrl("/conversations")) { bearer(token) }
    }

    suspend fun openDirectConversation(peerUid: String): ApiResult<ConversationDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/conversations/direct")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(DirectConversationRequest(peerUid))
        }
    }

    suspend fun pinConversation(conversationId: String, pinned: Boolean): ApiResult<ConversationDto> = executeAuthorized { token ->
        httpClient.put(apiUrl("/conversations/$conversationId/pin")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(PinConversationRequest(pinned))
        }
    }

    suspend fun clearConversationHistory(conversationId: String): ApiResult<ConversationDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/conversations/$conversationId/clear")) { bearer(token) }
    }

    suspend fun deleteConversation(conversationId: String, clearHistory: Boolean = false): ApiResult<String> = executeAuthorized { token ->
        httpClient.delete(apiUrl("/conversations/$conversationId")) {
            bearer(token)
            parameter("clearHistory", clearHistory)
        }
    }

    suspend fun listMessages(
        conversationId: String,
        afterSeq: Long? = null,
        beforeSeq: Long? = null,
        limit: Int = 50
    ): ApiResult<List<ChatMessageDto>> = executeAuthorized { token ->
        httpClient.get(apiUrl("/conversations/$conversationId/messages")) {
            bearer(token)
            if (afterSeq != null) parameter("afterSeq", afterSeq)
            if (beforeSeq != null) parameter("beforeSeq", beforeSeq)
            parameter("limit", limit)
        }
    }

    suspend fun sendMessage(
        conversationId: String,
        req: SendMessageRequest
    ): ApiResult<ChatMessageDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/conversations/$conversationId/messages")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(req)
        }
    }

    suspend fun recallMessage(conversationId: String, msgId: String): ApiResult<ChatMessageDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/conversations/$conversationId/messages/$msgId/recall")) { bearer(token) }
    }

    suspend fun forwardMessages(req: ForwardMessagesRequest): ApiResult<List<ChatMessageDto>> = executeAuthorized { token ->
        httpClient.post(apiUrl("/conversations/forward")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(req)
        }
    }

    suspend fun getMessageReaders(conversationId: String, seq: Long): ApiResult<MessageReadReceiptDto> = executeAuthorized { token ->
        httpClient.get(apiUrl("/conversations/$conversationId/messages/$seq/readers")) { bearer(token) }
    }

    suspend fun getReadState(conversationId: String): ApiResult<Map<String, Long>> = executeAuthorized { token ->
        httpClient.get(apiUrl("/conversations/$conversationId/read-state")) { bearer(token) }
    }

    suspend fun markRead(conversationId: String, readSeq: Long): ApiResult<ConversationDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/conversations/$conversationId/read")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(ReadReceiptRequest(readSeq))
        }
    }

    // --- Media ---
    suspend fun presignMedia(req: PresignMediaRequest): ApiResult<PresignUploadDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/media/presign")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(req)
        }
    }

    suspend fun putDirectUpload(url: String, headers: Map<String, String>, bytes: ByteArray): ApiResult<Unit> {
        return try {
            val res = httpClient.put(resolveUrl(url)) {
                headers.forEach { (k, v) -> header(k, v) }
                setBody(bytes)
            }
            if (res.status.value in 200..299) {
                ApiResult.Success(Unit)
            } else {
                ApiResult.Failure(res.status.value, "上传失败 (HTTP ${res.status.value})")
            }
        } catch (e: Exception) {
            ApiResult.Failure(-1, e.message ?: "上传失败")
        }
    }

    suspend fun completeMedia(mediaId: String): ApiResult<MediaObjectDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/media/$mediaId/complete")) { bearer(token) }
    }

    suspend fun downloadBytes(urlOrPath: String): ApiResult<ByteArray> {
        val fullUrl = resolveUrl(urlOrPath)
        val ownServer = isOwnServerUrl(fullUrl)
        return try {
            var activeToken: String? = null
            if (ownServer) {
                val currentSession = sessionProvider()
                if (currentSession != null && currentSession.token.isNotBlank()) {
                    activeToken = currentSession.token
                    if (currentSession.needsProactiveRefresh(clock())) {
                        when (val pre = ensureValidAccessToken()) {
                            is RefreshOutcome.Refreshed -> activeToken = pre.session.token
                            is RefreshOutcome.AuthInvalid -> return ApiResult.Failure(pre.code, pre.message)
                            is RefreshOutcome.AlreadyLoggedOut -> return ApiResult.Failure(401, "未登录")
                            is RefreshOutcome.TransientFailure -> {
                                if (currentSession.isHardExpired(clock())) {
                                    return ApiResult.Failure(pre.code, pre.message)
                                }
                            }
                        }
                    }
                }
            }
            var res = httpClient.get(fullUrl) {
                if (!activeToken.isNullOrBlank()) {
                    bearer(activeToken)
                }
            }
            if (ownServer && res.status == HttpStatusCode.Unauthorized && !activeToken.isNullOrBlank()) {
                when (val refreshed = ensureValidAccessToken(forceRefresh = true, failedToken = activeToken)) {
                    is RefreshOutcome.Refreshed -> {
                        res = httpClient.get(fullUrl) { bearer(refreshed.session.token) }
                    }
                    is RefreshOutcome.AuthInvalid -> return ApiResult.Failure(refreshed.code, refreshed.message)
                    is RefreshOutcome.AlreadyLoggedOut -> return ApiResult.Failure(401, "登录已过期，请重新登录")
                    is RefreshOutcome.TransientFailure -> return ApiResult.Failure(refreshed.code, refreshed.message)
                }
            }
            if (res.status.value in 200..299) {
                ApiResult.Success(res.bodyAsBytes())
            } else {
                ApiResult.Failure(res.status.value, "下载失败 (HTTP ${res.status.value})")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            ApiResult.Failure(-1, e.message ?: "下载失败")
        }
    }

    // --- Push ---
    suspend fun registerPushDevice(req: RegisterPushDeviceRequest): ApiResult<PushDeviceDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/push/devices")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(req)
        }
    }

    suspend fun unregisterPushDevice(provider: String, pushToken: String): ApiResult<String> = executeAuthorized { token ->
        httpClient.post(apiUrl("/push/devices/unregister")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(UnregisterPushDeviceRequest(provider = provider, token = pushToken))
        }
    }

    suspend fun getPushSettings(): ApiResult<PushSettingsDto> = executeAuthorized { token ->
        httpClient.get(apiUrl("/push/settings")) { bearer(token) }
    }

    suspend fun updatePushSettings(req: UpdatePushSettingsRequest): ApiResult<PushSettingsDto> = executeAuthorized { token ->
        httpClient.put(apiUrl("/push/settings")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(req)
        }
    }

    suspend fun setConversationMuted(conversationId: String, muted: Boolean): ApiResult<PushSettingsDto> = executeAuthorized { token ->
        httpClient.put(apiUrl("/push/conversations/$conversationId/mute")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(MuteConversationRequest(muted))
        }
    }

    suspend fun sendTestPush(): ApiResult<PushTestResultDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/push/test")) { bearer(token) }
    }

    private suspend inline fun <reified T> executePublic(
        crossinline block: suspend () -> HttpResponse
    ): ApiResult<T> {
        return try {
            parseResponse(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            ApiResult.Failure(-1, e.message ?: "网络请求失败")
        }
    }

    private suspend inline fun <reified T> executeAuthorized(
        noinline block: suspend (String) -> HttpResponse
    ): ApiResult<T> {
        val currentSession = sessionProvider()
        if (currentSession == null || currentSession.token.isBlank()) {
            return ApiResult.Failure(401, "未登录")
        }
        return try {
            var activeToken = currentSession.token
            if (currentSession.needsProactiveRefresh(clock())) {
                when (val pre = ensureValidAccessToken()) {
                    is RefreshOutcome.Refreshed -> activeToken = pre.session.token
                    is RefreshOutcome.AuthInvalid -> return ApiResult.Failure(pre.code, pre.message)
                    is RefreshOutcome.AlreadyLoggedOut -> return ApiResult.Failure(401, "未登录")
                    is RefreshOutcome.TransientFailure -> {
                        if (currentSession.isHardExpired(clock())) {
                            return ApiResult.Failure(pre.code, pre.message)
                        }
                    }
                }
            }
            var response = block(activeToken)
            if (response.status == HttpStatusCode.Unauthorized) {
                when (val refreshed = ensureValidAccessToken(forceRefresh = true, failedToken = activeToken)) {
                    is RefreshOutcome.Refreshed -> {
                        response = block(refreshed.session.token)
                    }
                    is RefreshOutcome.AuthInvalid -> {
                        return ApiResult.Failure(refreshed.code, refreshed.message)
                    }
                    is RefreshOutcome.AlreadyLoggedOut -> {
                        return ApiResult.Failure(401, "登录已过期，请重新登录")
                    }
                    is RefreshOutcome.TransientFailure -> {
                        return ApiResult.Failure(refreshed.code, refreshed.message)
                    }
                }
            }
            parseResponse(response)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            ApiResult.Failure(-1, e.message ?: "网络请求失败")
        }
    }

    suspend fun ensureValidAccessToken(
        leadTimeMs: Long? = null,
        forceRefresh: Boolean = false,
        failedToken: String? = null
    ): RefreshOutcome {
        if (!forceRefresh && failedToken == null) {
            val quick = sessionProvider() ?: return RefreshOutcome.AlreadyLoggedOut
            if (quick.token.isNotBlank() && !quick.needsProactiveRefresh(clock(), leadTimeMs)) {
                return RefreshOutcome.Refreshed(quick)
            }
        }
        return refreshMutex.withLock {
            val current = sessionProvider() ?: return@withLock RefreshOutcome.AlreadyLoggedOut
            if (failedToken != null && current.token.isNotBlank() && current.token != failedToken) {
                return@withLock RefreshOutcome.Refreshed(current)
            }
            if (!forceRefresh && failedToken == null && current.token.isNotBlank() && !current.needsProactiveRefresh(clock(), leadTimeMs)) {
                return@withLock RefreshOutcome.Refreshed(current)
            }
            if (current.refreshToken.isBlank()) {
                return@withLock if (failedToken != null) {
                    onSessionExpired()
                    RefreshOutcome.AuthInvalid(401, "登录已过期，请重新登录")
                } else {
                    RefreshOutcome.TransientFailure(0, "缺少刷新令牌")
                }
            }
            try {
                val res = httpClient.post(apiUrl("/auth/refresh")) {
                    contentType(ContentType.Application.Json)
                    setBody(RefreshRequest(refreshToken = current.refreshToken, deviceId = deviceIdProvider()))
                }
                if (res.status.value in 200..299) {
                    val parsed: ApiResult<AuthSessionDto> = parseResponse(res)
                    if (parsed is ApiResult.Success && parsed.data.token.isNotBlank()) {
                        val updated = parsed.data.withComputedExpiry(clock())
                        onSessionUpdated(updated)
                        RefreshOutcome.Refreshed(updated)
                    } else {
                        val failure = parsed as? ApiResult.Failure
                        RefreshOutcome.TransientFailure(
                            failure?.code ?: -1,
                            failure?.message ?: "刷新响应无效"
                        )
                    }
                } else {
                    val errMsg = extractErrorMessage(res)
                    if (res.status == HttpStatusCode.Unauthorized || res.status == HttpStatusCode.Forbidden) {
                        onSessionExpired()
                        RefreshOutcome.AuthInvalid(res.status.value, errMsg)
                    } else {
                        RefreshOutcome.TransientFailure(res.status.value, errMsg)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                RefreshOutcome.TransientFailure(-1, e.message ?: "网络请求失败")
            }
        }
    }

    private suspend fun extractErrorMessage(response: HttpResponse): String {
        val text = runCatching { response.bodyAsText() }.getOrDefault("")
        return runCatching {
            json.decodeFromString<ApiResponse<Unit>>(text).msg
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP ${response.status.value}"
    }

    private suspend inline fun <reified T> parseResponse(response: HttpResponse): ApiResult<T> {
        val text = response.bodyAsText()
        if (response.status.value in 200..299) {
            val envelope = json.decodeFromString<ApiResponse<T>>(text)
            val data = envelope.data
            return if (data != null) {
                ApiResult.Success(data)
            } else {
                ApiResult.Failure(envelope.code, envelope.msg.ifBlank { "响应数据为空" })
            }
        }
        val errMsg = runCatching {
            json.decodeFromString<ApiResponse<Unit>>(text).msg
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP ${response.status.value}"
        return ApiResult.Failure(response.status.value, errMsg)
    }

    fun close() {
        httpClient.close()
    }
}
