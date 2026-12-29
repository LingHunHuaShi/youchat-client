package com.zzh.youchat.network

import com.zzh.youchat.data.model.ChatMessageDto
import com.zzh.youchat.data.model.ContactApplyDto
import com.zzh.youchat.data.model.GroupJoinRequestDto
import com.zzh.youchat.data.model.TypingEventDto
import com.zzh.youchat.data.model.WsFrameDto
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

enum class WsConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED
}

sealed class WsEvent {
    data object Connected : WsEvent()
    data class NewMessage(val message: ChatMessageDto) : WsEvent()
    data class MessageAck(val requestId: String?, val message: ChatMessageDto) : WsEvent()
    data class MessageRecalled(
        val conversationId: String,
        val msgId: String,
        val seq: Long,
        val recalledByUid: String?,
        val recalledAt: Long?,
        val content: String
    ) : WsEvent()
    data class ReadReceipt(val conversationId: String, val readerUid: String, val readSeq: Long) : WsEvent()
    data class Typing(val event: TypingEventDto) : WsEvent()
    data class FriendRequest(val apply: ContactApplyDto) : WsEvent()
    data class FriendAccepted(val conversationId: String, val peerUid: String) : WsEvent()
    data class GroupUpdated(val gid: String, val conversationId: String, val reason: String) : WsEvent()
    data class GroupJoinRequest(val request: GroupJoinRequestDto) : WsEvent()
    data class GroupMemberRemoved(val gid: String, val conversationId: String, val uid: String) : WsEvent()
    data class GroupDismissed(val gid: String, val conversationId: String) : WsEvent()
    data class ErrorFrame(val requestId: String?, val message: String) : WsEvent()
}

