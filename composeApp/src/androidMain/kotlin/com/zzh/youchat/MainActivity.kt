package com.zzh.youchat

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.zzh.youchat.platform.AndroidMediaController
import com.zzh.youchat.platform.AndroidNotificationManager
import com.zzh.youchat.platform.AndroidPlatformContext
import com.zzh.youchat.ui.YouChatApp

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        AndroidNotificationManager.onPermissionRequestResult(granted)
    }

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        AndroidMediaController.onImagePicked(uri)
    }

    private val pickVideoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        AndroidMediaController.onVideoPicked(uri)
    }

    private val pickFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        AndroidMediaController.onFilePicked(uri)
    }

    private val recordAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        AndroidMediaController.onMicPermissionResult(granted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidPlatformContext.init(applicationContext)
        AndroidNotificationManager.attachActivity(this, notificationPermissionLauncher)
        AndroidMediaController.attachActivity(
            this,
            pickImageLauncher,
            pickVideoLauncher,
            pickFileLauncher,
            recordAudioPermissionLauncher
        )
        AndroidNotificationManager.initialize()
        AndroidNotificationManager.handleNotificationIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        setContent {
            YouChatApp()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AndroidNotificationManager.handleNotificationIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        AndroidNotificationManager.setAppForeground(true)
    }

    override fun onResume() {
        super.onResume()
        AndroidNotificationManager.refreshPermissionStatus()
    }

    override fun onStop() {
        AndroidNotificationManager.setAppForeground(false)
        AndroidMediaController.stopAudio()
        super.onStop()
    }

    override fun onDestroy() {
        AndroidMediaController.cancelVoiceRecording()
        AndroidMediaController.detachActivity(this)
        AndroidNotificationManager.detachActivity(this)
        super.onDestroy()
    }
}
