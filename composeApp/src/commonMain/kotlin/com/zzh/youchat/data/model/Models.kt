package com.zzh.youchat.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@Serializable
data class ApiResponse<T>(
    val code: Int = 0,
    val msg: String = "",
    val data: T? = null,
    val timestamp: Long = 0L
)

@Serializable
data class CaptchaDto(
    val captchaImgUuid: String = "",
    val captchaImg: String = ""
)

@Serializable
data class RegisterRequest(
    val email: String,
    val nickName: String,
    val password: String,
    val captchaImgUuid: String,
    val captchaCode: String
)

@Serializable
data class LoginRequest(
    val email: String,
    val password: String,
    val captchaImgUuid: String,
    val captchaCode: String,
    val deviceId: String? = null
)

@Serializable
data class RefreshRequest(
    val refreshToken: String,
    val deviceId: String? = null
)

@Serializable
data class LogoutRequest(
    val refreshToken: String? = null
)

private val jwtPayloadJson = Json { ignoreUnknownKeys = true }

fun extractJwtExpirationMillis(jwt: String): Long? {
    val parts = jwt.split('.')
    if (parts.size < 2) return null
    val bytes = decodeBase64Url(parts[1]) ?: return null
    val text = bytes.decodeToString()
    val expSeconds = runCatching {
        jwtPayloadJson.parseToJsonElement(text)
            .jsonObject["exp"]
            ?.jsonPrimitive
            ?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
    }.getOrNull() ?: return null
    return if (expSeconds > 0L) expSeconds * 1000L else null
}

private fun decodeBase64Url(input: String): ByteArray? {
    val clean = input.trim().trimEnd('=')
    if (clean.isEmpty()) return null
    val out = ArrayList<Byte>((clean.length * 3) / 4)
    var buffer = 0
    var bits = 0
    for (ch in clean) {
        val value = when (ch) {
            in 'A'..'Z' -> ch - 'A'
            in 'a'..'z' -> ch - 'a' + 26
            in '0'..'9' -> ch - '0' + 52
            '-', '+' -> 62
            '_', '/' -> 63
            else -> return null
        }
        buffer = (buffer shl 6) or value
        bits += 6
        if (bits >= 8) {
            bits -= 8
            out.add(((buffer shr bits) and 0xFF).toByte())
        }
    }
    return out.toByteArray()
}

@Serializable
data class AuthSessionDto(
    val uid: String = "",
    val token: String = "",
    val refreshToken: String = "",
    val expiresIn: Long = 0L,
    val email: String = "",
    val nickname: String = "",
    val isAdmin: Boolean = false,
    val issuedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L
) {
    fun withComputedExpiry(nowMs: Long): AuthSessionDto {
        val computedExpiresAt = if (expiresIn > 0L) {
            nowMs + expiresIn * 1000L
        } else {
            extractJwtExpirationMillis(token) ?: 0L
        }
        return copy(issuedAtMs = nowMs, expiresAtMs = computedExpiresAt)
    }

    fun resolvedExpiresAtMs(): Long {
        if (expiresAtMs > 0L) return expiresAtMs
        if (issuedAtMs > 0L && expiresIn > 0L) return issuedAtMs + expiresIn * 1000L
        return extractJwtExpirationMillis(token) ?: 0L
    }

    fun isHardExpired(nowMs: Long, skewMs: Long = 30_000L): Boolean {
        val expMs = resolvedExpiresAtMs()
        return expMs > 0L && nowMs + skewMs >= expMs
    }

    fun needsProactiveRefresh(nowMs: Long, customLeadTimeMs: Long? = null): Boolean {
        val expMs = resolvedExpiresAtMs()
        if (expMs <= 0L) return false
        val defaultLead = if (expiresIn > 0L) {
            val totalMs = expiresIn * 1000L
            minOf(6 * 3_600_000L, maxOf(totalMs / 4L, minOf(5 * 60_000L, totalMs / 2L)))
        } else {
            30 * 60_000L
        }
        val effectiveLead = customLeadTimeMs ?: defaultLead
        return nowMs + effectiveLead >= expMs
    }
}