class YouChatWebSocketClient(
    private val httpClient: HttpClient,
    private val json: Json,
    private val baseUrlProvider: () -> String,
    private val tokenProvider: suspend (forceRefresh: Boolean, failedToken: String?) -> String?
) {
    private val _connectionState = MutableStateFlow(WsConnectionState.DISCONNECTED)
    val connectionState: StateFlow<WsConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<WsEvent>(extraBufferCapacity = 128)
    val events: SharedFlow<WsEvent> = _events.asSharedFlow()

    private val reconnectSignal = Channel<Unit>(Channel.CONFLATED)

    private var connectionJob: Job? = null
    private var activeSession: DefaultClientWebSocketSession? = null

    companion object {
        fun buildWsUrl(httpBaseUrl: String): String {
            val clean = httpBaseUrl.trim().trimEnd('/')
            val wsBase = when {
                clean.startsWith("https://", ignoreCase = true) -> "wss://" + clean.substring(8)
                clean.startsWith("http://", ignoreCase = true) -> "ws://" + clean.substring(7)
                else -> "wss://$clean"
            }
            return "$wsBase/api/ws"
        }
    }

    fun reconnectIfDisconnected() {
        if (_connectionState.value != WsConnectionState.CONNECTED) {
            reconnectSignal.trySend(Unit)
        }
    }

    fun start(scope: CoroutineScope) {
        stop()
        connectionJob = scope.launch(Dispatchers.Default) {
            var backoffMs = 1_000L
            var refreshedAfterFailure = false
            while (isActive) {
                val token = tokenProvider(false, null)
                if (token.isNullOrBlank()) {
                    _connectionState.value = WsConnectionState.DISCONNECTED
                    withTimeoutOrNull(2_000L) { reconnectSignal.receive() }
                    continue
                }
                val wsUrl = buildWsUrl(baseUrlProvider())
                _connectionState.value = WsConnectionState.CONNECTING
                var connectedInAttempt = false
                try {
                    httpClient.webSocket(
                        urlString = wsUrl,
                        request = { header(HttpHeaders.Authorization, "Bearer $token") }
                    ) {
                        connectedInAttempt = true
                        refreshedAfterFailure = false
                        activeSession = this
                        backoffMs = 1_000L
                        _connectionState.value = WsConnectionState.CONNECTED

                        val heartbeat = launch {
                            while (isActive) {
                                delay(25_000L)
                                runCatching {
                                    send(Frame.Text(json.encodeToString(WsFrameDto(type = "PING"))))
                                }
                            }
                        }

                        try {
                            for (frame in incoming) {
                                if (frame is Frame.Text) {
                                    handleIncomingText(frame.readText())
                                }
                            }
                        } finally {
                            heartbeat.cancel()
                            activeSession = null
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    // Retry with token refresh or exponential backoff
                }
                _connectionState.value = WsConnectionState.DISCONNECTED
                if (!isActive) break
                if (!connectedInAttempt && !refreshedAfterFailure) {
                    refreshedAfterFailure = true
                    val refreshed = tokenProvider(true, token)
                    if (!refreshed.isNullOrBlank() && refreshed != token) {
                        backoffMs = 1_000L
                        refreshedAfterFailure = false
                        continue
                    }
                }
                val woken = withTimeoutOrNull(backoffMs) { reconnectSignal.receive() } != null
                if (woken) {
                    backoffMs = 1_000L
                    refreshedAfterFailure = false
                } else {
                    backoffMs = (backoffMs * 2L).coerceAtMost(30_000L)
                    if (backoffMs >= 16_000L) {
                        refreshedAfterFailure = false
                    }
                }
            }
        }
    }

    fun stop() {
        connectionJob?.cancel()
        connectionJob = null
        activeSession = null
        _connectionState.value = WsConnectionState.DISCONNECTED
    }

    suspend fun sendChatMessage(
        requestId: String,
        conversationId: String,
        clientMsgId: String,
        content: String,
        msgType: String = "TEXT",
        mediaId: String? = null,
        replyToMsgId: String? = null,
        mentionedUids: List<String>? = null
    ): Boolean {
        val session = activeSession ?: return false
        val frame = WsFrameDto(
            type = "SEND_MESSAGE",
            requestId = requestId,
            payload = buildJsonObject {
                put("conversationId", conversationId)
                put("clientMsgId", clientMsgId)
                put("content", content)
                put("msgType", msgType)
                if (!mediaId.isNullOrBlank()) put("mediaId", mediaId)
                if (!replyToMsgId.isNullOrBlank()) put("replyToMsgId", replyToMsgId)
                if (!mentionedUids.isNullOrEmpty()) {
                    put("mentionedUids", buildJsonArray { mentionedUids.forEach { add(it) } })
                }
            }
        )
        return runCatching {
            session.send(Frame.Text(json.encodeToString(frame)))
            true
        }.getOrDefault(false)
    }

    suspend fun sendReadReceipt(conversationId: String, readSeq: Long) {
        val session = activeSession ?: return
        val frame = WsFrameDto(
            type = "READ_RECEIPT",
            payload = buildJsonObject {
                put("conversationId", conversationId)
                put("readSeq", readSeq)
            }
        )
        runCatching {
            session.send(Frame.Text(json.encodeToString(frame)))
        }
    }

    suspend fun sendTyping(conversationId: String, typing: Boolean) {
        val session = activeSession ?: return
        val frame = WsFrameDto(
            type = "TYPING",
            payload = buildJsonObject {
                put("conversationId", conversationId)
                put("typing", typing)
            }
        )
        runCatching {
            session.send(Frame.Text(json.encodeToString(frame)))
        }
    }

    suspend fun sendRecall(conversationId: String, msgId: String): Boolean {
        val session = activeSession ?: return false
        val frame = WsFrameDto(
            type = "RECALL_MESSAGE",
            payload = buildJsonObject {
                put("conversationId", conversationId)
                put("msgId", msgId)
            }
        )
        return runCatching {
            session.send(Frame.Text(json.encodeToString(frame)))
            true
        }.getOrDefault(false)
    }

    private fun handleIncomingText(text: String) {
        val frame = runCatching { json.decodeFromString<WsFrameDto>(text) }.getOrNull() ?: return
        val payload = frame.payload
        when (frame.type) {
            "CONNECTED" -> _events.tryEmit(WsEvent.Connected)
            "NEW_MESSAGE" -> payload?.let {
                runCatching { json.decodeFromJsonElement<ChatMessageDto>(it) }
                    .getOrNull()?.let { msg -> _events.tryEmit(WsEvent.NewMessage(msg)) }
            }
            "MESSAGE_ACK" -> payload?.let {
                runCatching { json.decodeFromJsonElement<ChatMessageDto>(it) }
                    .getOrNull()?.let { msg -> _events.tryEmit(WsEvent.MessageAck(frame.requestId, msg)) }
            }
            "MESSAGE_RECALLED" -> payload?.jsonObject?.let { obj ->
                val cid = obj["conversationId"]?.jsonPrimitive?.contentOrNull ?: return
                val msgId = obj["msgId"]?.jsonPrimitive?.contentOrNull ?: return
                val seq = obj["seq"]?.jsonPrimitive?.longOrNull ?: 0L
                val recalledBy = obj["recalledByUid"]?.jsonPrimitive?.contentOrNull
                val recalledAt = obj["recalledAt"]?.jsonPrimitive?.longOrNull
                val content = obj["content"]?.jsonPrimitive?.contentOrNull ?: "撤回了一条消息"
                _events.tryEmit(WsEvent.MessageRecalled(cid, msgId, seq, recalledBy, recalledAt, content))
            }
            "READ_RECEIPT" -> payload?.jsonObject?.let { obj ->
                val cid = obj["conversationId"]?.jsonPrimitive?.contentOrNull ?: return
                val reader = obj["readerUid"]?.jsonPrimitive?.contentOrNull ?: return
                val seq = obj["readSeq"]?.jsonPrimitive?.longOrNull ?: 0L
                _events.tryEmit(WsEvent.ReadReceipt(cid, reader, seq))
            }
            "TYPING" -> payload?.let {
                runCatching { json.decodeFromJsonElement<TypingEventDto>(it) }
                    .getOrNull()?.let { evt -> _events.tryEmit(WsEvent.Typing(evt)) }
            }
            "FRIEND_REQUEST" -> payload?.let {
                runCatching { json.decodeFromJsonElement<ContactApplyDto>(it) }
                    .getOrNull()?.let { apply -> _events.tryEmit(WsEvent.FriendRequest(apply)) }
            }
            "FRIEND_ACCEPTED" -> payload?.jsonObject?.let { obj ->
                val cid = obj["conversationId"]?.jsonPrimitive?.contentOrNull ?: return
                val peerUid = obj["peerUid"]?.jsonPrimitive?.contentOrNull ?: return
                _events.tryEmit(WsEvent.FriendAccepted(cid, peerUid))
            }
            "GROUP_UPDATED" -> payload?.jsonObject?.let { obj ->
                val gid = obj["gid"]?.jsonPrimitive?.contentOrNull ?: return
                val cid = obj["conversationId"]?.jsonPrimitive?.contentOrNull ?: "group_$gid"
                val reason = obj["reason"]?.jsonPrimitive?.contentOrNull ?: ""
                _events.tryEmit(WsEvent.GroupUpdated(gid, cid, reason))
            }
            "GROUP_JOIN_REQUEST" -> payload?.let {
                runCatching { json.decodeFromJsonElement<GroupJoinRequestDto>(it) }
                    .getOrNull()?.let { req -> _events.tryEmit(WsEvent.GroupJoinRequest(req)) }
            }
            "GROUP_MEMBER_REMOVED" -> payload?.jsonObject?.let { obj ->
                val gid = obj["gid"]?.jsonPrimitive?.contentOrNull ?: return
                val cid = obj["conversationId"]?.jsonPrimitive?.contentOrNull ?: "group_$gid"
                val uid = obj["uid"]?.jsonPrimitive?.contentOrNull ?: ""
                _events.tryEmit(WsEvent.GroupMemberRemoved(gid, cid, uid))
            }
            "GROUP_DISMISSED" -> payload?.jsonObject?.let { obj ->
                val gid = obj["gid"]?.jsonPrimitive?.contentOrNull ?: return
                val cid = obj["conversationId"]?.jsonPrimitive?.contentOrNull ?: "group_$gid"
                _events.tryEmit(WsEvent.GroupDismissed(gid, cid))
            }
            "ERROR" -> {
                val msg = payload?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull ?: "WebSocket error"
                _events.tryEmit(WsEvent.ErrorFrame(frame.requestId, msg))
            }
        }
    }
}
