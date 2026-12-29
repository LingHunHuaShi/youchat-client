package com.zzh.youchat

import com.zzh.youchat.data.local.LocalChatStore
import com.zzh.youchat.data.local.SearchTokenizer
import com.zzh.youchat.data.model.AuthSessionDto
import com.zzh.youchat.data.model.ChatMessageDto
import com.zzh.youchat.data.model.ConversationDto
import com.zzh.youchat.data.model.ForwardItemDto
import com.zzh.youchat.data.model.GroupDetailDto
import com.zzh.youchat.data.model.MessageSendStatus
import com.zzh.youchat.data.model.PushSettingsDto
import com.zzh.youchat.data.model.RegisterPushDeviceRequest
import com.zzh.youchat.data.model.RegisterRequest
import com.zzh.youchat.data.model.SendMessageRequest
import com.zzh.youchat.data.model.WsFrameDto
import com.zzh.youchat.data.model.extractJwtExpirationMillis
import com.zzh.youchat.network.YouChatWebSocketClient
import com.zzh.youchat.platform.KeyValueStore
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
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

private fun encodeBase64UrlNoPad(input: String): String {
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    val bytes = input.encodeToByteArray()
    val sb = StringBuilder()
    var i = 0
    while (i < bytes.size) {
        val b0 = bytes[i].toInt() and 0xFF
        val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else 0
        val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else 0
        val n = (b0 shl 16) or (b1 shl 8) or b2
        sb.append(alphabet[(n shr 18) and 0x3F])
        sb.append(alphabet[(n shr 12) and 0x3F])
        if (i + 1 < bytes.size) sb.append(alphabet[(n shr 6) and 0x3F])
        if (i + 2 < bytes.size) sb.append(alphabet[n and 0x3F])
        i += 3
    }
    return sb.toString()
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

    @Test
    fun searchTokenizerProducesCjkBigramsAndAsciiPrefixes() {
        val indexed = SearchTokenizer.tokenizeForIndex("你好世界 Hello CloudRun")
        assertTrue(indexed.contains("你好"))
        assertTrue(indexed.contains("好世"))
        assertTrue(indexed.contains("世界"))
        assertTrue(indexed.contains("hello"))
        assertTrue(indexed.contains("cloudrun"))

        val cjkQuery = SearchTokenizer.buildFtsQuery("你好世界")
        assertNotNull(cjkQuery)
        assertTrue(cjkQuery.contains("你好"))
        assertTrue(cjkQuery.contains("世界"))

        val enQuery = SearchTokenizer.buildFtsQuery("Cloud")
        assertEquals("cloud*", enQuery)
        assertNull(SearchTokenizer.buildFtsQuery("   "))
    }

    @Test
    fun p2DtosAndWsFramesRoundTripCorrectly() {
        val group = GroupDetailDto(
            gid = "g1",
            conversationId = "group_g1",
            groupName = "研发群",
            joinApprovalRequired = true,
            memberCount = 5,
            myRole = "OWNER"
        )
        val decodedGroup = json.decodeFromString<GroupDetailDto>(json.encodeToString(group))
        assertEquals("研发群", decodedGroup.groupName)
        assertTrue(decodedGroup.joinApprovalRequired)

        val conv = ConversationDto(
            conversationId = "group_g1",
            type = "GROUP",
            groupId = "g1",
            groupName = "研发群",
            pinned = true,
            mentionCount = 2
        )
        assertTrue(conv.isGroup)
        assertEquals("研发群", conv.displayTitle)

        val sendReq = SendMessageRequest(
            clientMsgId = "cm_media_1",
            content = "[图片]",
            msgType = "IMAGE",
            mediaId = "m123",
            replyToMsgId = "msg_0",
            mentionedUids = listOf("u2", "ALL")
        )
        val decodedReq = json.decodeFromString<SendMessageRequest>(json.encodeToString(sendReq))
        assertEquals("m123", decodedReq.mediaId)
        assertEquals(listOf("u2", "ALL"), decodedReq.mentionedUids)

        val fwd = listOf(ForwardItemDto(msgId = "m1", senderUid = "u1", senderName = "Alice", content = "Hi"))
        val decodedFwd = json.decodeFromString<List<ForwardItemDto>>(json.encodeToString(fwd))
        assertEquals("Alice", decodedFwd.first().senderName)

        val wsRaw = """{"type":"MESSAGE_RECALLED","payload":{"conversationId":"c1","msgId":"m9","seq":9,"content":"撤回了一条消息"}}"""
        val frame = json.decodeFromString<WsFrameDto>(wsRaw)
        assertEquals("MESSAGE_RECALLED", frame.type)
        assertNotNull(frame.payload)
    }

    @Test
    fun authSessionExpiryHelpersAndJwtFallbackWorkProperly() {
        val expSec = 1_800_000_000L
        val expMs = expSec * 1000L
        val fakeJwt = "${encodeBase64UrlNoPad("""{"alg":"RS256"}""")}.${encodeBase64UrlNoPad("""{"sub":"u1","exp":$expSec}""")}.sig"

        assertEquals(expMs, extractJwtExpirationMillis(fakeJwt))
        assertNull(extractJwtExpirationMillis("not-a-jwt"))

        // Legacy session persisted without issuedAtMs / expiresAtMs
        val legacy = AuthSessionDto(uid = "u1", token = fakeJwt, refreshToken = "rt1")
        assertEquals(expMs, legacy.resolvedExpiresAtMs())
        assertFalse(legacy.needsProactiveRefresh(expMs - 31 * 60_000L))
        assertTrue(legacy.needsProactiveRefresh(expMs - 29 * 60_000L))
        assertFalse(legacy.isHardExpired(expMs - 60_000L))
        assertTrue(legacy.isHardExpired(expMs - 10_000L))

        // withComputedExpiry with 24h TTL uses 6h proactive lead window
        val now = 1_700_000_000_000L
        val session24h = AuthSessionDto(uid = "u1", token = "opaque", refreshToken = "rt1", expiresIn = 86_400L)
            .withComputedExpiry(now)
        assertEquals(now, session24h.issuedAtMs)
        assertEquals(now + 86_400_000L, session24h.expiresAtMs)
        assertFalse(session24h.needsProactiveRefresh(now + 17 * 3_600_000L))
        assertTrue(session24h.needsProactiveRefresh(now + 18 * 3_600_000L))
        assertTrue(session24h.needsProactiveRefresh(now + 12 * 3_600_000L, customLeadTimeMs = 12 * 3_600_000L))
        assertFalse(session24h.isHardExpired(now + 23 * 3_600_000L))
        assertTrue(session24h.isHardExpired(now + 86_400_000L - 10_000L))
    }

    @Test
    fun deviceIdPersistsAcrossSessionClearAndUserCacheClear() {
        val store = LocalChatStore(InMemoryKvStore())
        val first = store.getOrCreateDeviceId()
        assertTrue(first.isNotBlank())
        store.saveSession(AuthSessionDto(uid = "u1", token = "t1", refreshToken = "r1"))
        store.savePushSettings("u1", PushSettingsDto(enabled = false))

        store.clearSession()
        store.clearUserCache("u1")

        val afterClear = store.getOrCreateDeviceId()
        assertEquals(first, afterClear)

        val otherStore = LocalChatStore(InMemoryKvStore())
        assertNotEquals(first, otherStore.getOrCreateDeviceId())
    }
}
