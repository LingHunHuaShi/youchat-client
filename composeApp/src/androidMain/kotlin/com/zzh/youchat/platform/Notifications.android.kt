package com.zzh.youchat.platform

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.result.ActivityResultLauncher
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.zzh.youchat.MainActivity
import com.zzh.youchat.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicInteger

object AndroidNotificationManager : PlatformNotificationManager {
    const val CHANNEL_MESSAGES_SOUND = "youchat_messages_sound"
    const val CHANNEL_MESSAGES_SILENT = "youchat_messages_silent"
    const val CHANNEL_FRIEND_REQUESTS = "youchat_friend_requests"

    const val EXTRA_NOTIFICATION_TYPE = "youchat_notification_type"
    const val EXTRA_CONVERSATION_ID = "youchat_conversation_id"
    const val EXTRA_SENDER_UID = "youchat_sender_uid"

    private const val PREF_NAME = "youchat_notifications"
    private const val KEY_PERMISSION_REQUESTED = "post_notifications_requested"

    override val platformName: String = "ANDROID"
    override val pushProviderName: String = "FCM"

    private val _permissionStatus = MutableStateFlow(NotificationPermissionStatus.NOT_DETERMINED)
    override val permissionStatus: StateFlow<NotificationPermissionStatus> = _permissionStatus.asStateFlow()

    private val _pushToken = MutableStateFlow<PushTokenInfo?>(null)
    override val pushToken: StateFlow<PushTokenInfo?> = _pushToken.asStateFlow()

    private val _pendingTapTarget = MutableStateFlow<NotificationTapTarget?>(null)
    override val pendingTapTarget: StateFlow<NotificationTapTarget?> = _pendingTapTarget.asStateFlow()

    private val _isAppForeground = MutableStateFlow(false)
    override val isAppForeground: StateFlow<Boolean> = _isAppForeground.asStateFlow()

    private val _pushAvailabilityNote = MutableStateFlow<String?>(null)
    override val pushAvailabilityNote: StateFlow<String?> = _pushAvailabilityNote.asStateFlow()

    @Volatile
    var activeConversationId: String? = null
        private set

    @Volatile
    var isWsConnected: Boolean = false
        private set

    @Volatile
    var localSoundEnabled: Boolean = true
        private set

    private var activityRef: WeakReference<Activity>? = null
    private var permissionLauncher: ActivityResultLauncher<String>? = null
    private val notifIdCounter = AtomicInteger(1000)

    private fun contextOrNull(): Context? = runCatching { AndroidPlatformContext.requireContext() }.getOrNull()

    fun attachActivity(activity: Activity, launcher: ActivityResultLauncher<String>) {
        activityRef = WeakReference(activity)
        permissionLauncher = launcher
    }

    fun detachActivity(activity: Activity) {
        if (activityRef?.get() === activity) {
            activityRef = null
            permissionLauncher = null
        }
    }

    fun setAppForeground(foreground: Boolean) {
        _isAppForeground.value = foreground
    }

    fun onFcmTokenReceived(token: String) {
        val trimmed = token.trim()
        if (trimmed.isNotEmpty()) {
            _pushAvailabilityNote.value = null
            _pushToken.value = PushTokenInfo(
                platform = "ANDROID",
                provider = "FCM",
                token = trimmed,
                apnsEnvironment = null
            )
        }
    }

    fun onPermissionRequestResult(granted: Boolean) {
        if (granted) {
            _permissionStatus.value = NotificationPermissionStatus.GRANTED
        } else {
            refreshPermissionStatus()
        }
    }

    override fun initialize() {
        createChannelsIfNeeded()
        refreshPermissionStatus()
        refreshPushToken()
    }

    private fun createChannelsIfNeeded() {
        val ctx = contextOrNull() ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val soundChannel = NotificationChannel(
            CHANNEL_MESSAGES_SOUND,
            "聊天消息（提示音）",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "收到新的聊天消息时显示通知并播放提示音"
            enableVibration(true)
            setShowBadge(true)
        }

        val silentChannel = NotificationChannel(
            CHANNEL_MESSAGES_SILENT,
            "聊天消息（静音）",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "收到新的聊天消息时显示横幅通知但不播放提示音"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(true)
        }

        val friendChannel = NotificationChannel(
            CHANNEL_FRIEND_REQUESTS,
            "好友申请与动态",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "收到好友申请或验证通过时提醒"
            enableVibration(true)
            setShowBadge(true)
        }

        nm.createNotificationChannels(listOf(soundChannel, silentChannel, friendChannel))
    }

