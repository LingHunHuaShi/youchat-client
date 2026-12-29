package com.zzh.youchat.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface IosNativeNotificationHost {
    fun refreshPermissionStatus()
    fun requestPermission()
    fun openSystemNotificationSettings()
    fun registerForRemoteNotifications()
    fun showLocalNotification(
        notificationId: String,
        type: String,
        title: String,
        body: String,
        conversationId: String?,
        senderUid: String?,
        sound: Boolean,
        badgeCount: Int
    )
    fun cancelConversationNotifications(conversationId: String)
    fun cancelAllNotifications()
    fun updateAppBadge(count: Int)
}

object IosNotificationManager : PlatformNotificationManager {
    override val platformName: String = "IOS"
    override val pushProviderName: String = "APNS"

    private val _permissionStatus = MutableStateFlow(NotificationPermissionStatus.NOT_DETERMINED)
    override val permissionStatus: StateFlow<NotificationPermissionStatus> = _permissionStatus.asStateFlow()

    private val _pushToken = MutableStateFlow<PushTokenInfo?>(null)
    override val pushToken: StateFlow<PushTokenInfo?> = _pushToken.asStateFlow()

    private val _pendingTapTarget = MutableStateFlow<NotificationTapTarget?>(null)
    override val pendingTapTarget: StateFlow<NotificationTapTarget?> = _pendingTapTarget.asStateFlow()

    private val _isAppForeground = MutableStateFlow(true)
    override val isAppForeground: StateFlow<Boolean> = _isAppForeground.asStateFlow()

    private val _pushAvailabilityNote = MutableStateFlow<String?>(null)
    override val pushAvailabilityNote: StateFlow<String?> = _pushAvailabilityNote.asStateFlow()

    private var host: IosNativeNotificationHost? = null
    private var initialized: Boolean = false
    private var activeConversationId: String? = null
    private var isWsConnected: Boolean = false
    private var localSoundEnabled: Boolean = true

    internal fun attachHost(nativeHost: IosNativeNotificationHost) {
        host = nativeHost
        nativeHost.refreshPermissionStatus()
        if (initialized) {
            nativeHost.registerForRemoteNotifications()
        }
    }

    internal fun onPermissionStatusChanged(status: String) {
        _permissionStatus.value = when (status.uppercase()) {
            "GRANTED" -> NotificationPermissionStatus.GRANTED
            "DENIED" -> NotificationPermissionStatus.DENIED
            else -> NotificationPermissionStatus.NOT_DETERMINED
        }
    }

    internal fun onApnsTokenHex(tokenHex: String, isSandbox: Boolean) {
        val cleaned = tokenHex.trim().lowercase()
        if (cleaned.isNotEmpty()) {
            _pushAvailabilityNote.value = null
            _pushToken.value = PushTokenInfo(
                platform = "IOS",
                provider = "APNS",
                token = cleaned,
                apnsEnvironment = if (isSandbox) "sandbox" else "production"
            )
        }
    }

    internal fun onApnsRegistrationFailed(errorMessage: String) {
        _pushAvailabilityNote.value = "APNs 注册失败：$errorMessage（未签名 IPA 或模拟器不支持 APNs 推送）"
    }

    internal fun onNotificationTapped(type: String?, conversationId: String?, senderUid: String?) {
        val target = when {
            type == "FRIEND_REQUEST" -> NotificationTapTarget.FriendRequests
            !conversationId.isNullOrBlank() -> NotificationTapTarget.Conversation(conversationId, senderUid)
            else -> null
        }
        if (target != null) {
            _pendingTapTarget.value = target
        }
    }

    internal fun shouldPresentRemoteInForeground(type: String?, conversationId: String?): Boolean {
        if (type == "TEST") return true
        if (!_isAppForeground.value) return true
        if (!conversationId.isNullOrBlank() && activeConversationId == conversationId) return false
        return !isWsConnected
    }

    internal fun shouldPlaySoundInForeground(): Boolean = localSoundEnabled

    internal fun onForegroundChanged(isForeground: Boolean) {
        _isAppForeground.value = isForeground
    }

    override fun initialize() {
        initialized = true
        host?.refreshPermissionStatus()
        host?.registerForRemoteNotifications()
    }

    override fun refreshPermissionStatus() {
        host?.refreshPermissionStatus()
    }

    override fun requestPermission() {
        host?.requestPermission()
    }

    override fun openSystemNotificationSettings() {
        host?.openSystemNotificationSettings()
    }

    override fun refreshPushToken() {
        host?.registerForRemoteNotifications()
    }

    override fun showLocalNotification(request: LocalNotificationRequest) {
        host?.showLocalNotification(
            notificationId = request.id,
            type = request.type,
            title = request.title,
            body = request.body,
            conversationId = request.conversationId,
            senderUid = request.senderUid,
            sound = request.sound,
            badgeCount = request.badgeCount
        )
    }

    override fun cancelConversationNotifications(conversationId: String) {
        host?.cancelConversationNotifications(conversationId)
    }

    override fun cancelAllNotifications() {
        host?.cancelAllNotifications()
    }

    override fun updateAppBadge(count: Int) {
        host?.updateAppBadge(count.coerceAtLeast(0))
    }

    override fun consumePendingTapTarget() {
        _pendingTapTarget.value = null
    }

    override fun updateActiveConversation(conversationId: String?) {
        activeConversationId = conversationId
    }

    override fun updateWsConnected(connected: Boolean) {
        isWsConnected = connected
    }

    override fun updateLocalSoundEnabled(enabled: Boolean) {
        localSoundEnabled = enabled
    }
}

object IosPushBridge {
    fun attachHost(host: IosNativeNotificationHost) {
        IosNotificationManager.attachHost(host)
    }

    fun onPermissionStatusChanged(status: String) {
        IosNotificationManager.onPermissionStatusChanged(status)
    }

    fun onApnsTokenHex(tokenHex: String, isSandbox: Boolean) {
        IosNotificationManager.onApnsTokenHex(tokenHex, isSandbox)
    }

    fun onApnsRegistrationFailed(errorMessage: String) {
        IosNotificationManager.onApnsRegistrationFailed(errorMessage)
    }

    fun onNotificationTapped(type: String?, conversationId: String?, senderUid: String?) {
        IosNotificationManager.onNotificationTapped(type, conversationId, senderUid)
    }

    fun shouldPresentRemoteInForeground(type: String?, conversationId: String?): Boolean {
        return IosNotificationManager.shouldPresentRemoteInForeground(type, conversationId)
    }

    fun shouldPlaySoundInForeground(): Boolean {
        return IosNotificationManager.shouldPlaySoundInForeground()
    }

    fun onForegroundChanged(isForeground: Boolean) {
        IosNotificationManager.onForegroundChanged(isForeground)
    }
}

actual fun getPlatformNotificationManager(): PlatformNotificationManager = IosNotificationManager
