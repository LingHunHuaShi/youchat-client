package com.zzh.youchat.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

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
    val captchaCode: String
)

@Serializable
data class RefreshRequest(
    val refreshToken: String
)

@Serializable
data class LogoutRequest(
    val refreshToken: String? = null
)

@Serializable
data class AuthSessionDto(
    val uid: String = "",
    val token: String = "",
    val refreshToken: String = "",
    val expiresIn: Long = 0L,
    val email: String = "",
    val nickname: String = "",
    val isAdmin: Boolean = false
)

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
    val areaCode: String? = null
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
    val areaCode: String? = null
)

@Serializable
data class ChangePasswordRequest(
    val oldPassword: String,
    val newPassword: String
)

@Serializable
data class ContactDto(
    val uid: String = "",
    val contactId: String = "",
    val status: String = "",
    val conversationId: String = "",
    val user: UserDto? = null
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
    val unreadCount: Int = 0,
    val lastReadSeq: Long = 0L,
    val lastSeq: Long = 0L,
    val lastMessagePreview: String? = null,
    val lastMessageSenderUid: String? = null,
    val lastMessageTime: Long = 0L
)

@Serializable
data class DirectConversationRequest(
    val peerUid: String
)

@Serializable
data class ReadReceiptRequest(
    val readSeq: Long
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
    val localStatus: MessageSendStatus = MessageSendStatus.SENT
)

@Serializable
data class SendMessageRequest(
    val clientMsgId: String,
    val content: String,
    val msgType: String = "TEXT"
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
    val appVersion: String = "1.0.0",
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