@Serializable
data class UserDto(
    val uid: String = "",
    val nickName: String? = null,
    val email: String? = null,
    val privacyLevel: String? = null,
    val gender: String? = null,
    val introduction: String? = null,
    val status: String? = null,
    val online: Boolean = false,
    val areaName: String? = null,
    val areaCode: String? = null,
    val avatarUrl: String? = null
) {
    val displayName: String
        get() = nickName?.takeIf { it.isNotBlank() } ?: uid
}

@Serializable
data class UpdateProfileRequest(
    val nickName: String? = null,
    val gender: String? = null,
    val privacyLevel: String? = null,
    val introduction: String? = null,
    val areaName: String? = null,
    val areaCode: String? = null,
    val avatarUrl: String? = null,
    val avatarMediaId: String? = null
)

@Serializable
data class UpdateAvatarRequest(
    val mediaId: String? = null,
    val avatarUrl: String? = null
)

@Serializable
data class ChangePasswordRequest(
    val oldPassword: String,
    val newPassword: String,
    val currentRefreshToken: String? = null
)

@Serializable
data class ContactDto(
    val uid: String = "",
    val contactId: String = "",
    val status: String = "",
    val conversationId: String = "",
    val user: UserDto? = null,
    val remark: String? = null,
    val groupName: String? = null
) {
    val displayName: String
        get() = remark?.takeIf { it.isNotBlank() } ?: user?.displayName ?: contactId
}

@Serializable
data class UpdateContactRequest(
    val remark: String? = null,
    val groupName: String? = null
)

@Serializable
data class ContactApplyDto(
    val applyId: Long = 0L,
    val applicantId: String = "",
    val contactId: String = "",
    val status: String = "NOT_OPERATED",
    val applyInfo: String? = null,
    val applyTime: String? = null,
    val peer: UserDto? = null
)

@Serializable
data class ContactApplyListDto(
    val incoming: List<ContactApplyDto> = emptyList(),
    val outgoing: List<ContactApplyDto> = emptyList()
)

@Serializable
data class ContactApplyRequest(
    val targetUid: String,
    val applyInfo: String = ""
)

@Serializable
data class HandleApplyRequest(
    val action: String // ACCEPT | REJECT | BLOCK
)

@Serializable
data class ConversationDto(
    val conversationId: String = "",
    val type: String = "DIRECT",
    val peerUid: String? = null,
    val peer: UserDto? = null,
    val peerRemark: String? = null,
    val groupId: String? = null,
    val groupName: String? = null,
    val groupAvatarUrl: String? = null,
    val memberCount: Int = 0,
    val dissolved: Boolean = false,
    val unreadCount: Int = 0,
    val lastReadSeq: Long = 0L,
    val peerLastReadSeq: Long = 0L,
    val lastSeq: Long = 0L,
    val lastMessagePreview: String? = null,
    val lastMessageSenderUid: String? = null,
    val lastMessageTime: Long = 0L,
    val pinned: Boolean = false,
    val pinnedAt: Long = 0L,
    val mentionCount: Int = 0
) {
    val isGroup: Boolean get() = type.equals("GROUP", ignoreCase = true)
    val displayTitle: String
        get() = if (isGroup) {
            groupName?.takeIf { it.isNotBlank() } ?: groupId ?: "群聊"
        } else {
            peerRemark?.takeIf { it.isNotBlank() } ?: peer?.displayName ?: peerUid ?: "会话"
        }
    val displayAvatarUrl: String?
        get() = if (isGroup) groupAvatarUrl else peer?.avatarUrl
}

@Serializable
data class DirectConversationRequest(
    val peerUid: String
)

@Serializable
data class ReadReceiptRequest(
    val readSeq: Long
)

@Serializable
data class PinConversationRequest(
    val pinned: Boolean
)

@Serializable
enum class MessageSendStatus {
    SENDING,
    SENT,
    FAILED
}