    override fun refreshPermissionStatus() {
        val ctx = contextOrNull() ?: return
        val enabled = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted && enabled) {
                _permissionStatus.value = NotificationPermissionStatus.GRANTED
            } else {
                val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                val requested = prefs.getBoolean(KEY_PERMISSION_REQUESTED, false)
                _permissionStatus.value = if (requested || !enabled && granted) {
                    NotificationPermissionStatus.DENIED
                } else {
                    NotificationPermissionStatus.NOT_DETERMINED
                }
            }
        } else {
            _permissionStatus.value = if (enabled) {
                NotificationPermissionStatus.GRANTED
            } else {
                NotificationPermissionStatus.DENIED
            }
        }
    }

    override fun requestPermission() {
        val ctx = contextOrNull() ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) {
                    openSystemNotificationSettings()
                }
                refreshPermissionStatus()
                return
            }

            val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val alreadyRequested = prefs.getBoolean(KEY_PERMISSION_REQUESTED, false)
            val activity = activityRef?.get()
            val canShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)

            if (alreadyRequested && !canShowRationale) {
                openSystemNotificationSettings()
                return
            }

            val launcher = permissionLauncher
            if (launcher != null) {
                prefs.edit().putBoolean(KEY_PERMISSION_REQUESTED, true).apply()
                runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            } else {
                openSystemNotificationSettings()
            }
        } else {
            if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) {
                openSystemNotificationSettings()
            } else {
                refreshPermissionStatus()
            }
        }
    }

    override fun openSystemNotificationSettings() {
        val ctx = contextOrNull() ?: return
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${ctx.packageName}")
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(intent) }
    }

    override fun refreshPushToken() {
        val ctx = contextOrNull() ?: return
        val apps = runCatching {
            val existing = FirebaseApp.getApps(ctx)
            if (existing.isEmpty()) {
                FirebaseApp.initializeApp(ctx)?.let { listOf(it) } ?: emptyList()
            } else {
                existing
            }
        }.getOrElse { emptyList() }

        if (apps.isEmpty()) {
            _pushAvailabilityNote.value = "未检测到 Firebase 配置（google-services.json），离线推送暂不可用，应用内实时通知不受影响。"
            return
        }

        runCatching {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val token = task.result?.trim().orEmpty()
                    if (token.isNotEmpty()) {
                        onFcmTokenReceived(token)
                    } else {
                        _pushAvailabilityNote.value = "FCM 返回了空 Token，请稍后重试。"
                    }
                } else {
                    val err = task.exception?.localizedMessage ?: "未知错误"
                    _pushAvailabilityNote.value = "获取 FCM Token 失败：$err"
                }
            }
        }.onFailure { err ->
            _pushAvailabilityNote.value = "初始化 FCM 失败：${err.localizedMessage ?: "未知错误"}"
        }
    }

    fun showRemoteFcmNotification(
        type: String,
        title: String,
        body: String,
        conversationId: String?,
        senderUid: String?,
        sound: Boolean,
        badgeCount: Int
    ) {
        val id = when {
            !conversationId.isNullOrBlank() -> "conv_$conversationId"
            type == "FRIEND_REQUEST" -> "friend_req_${senderUid.orEmpty()}"
            else -> "${type}_${notifIdCounter.incrementAndGet()}"
        }
        showLocalNotification(
            LocalNotificationRequest(
                id = id,
                type = type,
                title = title,
                body = body,
                conversationId = conversationId,
                senderUid = senderUid,
                sound = sound,
                badgeCount = badgeCount
            )
        )
    }

    override fun showLocalNotification(request: LocalNotificationRequest) {
        val ctx = contextOrNull() ?: return
        createChannelsIfNeeded()
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val channelId = when {
            request.type == "FRIEND_REQUEST" -> CHANNEL_FRIEND_REQUESTS
            request.sound -> CHANNEL_MESSAGES_SOUND
            else -> CHANNEL_MESSAGES_SILENT
        }

        val notificationId = if (!request.conversationId.isNullOrBlank()) {
            request.conversationId.hashCode()
        } else {
            request.id.hashCode()
        }

        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_TYPE, request.type)
            if (!request.conversationId.isNullOrBlank()) {
                putExtra(EXTRA_CONVERSATION_ID, request.conversationId)
            }
            if (!request.senderUid.isNullOrBlank()) {
                putExtra(EXTRA_SENDER_UID, request.senderUid)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            ctx,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(ctx, channelId)
            .setSmallIcon(R.drawable.ic_stat_youchat)
            .setContentTitle(request.title.ifBlank { "YouChat" })
            .setContentText(request.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(request.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(
                if (request.type == "FRIEND_REQUEST") {
                    NotificationCompat.CATEGORY_SOCIAL
                } else {
                    NotificationCompat.CATEGORY_MESSAGE
                }
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (request.badgeCount > 0) {
            builder.setNumber(request.badgeCount)
        }
        if (!request.sound) {
            builder.setSilent(true)
        }
        if (!request.conversationId.isNullOrBlank()) {
            builder.setGroup("youchat_conv_${request.conversationId}")
        }

        runCatching {
            NotificationManagerCompat.from(ctx).notify(notificationId, builder.build())
        }
    }

    fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val type = intent.getStringExtra(EXTRA_NOTIFICATION_TYPE)
            ?: intent.getStringExtra("type")
        val conversationId = intent.getStringExtra(EXTRA_CONVERSATION_ID)
            ?: intent.getStringExtra("conversationId")
        val senderUid = intent.getStringExtra(EXTRA_SENDER_UID)
            ?: intent.getStringExtra("senderUid")

        if (type.isNullOrBlank() && conversationId.isNullOrBlank()) return

        intent.removeExtra(EXTRA_NOTIFICATION_TYPE)
        intent.removeExtra(EXTRA_CONVERSATION_ID)
        intent.removeExtra(EXTRA_SENDER_UID)
        intent.removeExtra("type")
        intent.removeExtra("conversationId")
        intent.removeExtra("senderUid")

        val target = when {
            type == "FRIEND_REQUEST" -> NotificationTapTarget.FriendRequests
            !conversationId.isNullOrBlank() -> NotificationTapTarget.Conversation(conversationId, senderUid)
            else -> null
        }
        if (target != null) {
            _pendingTapTarget.value = target
        }
    }

    override fun cancelConversationNotifications(conversationId: String) {
        val ctx = contextOrNull() ?: return
        runCatching {
            NotificationManagerCompat.from(ctx).cancel(conversationId.hashCode())
        }
    }

    override fun cancelAllNotifications() {
        val ctx = contextOrNull() ?: return
        runCatching {
            NotificationManagerCompat.from(ctx).cancelAll()
        }
    }

    override fun updateAppBadge(count: Int) {
        // Android launchers derive badges from active notifications automatically.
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

actual fun getPlatformNotificationManager(): PlatformNotificationManager = AndroidNotificationManager
