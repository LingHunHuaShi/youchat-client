package com.zzh.youchat.network

import com.zzh.youchat.data.model.*
import com.zzh.youchat.platform.createHttpClientEngine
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Failure(val code: Int, val message: String) : ApiResult<Nothing>()
}

class YouChatApiClient(
    private val baseUrlProvider: () -> String,
    private val sessionProvider: () -> AuthSessionDto?,
    private val onSessionUpdated: (AuthSessionDto) -> Unit,
    private val onSessionExpired: () -> Unit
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

    fun authHeadersFor(urlOrPath: String): Map<String, String> {
        val full = resolveUrl(urlOrPath)
        val base = baseUrlProvider().trim().trimEnd('/')
        val token = sessionProvider()?.token
        return if (!token.isNullOrBlank() && full.startsWith(base, ignoreCase = true)) {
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

    suspend fun logout(refreshToken: String?): ApiResult<String> = executeAuthorized { token ->
        httpClient.post(apiUrl("/auth/logout")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(LogoutRequest(refreshToken))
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
        return try {
            val fullUrl = resolveUrl(urlOrPath)
            val hdrs = authHeadersFor(fullUrl)
            val res = httpClient.get(fullUrl) {
                hdrs.forEach { (k, v) -> header(k, v) }
            }
            if (res.status.value in 200..299) {
                ApiResult.Success(res.bodyAsBytes())
            } else {
                ApiResult.Failure(res.status.value, "下载失败 (HTTP ${res.status.value})")
            }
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
        } catch (e: Exception) {
            ApiResult.Failure(-1, e.message ?: "网络请求失败")
        }
    }

    private suspend inline fun <reified T> executeAuthorized(
        noinline block: suspend (String) -> HttpResponse
    ): ApiResult<T> {
        val token = sessionProvider()?.token
        if (token.isNullOrBlank()) {
            return ApiResult.Failure(401, "未登录")
        }
        return try {
            var response = block(token)
            if (response.status == HttpStatusCode.Unauthorized) {
                val refreshed = tryRefreshToken()
                if (refreshed != null) {
                    response = block(refreshed.token)
                } else {
                    onSessionExpired()
                    return ApiResult.Failure(401, "登录已过期，请重新登录")
                }
            }
            parseResponse(response)
        } catch (e: Exception) {
            ApiResult.Failure(-1, e.message ?: "网络请求失败")
        }
    }

    private suspend fun tryRefreshToken(): AuthSessionDto? = refreshMutex.withLock {
        val current = sessionProvider() ?: return@withLock null
        if (current.refreshToken.isBlank()) return@withLock null
        return@withLock try {
            val res = httpClient.post(apiUrl("/auth/refresh")) {
                contentType(ContentType.Application.Json)
                setBody(RefreshRequest(current.refreshToken))
            }
            val parsed: ApiResult<AuthSessionDto> = parseResponse(res)
            if (parsed is ApiResult.Success) {
                onSessionUpdated(parsed.data)
                parsed.data
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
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