@Serializable
data class ChatMessageDto(
    val msgId: String = "",
    val conversationId: String = "",
    val seq: Long = 0L,
    val clientMsgId: String = "",
    val senderUid: String = "",
    val receiverUid: String? = null,
    val msgType: String = "TEXT",
    val content: String = "",
    val createdAt: Long = 0L,
    val localStatus: MessageSendStatus = MessageSendStatus.SENT,
    // Rich media metadata
    val mediaId: String? = null,
    val mediaUrl: String? = null,
    val thumbnailUrl: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val fileSize: Long? = null,
    val mediaWidth: Int? = null,
    val mediaHeight: Int? = null,
    val mediaDurationMs: Long? = null,
    // Reply quote metadata
    val replyToMsgId: String? = null,
    val replyToSeq: Long? = null,
    val replyToSenderUid: String? = null,
    val replyToSenderName: String? = null,
    val replyToPreview: String? = null,
    // Mentions
    val mentionedUids: List<String>? = null,
    // Recall metadata
    val recalled: Boolean = false,
    val recalledAt: Long? = null,
    val recalledByUid: String? = null,
    // Forward metadata
    val forwardTitle: String? = null,
    val forwardItemsJson: String? = null
)

@Serializable
data class ForwardItemDto(
    val msgId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val msgType: String = "TEXT",
    val content: String = "",
    val mediaUrl: String? = null,
    val thumbnailUrl: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val fileSize: Long? = null,
    val mediaDurationMs: Long? = null,
    val createdAt: Long = 0L
)

@Serializable
data class SendMessageRequest(
    val clientMsgId: String,
    val content: String = "",
    val msgType: String = "TEXT",
    val mediaId: String? = null,
    val replyToMsgId: String? = null,
    val mentionedUids: List<String>? = null,
    val forwardTitle: String? = null,
    val forwardItemsJson: String? = null
)

@Serializable
data class ForwardMessagesRequest(
    val mode: String, // SINGLE | MERGED
    val sourceConversationId: String,
    val messageIds: List<String>,
    val targetConversationIds: List<String>,
    val title: String? = null
)

@Serializable
data class MessageReadReceiptDto(
    val conversationId: String = "",
    val seq: Long = 0L,
    val readCount: Int = 0,
    val totalRecipients: Int = 0,
    val readMembers: List<UserDto> = emptyList(),
    val unreadMembers: List<UserDto> = emptyList()
)

