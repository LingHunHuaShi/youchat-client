package com.zzh.youchat

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.zzh.youchat.platform.AndroidNotificationManager
import com.zzh.youchat.platform.AndroidPlatformContext
import com.zzh.youchat.ui.YouChatApp

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        AndroidNotificationManager.onPermissionRequestResult(granted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidPlatformContext.init(applicationContext)
        AndroidNotificationManager.attachActivity(this, notificationPermissionLauncher)
        AndroidNotificationManager.initialize()
        AndroidNotificationManager.handleNotificationIntent(intent)
        enableEdgeToEdge()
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
        super.onStop()
    }

    override fun onDestroy() {
        AndroidNotificationManager.detachActivity(this)
        super.onDestroy()
    }
}
