package com.zzh.youchat

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.zzh.youchat.data.local.YouChatLocalRepository
import com.zzh.youchat.data.model.ChatMessageDto
import com.zzh.youchat.data.model.ConversationDto
import com.zzh.youchat.data.model.MessageSendStatus
import com.zzh.youchat.db.YouChatDatabase
import com.zzh.youchat.platform.KeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class TestKvStore : KeyValueStore {
    private val map = mutableMapOf<String, String>()
    override fun getString(key: String): String? = map[key]
    override fun putString(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
    override fun clearPrefix(prefix: String) {
        map.keys.removeAll { it.startsWith(prefix) }
    }
}

class SqlDelightLocalRepositoryTest {

    private fun newRepo(): YouChatLocalRepository {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        YouChatDatabase.Schema.create(driver)
        return YouChatLocalRepository(TestKvStore(), YouChatDatabase(driver))
    }

    @Test
    fun keysetPaginationHandles150MessagesWithoutGapsOrDuplicates() {
        val repo = newRepo()
        val uid = "u1"
        val cid = "direct_u1_u2"
        val all = (1L..150L).map { seq ->
            ChatMessageDto(
                msgId = "m_$seq",
                conversationId = cid,
                seq = seq,
                clientMsgId = "cm_$seq",
                senderUid = if (seq % 2L == 0L) "u1" else "u2",
                content = "Message #$seq",
                createdAt = 1000L + seq,
                localStatus = MessageSendStatus.SENT
            )
        }
        repo.upsertMessages(uid, all)
        assertEquals(150L, repo.getMaxSeq(uid, cid))

        val collected = mutableListOf<Long>()
        val page1 = repo.loadLatestPage(uid, cid, limit = 40)
        assertEquals(40, page1.size)
        assertEquals(111L, page1.first().seq)
        assertEquals(150L, page1.last().seq)
        collected.addAll(page1.map { it.seq })

        var before = page1.first().seq
        while (before > 1L) {
            val older = repo.loadOlderPage(uid, cid, beforeSeq = before, limit = 40)
            if (older.isEmpty()) break
            collected.addAll(older.map { it.seq })
            before = older.first().seq
        }

        val sorted = collected.sorted()
        assertEquals((1L..150L).toList(), sorted)
    }

    @Test
    fun fts4SearchSupportsCjkAndEnglishAndExcludesRecalledAndDeleted() {
        val repo = newRepo()
        val uid = "u1"
        repo.saveConversations(
            uid,
            listOf(
                ConversationDto(conversationId = "c1", type = "DIRECT", peerUid = "u2", peerRemark = "产品小王"),
                ConversationDto(conversationId = "group_g1", type = "GROUP", groupId = "g1", groupName = "CloudRun 研发群")
            )
        )
        val m1 = ChatMessageDto(msgId = "m1", conversationId = "c1", seq = 1, clientMsgId = "cm1", senderUid = "u2", content = "明天下午讨论人工智能方案", createdAt = 100)
        val m2 = ChatMessageDto(msgId = "m2", conversationId = "group_g1", seq = 1, clientMsgId = "cm2", senderUid = "u3", content = "Deploy CloudRun backend release", createdAt = 200)
        val m3 = ChatMessageDto(msgId = "m3", conversationId = "c1", seq = 2, clientMsgId = "cm3", senderUid = "u1", content = "这条人工智能消息将被撤回", createdAt = 300)
        val m4 = ChatMessageDto(msgId = "m4", conversationId = "c1", seq = 3, clientMsgId = "cm4", senderUid = "u1", content = "这条人工智能消息本地删除", createdAt = 400)
        repo.upsertMessages(uid, listOf(m1, m2, m3, m4))

        // CJK search before recall/delete
        val cjkBefore = repo.searchMessages(uid, "人工智能")
        assertEquals(3, cjkBefore.size)

        // Recall m3 and delete m4 locally
        repo.markRecalled(uid, "c1", "m3", "你撤回了一条消息", "u1", 350)
        repo.deleteMessageLocal(uid, m4)

        val cjkAfter = repo.searchMessages(uid, "人工智能")
        assertEquals(1, cjkAfter.size)
        assertEquals("m1", cjkAfter.first().message.msgId)
        assertEquals("产品小王", cjkAfter.first().conversationTitle)

        // Re-syncing m4 from server MUST preserve is_deleted_local
        repo.upsertMessages(uid, listOf(m4))
        val page = repo.loadLatestPage(uid, "c1", limit = 10)
        assertFalse(page.any { it.msgId == "m4" })

        // English prefix search globally and scoped to conversation
        val enGlobal = repo.searchMessages(uid, "cloud")
        assertEquals(1, enGlobal.size)
        assertEquals("CloudRun 研发群", enGlobal.first().conversationTitle)
        assertTrue(repo.searchMessages(uid, "cloud", conversationId = "c1").isEmpty())
    }

    @Test
    fun offlineOutboxBackoffAndAckRemovalWorkProperly() {
        val repo = newRepo()
        val uid = "u1"
        repo.enqueueOutbox(uid, "cm_a", "c1", "TEXT", "hello", """{"clientMsgId":"cm_a","content":"hello"}""", nowMs = 1000L)
        repo.enqueueOutbox(uid, "cm_b", "c1", "TEXT", "world", """{"clientMsgId":"cm_b","content":"world"}""", nowMs = 1000L)

        assertEquals(2, repo.listReadyOutbox(uid, nowMs = 1000L).size)

        repo.markOutboxFailed(uid, "cm_a", retryCount = 1, nextRetryAt = 5000L, error = "timeout")
        val readyNow = repo.listReadyOutbox(uid, nowMs = 2000L)
        assertEquals(listOf("cm_b"), readyNow.map { it.clientMsgId })

        val readyLater = repo.listReadyOutbox(uid, nowMs = 5000L)
        assertEquals(2, readyLater.size)

        repo.removeOutbox(uid, "cm_a")
        repo.removeOutbox(uid, "cm_b")
        assertTrue(repo.listAllOutbox(uid).isEmpty())
    }

    @Test
    fun conversationsSortPinnedFirstAndPreserveDrafts() {
        val repo = newRepo()
        val uid = "u1"
        val c1 = ConversationDto(conversationId = "c1", type = "DIRECT", peerUid = "u2", lastMessageTime = 5000L, pinned = false)
        val c2 = ConversationDto(conversationId = "c2", type = "DIRECT", peerUid = "u3", lastMessageTime = 1000L, pinned = true, pinnedAt = 6000L)
        repo.saveConversations(uid, listOf(c1, c2))
        repo.saveDraft(uid, "c1", "草稿内容")

        // Re-saving conversations must preserve draft on c1 and keep c2 pinned first
        repo.saveConversations(uid, listOf(c1.copy(lastMessageTime = 9000L), c2))
        val loaded = repo.loadConversations(uid)
        assertEquals(listOf("c2", "c1"), loaded.map { it.conversationId })
        assertEquals("草稿内容", repo.getDraft(uid, "c1"))
    }
}
