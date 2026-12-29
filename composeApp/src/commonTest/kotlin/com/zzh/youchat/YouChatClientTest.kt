package com.zzh.youchat

import com.zzh.youchat.data.local.LocalChatStore
import com.zzh.youchat.data.model.ChatMessageDto
import com.zzh.youchat.data.model.MessageSendStatus
import com.zzh.youchat.data.model.PushSettingsDto
import com.zzh.youchat.data.model.RegisterPushDeviceRequest
import com.zzh.youchat.data.model.RegisterRequest
import com.zzh.youchat.network.YouChatWebSocketClient
import com.zzh.youchat.platform.KeyValueStore
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class InMemoryKvStore : KeyValueStore {
    private val map = mutableMapOf<String, String>()
    override fun getString(key: String): String? = map[key]
    override fun putString(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
    override fun clearPrefix(prefix: String) {
        map.keys.removeAll { it.startsWith(prefix) }
    }
}

class YouChatClientTest {

    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @Test
    fun registerRequestUsesCamelCaseNickName() {
        val req = RegisterRequest(
            email = "alice@test.com",
            nickName = "Alice",
            password = "Password123!",
            captchaImgUuid = "u1",
            captchaCode = "ABCDE"
        )
        val encoded = json.encodeToString(req)
        assertTrue(encoded.contains("\"nickName\":\"Alice\""), "Expected nickName field, got: $encoded")
    }

    @Test
    fun wsUrlDerivationHandlesHttpsHttpAndTrailingSlash() {
        assertEquals(
            "wss://youchat-im.cloud.run/api/ws",
            YouChatWebSocketClient.buildWsUrl("https://youchat-im.cloud.run/")
        )
        assertEquals(
            "ws://10.0.2.2:8080/api/ws",
            YouChatWebSocketClient.buildWsUrl("http://10.0.2.2:8080")
        )
    }

    @Test
    fun localChatStoreDeduplicatesAndSortsMessagesBySeq() {
        val store = LocalChatStore(InMemoryKvStore())
        val m1Local = ChatMessageDto(
            msgId = "local_cm1",
            conversationId = "c1",
            seq = 0L,
            clientMsgId = "cm1",
            senderUid = "u1",
            content = "First",
            createdAt = 100L,
            localStatus = MessageSendStatus.SENDING
        )
        val m2 = ChatMessageDto(
            msgId = "s2",
            conversationId = "c1",
            seq = 2L,
            clientMsgId = "cm2",
            senderUid = "u2",
            content = "Second",
            createdAt = 200L
        )
        val m1Ack = ChatMessageDto(
            msgId = "s1",
            conversationId = "c1",
            seq = 1L,
            clientMsgId = "cm1",
            senderUid = "u1",
            content = "First",
            createdAt = 105L,
            localStatus = MessageSendStatus.SENT
        )

        store.saveMessages("u1", "c1", listOf(m2, m1Local))
        val merged = store.mergeMessages(store.loadMessages("u1", "c1"), listOf(m1Ack))
        store.saveMessages("u1", "c1", merged)

        val loaded = store.loadMessages("u1", "c1")
        assertEquals(2, loaded.size)
        assertEquals(1L, loaded[0].seq)
        assertEquals(MessageSendStatus.SENT, loaded[0].localStatus)
        assertEquals(2L, loaded[1].seq)
    }

    @Test
    fun pushDtosSerializeAndLocalStorePersistsPushSettingsAndToken() {
        val req = RegisterPushDeviceRequest(
            platform = "IOS",
            provider = "APNS",
            token = "abcdef0123456789",
            apnsEnvironment = "sandbox"
        )
        val encodedReq = json.encodeToString(req)
        assertTrue(encodedReq.contains("\"provider\":\"APNS\""))
        assertTrue(encodedReq.contains("\"apnsEnvironment\":\"sandbox\""))

        val store = LocalChatStore(InMemoryKvStore())
        val settings = PushSettingsDto(
            enabled = true,
            showPreview = false,
            sound = false,
            friendRequest = true,
            mutedConversationIds = listOf("conv_a", "conv_b"),
            fcmConfigured = true,
            apnsConfigured = false,
            registeredDeviceCount = 2
        )
        store.savePushSettings("u1", settings)
        val loadedSettings = store.loadPushSettings("u1")
        assertEquals(true, loadedSettings?.enabled)
        assertFalse(loadedSettings?.showPreview ?: true)
        assertFalse(loadedSettings?.sound ?: true)
        assertEquals(listOf("conv_a", "conv_b"), loadedSettings?.mutedConversationIds)

        store.saveLastPushToken("FCM", "tok_xyz:123")
        assertEquals("FCM" to "tok_xyz:123", store.getLastPushToken())
        store.clearLastPushToken()
        assertNull(store.getLastPushToken())
    }
}
