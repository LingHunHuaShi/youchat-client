package com.zzh.youchat.data.local

import com.zzh.youchat.data.model.AuthSessionDto
import com.zzh.youchat.data.model.ChatMessageDto
import com.zzh.youchat.data.model.ContactDto
import com.zzh.youchat.data.model.ConversationDto
import com.zzh.youchat.data.model.GroupDetailDto
import com.zzh.youchat.data.model.LocalSearchResult
import com.zzh.youchat.data.model.MessageSendStatus
import com.zzh.youchat.data.model.OfflineOutboxItem
import com.zzh.youchat.data.model.PushSettingsDto
import com.zzh.youchat.db.YouChatDatabase
import com.zzh.youchat.platform.KeyValueStore
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class YouChatLocalRepository(
    private val kv: KeyValueStore,
    private val db: YouChatDatabase
) {
    private val queries = db.youChatQueries
    private val kvStore = LocalChatStore(kv)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // --- Key-Value preferences (auth, serverUrl, push settings/token) ---
    fun getOrCreateDeviceId(): String = kvStore.getOrCreateDeviceId()
    fun getServerUrl(): String = kvStore.getServerUrl()
    fun saveServerUrl(url: String) = kvStore.saveServerUrl(url)
    fun getSession(): AuthSessionDto? = kvStore.getSession()
    fun saveSession(session: AuthSessionDto?) = kvStore.saveSession(session)
    fun clearSession() = kvStore.clearSession()
    fun loadPushSettings(uid: String): PushSettingsDto? = kvStore.loadPushSettings(uid)
    fun savePushSettings(uid: String, settings: PushSettingsDto) = kvStore.savePushSettings(uid, settings)
    fun getLastPushToken(): Pair<String, String>? = kvStore.getLastPushToken()
    fun saveLastPushToken(provider: String, token: String) = kvStore.saveLastPushToken(provider, token)
    fun clearLastPushToken() = kvStore.clearLastPushToken()

    // --- Conversations ---
    fun saveConversations(uid: String, conversations: List<ConversationDto>) {
        queries.transaction {
            val existingRows = queries.selectConversations(uid).executeAsList()
            val existingIds = existingRows.map { it.conversation_id }.toSet()
            val existingDrafts = existingRows.associate { it.conversation_id to it.draft }
            val incomingIds = conversations.map { it.conversationId }.toSet()
            for (removed in existingIds - incomingIds) {
                queries.deleteConversation(uid, removed)
            }
            for (conv in conversations) {
                queries.upsertConversation(
                    owner_uid = uid,
                    conversation_id = conv.conversationId,
                    type = conv.type,
                    peer_uid = conv.peerUid,
                    group_id = conv.groupId,
                    title = conv.displayTitle,
                    avatar_url = conv.displayAvatarUrl,
                    pinned = if (conv.pinned) 1L else 0L,
                    pinned_at = conv.pinnedAt,
                    unread_count = conv.unreadCount.toLong(),
                    mention_count = conv.mentionCount.toLong(),
                    last_read_seq = conv.lastReadSeq,
                    peer_last_read_seq = conv.peerLastReadSeq,
                    last_seq = conv.lastSeq,
                    last_message_preview = conv.lastMessagePreview.orEmpty(),
                    last_message_time = conv.lastMessageTime,
                    draft = existingDrafts[conv.conversationId].orEmpty(),
                    dissolved = if (conv.dissolved) 1L else 0L,
                    raw_json = json.encodeToString(conv)
                )
            }
        }
    }

    fun loadConversations(uid: String): List<ConversationDto> {
        return queries.selectConversations(uid).executeAsList().mapNotNull { row ->
            runCatching { json.decodeFromString<ConversationDto>(row.raw_json) }.getOrNull()
        }
    }

    fun deleteConversation(uid: String, conversationId: String, clearMessages: Boolean) {
        queries.transaction {
            queries.deleteConversation(uid, conversationId)
            if (clearMessages) {
                queries.deleteMessagesByConversation(uid, conversationId)
                queries.deleteFtsForConversation(uid, conversationId)
            }
        }
    }

    fun getDraft(uid: String, conversationId: String): String {
        return queries.getDraft(uid, conversationId).executeAsOneOrNull()
            ?: kvStore.getDraft(uid, conversationId)
    }

    fun saveDraft(uid: String, conversationId: String, text: String) {
        kvStore.saveDraft(uid, conversationId, text)
        queries.updateDraft(text, uid, conversationId)
    }

    // --- Contacts ---
    fun saveContacts(uid: String, contacts: List<ContactDto>) {
        queries.transaction {
            queries.deleteContactsForUser(uid)
            for (c in contacts) {
                queries.upsertContact(
                    owner_uid = uid,
                    contact_id = c.contactId,
                    remark = c.remark.orEmpty(),
                    group_name = c.groupName.orEmpty(),
                    raw_json = json.encodeToString(c)
                )
            }
        }
    }

    fun loadContacts(uid: String): List<ContactDto> {
        return queries.selectContacts(uid).executeAsList().mapNotNull { row ->
            runCatching { json.decodeFromString<ContactDto>(row.raw_json) }.getOrNull()
        }
    }

    // --- Groups ---
    fun saveGroups(uid: String, groups: List<GroupDetailDto>) {
        queries.transaction {
            queries.deleteGroupsForUser(uid)
            for (g in groups) {
                queries.upsertGroup(
                    owner_uid = uid,
                    gid = g.gid,
                    group_name = g.groupName,
                    avatar_url = g.avatarUrl,
                    raw_json = json.encodeToString(g)
                )
            }
        }
    }

    fun loadGroups(uid: String): List<GroupDetailDto> {
        return queries.selectGroups(uid).executeAsList().mapNotNull { row ->
            runCatching { json.decodeFromString<GroupDetailDto>(row.raw_json) }.getOrNull()
        }
    }

    // --- Messages with keyset pagination, local delete persistence, and FTS4 indexing ---
    fun upsertMessages(uid: String, messages: List<ChatMessageDto>) {
        if (messages.isEmpty()) return
        queries.transaction {
            for (msg in messages) {
                val key = messageKey(msg)
                val existingDeleted = queries.selectMessageDeletedFlag(uid, key).executeAsOneOrNull() ?: 0L
                val searchText = buildSearchText(msg)
                queries.upsertMessage(
                    owner_uid = uid,
                    msg_key = key,
                    msg_id = msg.msgId,
                    conversation_id = msg.conversationId,
                    seq = msg.seq,
                    client_msg_id = msg.clientMsgId,
                    sender_uid = msg.senderUid,
                    msg_type = msg.msgType,
                    content = msg.content,
                    search_text = searchText,
                    created_at = msg.createdAt,
                    local_status = msg.localStatus.name,
                    recalled = if (msg.recalled) 1L else 0L,
                    is_deleted_local = existingDeleted,
                    raw_json = json.encodeToString(msg)
                )
                queries.deleteFtsForMessage(uid, key)
                if (existingDeleted == 0L && !msg.recalled && searchText.isNotBlank()) {
                    val tokens = SearchTokenizer.tokenizeForIndex(searchText)
                    if (tokens.isNotBlank()) {
                        queries.insertFtsForMessage(uid, key, msg.conversationId, tokens)
                    }
                }
            }
        }
    }

    fun loadLatestPage(uid: String, conversationId: String, limit: Int = 40): List<ChatMessageDto> {
        return queries.selectLatestMessagesDesc(uid, conversationId, limit.toLong()).executeAsList()
            .asReversed()
            .mapNotNull { row -> decodeMessageRow(row.raw_json, row.local_status) }
    }

    fun loadOlderPage(uid: String, conversationId: String, beforeSeq: Long, limit: Int = 40): List<ChatMessageDto> {
        if (beforeSeq <= 0L) return emptyList()
        return queries.selectMessagesBeforeDesc(uid, conversationId, beforeSeq, limit.toLong()).executeAsList()
            .asReversed()
            .mapNotNull { row -> decodeMessageRow(row.raw_json, row.local_status) }
    }

    fun getMaxSeq(uid: String, conversationId: String): Long {
        return queries.selectMaxSeq(uid, conversationId).executeAsOne()
    }

    fun markRecalled(uid: String, conversationId: String, msgId: String, content: String, recalledByUid: String?, recalledAt: Long?) {
        queries.transaction {
            val row = queries.findMessageByMsgId(uid, conversationId, msgId).executeAsOneOrNull() ?: return@transaction
            val decoded = runCatching { json.decodeFromString<ChatMessageDto>(row.raw_json) }.getOrNull() ?: return@transaction
            val updated = decoded.copy(
                recalled = true,
                content = content,
                recalledByUid = recalledByUid,
                recalledAt = recalledAt,
                mediaUrl = null,
                thumbnailUrl = null,
                forwardItemsJson = null
            )
            queries.markMessageRecalled(
                content = content,
                raw_json = json.encodeToString(updated),
                owner_uid = uid,
                conversation_id = conversationId,
                msg_id = msgId
            )
            queries.deleteFtsForMessage(uid, row.msg_key)
        }
    }

    fun deleteMessageLocal(uid: String, message: ChatMessageDto) {
        val key = messageKey(message)
        queries.transaction {
            queries.markMessageDeletedLocal(uid, key)
            queries.deleteFtsForMessage(uid, key)
        }
    }

    fun clearConversationMessages(uid: String, conversationId: String) {
        queries.transaction {
            queries.deleteMessagesByConversation(uid, conversationId)
            queries.deleteFtsForConversation(uid, conversationId)
        }
    }

    // --- Full-text search (FTS4 + LIKE fallback) ---
    fun searchMessages(
        uid: String,
        rawQuery: String,
        conversationId: String? = null,
        limit: Int = 50
    ): List<LocalSearchResult> {
        val q = rawQuery.trim()
        if (q.isEmpty()) return emptyList()
        val results = LinkedHashMap<String, LocalSearchResult>()
        val ftsQuery = SearchTokenizer.buildFtsQuery(q)

        if (ftsQuery != null) {
            runCatching {
                if (conversationId != null) {
                    queries.searchFtsInConversation(uid, conversationId, ftsQuery, limit.toLong()).executeAsList().forEach { r ->
                        val dto = decodeMessageRow(r.raw_json, r.local_status) ?: return@forEach
                        results[r.msg_key] = LocalSearchResult(dto, r.conversation_id, r.conv_title)
                    }
                } else {
                    queries.searchFtsGlobal(uid, ftsQuery, limit.toLong()).executeAsList().forEach { r ->
                        val dto = decodeMessageRow(r.raw_json, r.local_status) ?: return@forEach
                        results[r.msg_key] = LocalSearchResult(dto, r.conversation_id, r.conv_title)
                    }
                }
            }
        }

        if (results.size < limit) {
            val remaining = (limit - results.size).toLong()
            if (conversationId != null) {
                queries.searchLikeInConversation(uid, conversationId, q, remaining).executeAsList().forEach { r ->
                    if (!results.containsKey(r.msg_key)) {
                        val dto = decodeMessageRow(r.raw_json, r.local_status) ?: return@forEach
                        results[r.msg_key] = LocalSearchResult(dto, r.conversation_id, r.conv_title)
                    }
                }
            } else {
                queries.searchLikeGlobal(uid, q, remaining).executeAsList().forEach { r ->
                    if (!results.containsKey(r.msg_key)) {
                        val dto = decodeMessageRow(r.raw_json, r.local_status) ?: return@forEach
                        results[r.msg_key] = LocalSearchResult(dto, r.conversation_id, r.conv_title)
                    }
                }
            }
        }

        return results.values.toList()
    }

    // --- Offline Outbox Queue ---
    fun enqueueOutbox(
        uid: String,
        clientMsgId: String,
        conversationId: String,
        msgType: String,
        content: String,
        payloadJson: String,
        nowMs: Long
    ) {
        queries.enqueueOutbox(
            owner_uid = uid,
            client_msg_id = clientMsgId,
            conversation_id = conversationId,
            msg_type = msgType,
            content = content,
            payload_json = payloadJson,
            status = "PENDING",
            retry_count = 0L,
            next_retry_at = nowMs,
            last_error = null,
            created_at = nowMs
        )
    }

    fun listReadyOutbox(uid: String, nowMs: Long, limit: Int = 20): List<OfflineOutboxItem> {
        return queries.selectReadyOutbox(uid, nowMs, limit.toLong()).executeAsList().map { r ->
            OfflineOutboxItem(
                clientMsgId = r.client_msg_id,
                conversationId = r.conversation_id,
                msgType = r.msg_type,
                content = r.content,
                payloadJson = r.payload_json,
                status = r.status,
                retryCount = r.retry_count.toInt(),
                nextRetryAt = r.next_retry_at,
                lastError = r.last_error,
                createdAt = r.created_at
            )
        }
    }

    fun listAllOutbox(uid: String): List<OfflineOutboxItem> {
        return queries.selectAllOutbox(uid).executeAsList().map { r ->
            OfflineOutboxItem(
                clientMsgId = r.client_msg_id,
                conversationId = r.conversation_id,
                msgType = r.msg_type,
                content = r.content,
                payloadJson = r.payload_json,
                status = r.status,
                retryCount = r.retry_count.toInt(),
                nextRetryAt = r.next_retry_at,
                lastError = r.last_error,
                createdAt = r.created_at
            )
        }
    }

    fun markOutboxSending(uid: String, clientMsgId: String, retryCount: Int, nowMs: Long) {
        queries.updateOutboxStatus("SENDING", retryCount.toLong(), nowMs, null, uid, clientMsgId)
    }

    fun markOutboxFailed(uid: String, clientMsgId: String, retryCount: Int, nextRetryAt: Long, error: String?) {
        queries.updateOutboxStatus("FAILED", retryCount.toLong(), nextRetryAt, error, uid, clientMsgId)
    }

    fun removeOutbox(uid: String, clientMsgId: String) {
        queries.deleteOutboxItem(uid, clientMsgId)
    }

    fun clearUserCache(uid: String) {
        kvStore.clearUserCache(uid)
        queries.transaction {
            queries.deleteAllConversationsForUser(uid)
            queries.deleteContactsForUser(uid)
            queries.deleteGroupsForUser(uid)
            queries.deleteMessagesForUser(uid)
            queries.deleteFtsForUser(uid)
            queries.deleteOutboxForUser(uid)
        }
    }

    fun messageKey(m: ChatMessageDto): String {
        return if (m.clientMsgId.isNotBlank()) "c:${m.senderUid}:${m.clientMsgId}" else "m:${m.msgId}"
    }

    private fun buildSearchText(msg: ChatMessageDto): String {
        if (msg.recalled || msg.msgType.equals("SYSTEM", ignoreCase = true)) return ""
        return buildList {
            if (msg.content.isNotBlank()) add(msg.content)
            msg.fileName?.takeIf { it.isNotBlank() }?.let { add(it) }
            msg.forwardTitle?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.joinToString(" ")
    }

    private fun decodeMessageRow(rawJson: String, localStatus: String): ChatMessageDto? {
        val dto = runCatching { json.decodeFromString<ChatMessageDto>(rawJson) }.getOrNull() ?: return null
        val st = runCatching { MessageSendStatus.valueOf(localStatus) }.getOrDefault(dto.localStatus)
        return dto.copy(localStatus = st)
    }
}
