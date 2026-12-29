package com.zzh.youchat.platform

import kotlinx.coroutines.flow.StateFlow

enum class NotificationPermissionStatus {
    GRANTED,
    DENIED,
    NOT_DETERMINED
}

data class PushTokenInfo(
    val platform: String,
    val provider: String,
    val token: String,
    val apnsEnvironment: String? = null
)

sealed interface NotificationTapTarget {
    data class Conversation(val conversationId: String, val senderUid: String? = null) : NotificationTapTarget
    data object FriendRequests : NotificationTapTarget
}

data class LocalNotificationRequest(
    val id: String,
    val type: String,
    val title: String,
    val body: String,
    val conversationId: String? = null,
    val senderUid: String? = null,
    val sound: Boolean = true,
    val badgeCount: Int = 0
)

interface PlatformNotificationManager {
    val platformName: String
    val pushProviderName: String
    val permissionStatus: StateFlow<NotificationPermissionStatus>
    val pushToken: StateFlow<PushTokenInfo?>
    val pendingTapTarget: StateFlow<NotificationTapTarget?>
    val isAppForeground: StateFlow<Boolean>
    val pushAvailabilityNote: StateFlow<String?>

    fun initialize()
    fun refreshPermissionStatus()
    fun requestPermission()
    fun openSystemNotificationSettings()
    fun refreshPushToken()
    fun showLocalNotification(request: LocalNotificationRequest)
    fun cancelConversationNotifications(conversationId: String)
    fun cancelAllNotifications()
    fun updateAppBadge(count: Int)
    fun consumePendingTapTarget()
    fun updateActiveConversation(conversationId: String?)
    fun updateWsConnected(connected: Boolean)
    fun updateLocalSoundEnabled(enabled: Boolean)
}

expect fun getPlatformNotificationManager(): PlatformNotificationManager
