package com.zzh.youchat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.zzh.youchat.platform.AndroidPlatformContext
import com.zzh.youchat.ui.YouChatApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidPlatformContext.init(applicationContext)
        enableEdgeToEdge()
        setContent {
            YouChatApp()
        }
    }
}
