package com.zzh.youchat.data.local

import com.zzh.youchat.data.model.AuthSessionDto
import com.zzh.youchat.data.model.ChatMessageDto
import com.zzh.youchat.data.model.ContactDto
import com.zzh.youchat.data.model.ConversationDto
import com.zzh.youchat.data.model.PushSettingsDto
import com.zzh.youchat.platform.KeyValueStore
import com.zzh.youchat.platform.generateClientMsgId
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class LocalChatStore(private val kv: KeyValueStore) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    companion object {
        const val DEFAULT_SERVER_URL = "https://youchat-im.cloud.run"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_SESSION = "auth_session"
        private const val KEY_DEVICE_ID = "client_device_id"
        private const val KEY_LAST_PUSH_TOKEN = "last_push_token"
        private const val PREFIX_USER = "user_cache_"
    }

    fun getOrCreateDeviceId(): String {
        val existing = kv.getString(KEY_DEVICE_ID)?.trim()
        if (!existing.isNullOrBlank()) return existing
        val generated = generateClientMsgId()
        kv.putString(KEY_DEVICE_ID, generated)
        return generated
    }

    fun getServerUrl(): String {
        val raw = kv.getString(KEY_SERVER_URL)?.trim()?.trimEnd('/')
        return if (raw.isNullOrBlank()) DEFAULT_SERVER_URL else raw
    }

    fun saveServerUrl(url: String) {
        val normalized = url.trim().trimEnd('/')
        kv.putString(KEY_SERVER_URL, normalized.ifBlank { DEFAULT_SERVER_URL })
    }

    fun getSession(): AuthSessionDto? {
        val raw = kv.getString(KEY_SESSION) ?: return null
        return runCatching { json.decodeFromString<AuthSessionDto>(raw) }.getOrNull()
    }

    fun saveSession(session: AuthSessionDto?) {
        if (session == null) {
            kv.putString(KEY_SESSION, null)
        } else {
            kv.putString(KEY_SESSION, json.encodeToString(session))
        }
    }

    fun loadConversations(uid: String): List<ConversationDto> {
        val raw = kv.getString("${PREFIX_USER}${uid}_conversations") ?: return emptyList()
        return runCatching { json.decodeFromString<List<ConversationDto>>(raw) }.getOrDefault(emptyList())
    }

    fun saveConversations(uid: String, conversations: List<ConversationDto>) {
        kv.putString("${PREFIX_USER}${uid}_conversations", json.encodeToString(conversations))
    }

    fun loadContacts(uid: String): List<ContactDto> {
        val raw = kv.getString("${PREFIX_USER}${uid}_contacts") ?: return emptyList()
        return runCatching { json.decodeFromString<List<ContactDto>>(raw) }.getOrDefault(emptyList())
    }

    fun saveContacts(uid: String, contacts: List<ContactDto>) {
        kv.putString("${PREFIX_USER}${uid}_contacts", json.encodeToString(contacts))
    }

    fun loadMessages(uid: String, conversationId: String): List<ChatMessageDto> {
        val raw = kv.getString("${PREFIX_USER}${uid}_msgs_${conversationId}") ?: return emptyList()
        return runCatching { json.decodeFromString<List<ChatMessageDto>>(raw) }.getOrDefault(emptyList())
    }

    fun saveMessages(uid: String, conversationId: String, messages: List<ChatMessageDto>) {
        val merged = mergeMessages(emptyList(), messages)
        kv.putString("${PREFIX_USER}${uid}_msgs_${conversationId}", json.encodeToString(merged))
    }

    fun getDraft(uid: String, conversationId: String): String {
        return kv.getString("${PREFIX_USER}${uid}_draft_${conversationId}") ?: ""
    }

    fun saveDraft(uid: String, conversationId: String, text: String) {
        kv.putString("${PREFIX_USER}${uid}_draft_${conversationId}", text.ifEmpty { null })
    }

    fun loadPushSettings(uid: String): PushSettingsDto? {
        val raw = kv.getString("${PREFIX_USER}${uid}_push_settings") ?: return null
        return runCatching { json.decodeFromString<PushSettingsDto>(raw) }.getOrNull()
    }

    fun savePushSettings(uid: String, settings: PushSettingsDto) {
        kv.putString("${PREFIX_USER}${uid}_push_settings", json.encodeToString(settings))
    }

    fun getLastPushToken(): Pair<String, String>? {
        val raw = kv.getString(KEY_LAST_PUSH_TOKEN) ?: return null
        val sep = raw.indexOf(':')
        if (sep <= 0 || sep >= raw.lastIndex) return null
        return raw.substring(0, sep) to raw.substring(sep + 1)
    }

    fun saveLastPushToken(provider: String, token: String) {
        val p = provider.trim()
        val t = token.trim()
        if (p.isNotEmpty() && t.isNotEmpty()) {
            kv.putString(KEY_LAST_PUSH_TOKEN, "$p:$t")
        }
    }

    fun clearLastPushToken() {
        kv.putString(KEY_LAST_PUSH_TOKEN, null)
    }

    fun clearSession() {
        kv.putString(KEY_SESSION, null)
    }

    fun clearUserCache(uid: String) {
        kv.clearPrefix("${PREFIX_USER}${uid}_")
    }

    fun mergeMessages(existing: List<ChatMessageDto>, incoming: List<ChatMessageDto>): List<ChatMessageDto> {
        val byKey = LinkedHashMap<String, ChatMessageDto>()
        for (m in existing) {
            val k = messageKey(m)
            byKey[k] = m
        }
        for (m in incoming) {
            val k = messageKey(m)
            byKey[k] = m
        }
        return byKey.values.sortedWith(
            compareBy<ChatMessageDto> { if (it.seq > 0L) 0 else 1 }
                .thenBy { if (it.seq > 0L) it.seq else it.createdAt }
                .thenBy { it.createdAt }
        )
    }

    private fun messageKey(m: ChatMessageDto): String {
        return if (m.clientMsgId.isNotBlank()) "c:${m.senderUid}:${m.clientMsgId}" else "m:${m.msgId}"
    }
}
