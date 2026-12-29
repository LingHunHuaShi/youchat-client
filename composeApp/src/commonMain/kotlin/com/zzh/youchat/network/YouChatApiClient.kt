package com.zzh.youchat.network

import com.zzh.youchat.data.model.*
import com.zzh.youchat.platform.createHttpClientEngine
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.request.*
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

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
            requestTimeoutMillis = 45_000
            socketTimeoutMillis = 45_000
            connectTimeoutMillis = 15_000
        }
    }

    private val refreshMutex = Mutex()

    private fun apiUrl(path: String): String {
        val base = baseUrlProvider().trim().trimEnd('/')
        return "$base/api$path"
    }

    private fun HttpRequestBuilder.bearer(token: String) {
        header(HttpHeaders.Authorization, "Bearer $token")
    }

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

    suspend fun changePassword(req: ChangePasswordRequest): ApiResult<String> = executeAuthorized { token ->
        httpClient.put(apiUrl("/users/me/password")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(req)
        }
    }

    suspend fun listContacts(): ApiResult<List<ContactDto>> = executeAuthorized { token ->
        httpClient.get(apiUrl("/contacts")) { bearer(token) }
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

    suspend fun markRead(conversationId: String, readSeq: Long): ApiResult<ConversationDto> = executeAuthorized { token ->
        httpClient.post(apiUrl("/conversations/$conversationId/read")) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(ReadReceiptRequest(readSeq))
        }
    }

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
