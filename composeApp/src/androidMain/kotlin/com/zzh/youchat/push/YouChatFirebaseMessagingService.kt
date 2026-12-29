package com.zzh.youchat.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.zzh.youchat.platform.AndroidNotificationManager
import com.zzh.youchat.platform.AndroidPlatformContext

class YouChatFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        AndroidPlatformContext.init(applicationContext)
        AndroidNotificationManager.onFcmTokenReceived(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        AndroidPlatformContext.init(applicationContext)

        val data = message.data
        val type = data["type"]?.takeIf { it.isNotBlank() } ?: "NEW_MESSAGE"
        val conversationId = data["conversationId"]?.takeIf { it.isNotBlank() }
        val senderUid = data["senderUid"]?.takeIf { it.isNotBlank() }
        val title = data["title"]?.takeIf { it.isNotBlank() }
            ?: message.notification?.title?.takeIf { it.isNotBlank() }
            ?: "YouChat"
        val body = data["body"]?.takeIf { it.isNotBlank() }
            ?: message.notification?.body.orEmpty()
        val badge = data["badge"]?.toIntOrNull() ?: 0
        val sound = data["sound"]?.toBooleanStrictOrNull() ?: AndroidNotificationManager.localSoundEnabled

        if (body.isBlank() && type != "TEST") return

        if (type != "TEST") {
            val isForeground = AndroidNotificationManager.isAppForeground.value
            val activeConv = AndroidNotificationManager.activeConversationId
            if (isForeground && (activeConv == conversationId || AndroidNotificationManager.isWsConnected)) {
                return
            }
        }

        AndroidNotificationManager.showRemoteFcmNotification(
            type = type,
            title = title,
            body = body.ifBlank { "收到一条测试推送" },
            conversationId = conversationId,
            senderUid = senderUid,
            sound = sound,
            badgeCount = badge
        )
    }
}