@Serializable
data class GroupDetailDto(
    val gid: String = "",
    val conversationId: String = "",
    val groupName: String = "",
    val groupNotice: String? = null,
    val ownerUid: String = "",
    val avatarUrl: String? = null,
    val privacyLevel: String? = "LEVEL_1",
    val groupStats: String? = "NORMAL",
    val joinApprovalRequired: Boolean = false,
    val maxMembers: Int = 500,
    val memberCount: Int = 0,
    val myRole: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Serializable
data class GroupMemberDto(
    val gid: String = "",
    val uid: String = "",
    val role: String = "MEMBER",
    val nicknameInGroup: String? = null,
    val invitedByUid: String? = null,
    val joinedAt: Long = 0L,
    val user: UserDto? = null
) {
    val displayName: String
        get() = nicknameInGroup?.takeIf { it.isNotBlank() } ?: user?.displayName ?: uid
}

@Serializable
data class GroupJoinRequestDto(
    val requestId: String = "",
    val gid: String = "",
    val groupName: String = "",
    val groupAvatarUrl: String? = null,
    val applicantUid: String = "",
    val applicant: UserDto? = null,
    val inviterUid: String? = null,
    val inviter: UserDto? = null,
    val requestType: String = "APPLY",
    val reason: String? = null,
    val status: String = "PENDING",
    val operatorUid: String? = null,
    val createdAt: Long = 0L,
    val handledAt: Long = 0L
)

@Serializable
data class CreateGroupRequest(
    val groupName: String,
    val groupNotice: String = "",
    val privacyLevel: String = "LEVEL_1",
    val joinApprovalRequired: Boolean = false,
    val avatarMediaId: String? = null,
    val memberUids: List<String> = emptyList()
)

@Serializable
data class UpdateGroupRequest(
    val groupName: String? = null,
    val groupNotice: String? = null,
    val privacyLevel: String? = null,
    val joinApprovalRequired: Boolean? = null,
    val avatarMediaId: String? = null,
    val avatarUrl: String? = null
)

@Serializable
data class InviteGroupMembersRequest(
    val memberUids: List<String>,
    val reason: String = ""
)

@Serializable
data class JoinGroupRequestBody(
    val reason: String = ""
)

@Serializable
data class HandleGroupRequestBody(
    val action: String // APPROVE | REJECT
)

@Serializable
data class TransferOwnerRequest(
    val newOwnerUid: String
)

@Serializable
data class UpdateMemberRoleRequest(
    val role: String // ADMIN | MEMBER
)

@Serializable
data class UpdateGroupMemberMeRequest(
    val nicknameInGroup: String
)

@Serializable
data class PresignMediaRequest(
    val kind: String,
    val fileName: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long,
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Long? = null,
    val hasThumbnail: Boolean = false
)

@Serializable
data class PresignUploadDto(
    val mediaId: String = "",
    val uploadMethod: String = "PUT",
    val uploadUrl: String = "",
    val uploadHeaders: Map<String, String> = emptyMap(),
    val thumbnailUploadUrl: String? = null,
    val thumbnailUploadHeaders: Map<String, String>? = null,
    val downloadUrl: String = "",
    val thumbnailUrl: String? = null,
    val directToObjectStorage: Boolean = false,
    val expiresAt: Long = 0L
)

@Serializable
data class MediaObjectDto(
    val mediaId: String = "",
    val kind: String = "",
    val fileName: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long = 0L,
    val storageBackend: String = "",
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Long? = null,
    val status: String = "",
    val downloadUrl: String = "",
    val thumbnailUrl: String? = null
)

@Serializable
data class TypingEventDto(
    val conversationId: String = "",
    val uid: String = "",
    val nickName: String = "",
    val typing: Boolean = false,
    val timestamp: Long = 0L
)

@Serializable
data class LocalSearchResult(
    val message: ChatMessageDto,
    val conversationId: String,
    val conversationTitle: String
)

@Serializable
data class OfflineOutboxItem(
    val clientMsgId: String,
    val conversationId: String,
    val msgType: String,
    val content: String,
    val payloadJson: String,
    val status: String,
    val retryCount: Int,
    val nextRetryAt: Long,
    val lastError: String?,
    val createdAt: Long
)

@Serializable
data class WsFrameDto(
    val type: String = "",
    val requestId: String? = null,
    val payload: JsonElement? = null
)

@Serializable
data class PushSettingsDto(
    val enabled: Boolean = true,
    val showPreview: Boolean = true,
    val sound: Boolean = true,
    val friendRequest: Boolean = true,
    val mutedConversationIds: List<String> = emptyList(),
    val updatedAt: Long = 0L,
    val fcmConfigured: Boolean = false,
    val apnsConfigured: Boolean = false,
    val registeredDeviceCount: Int = 0
)

@Serializable
data class UpdatePushSettingsRequest(
    val enabled: Boolean? = null,
    val showPreview: Boolean? = null,
    val sound: Boolean? = null,
    val friendRequest: Boolean? = null,
    val mutedConversationIds: List<String>? = null
)

@Serializable
data class MuteConversationRequest(
    val muted: Boolean
)

@Serializable
data class RegisterPushDeviceRequest(
    val platform: String,
    val provider: String,
    val token: String,
    val apnsEnvironment: String? = null,
    val appVersion: String = "1.1.0",
    val locale: String? = null
)

@Serializable
data class UnregisterPushDeviceRequest(
    val provider: String,
    val token: String
)

@Serializable
data class PushDeviceDto(
    val deviceKey: String = "",
    val platform: String = "",
    val provider: String = "",
    val apnsEnvironment: String? = null,
    val updatedAt: Long = 0L,
    val fcmConfigured: Boolean = false,
    val apnsConfigured: Boolean = false
)

@Serializable
data class PushTestResultDto(
    val deviceCount: Int = 0,
    val sentCount: Int = 0,
    val failedCount: Int = 0,
    val notConfiguredCount: Int = 0,
    val details: List<String> = emptyList()
)
