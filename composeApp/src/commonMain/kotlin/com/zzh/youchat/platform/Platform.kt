package com.zzh.youchat.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import io.ktor.client.engine.HttpClientEngineFactory

interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
    fun clearPrefix(prefix: String)
}

expect fun createHttpClientEngine(): HttpClientEngineFactory<*>
expect fun createKeyValueStore(): KeyValueStore
expect fun decodeImageBitmap(bytes: ByteArray): ImageBitmap?
expect fun generateClientMsgId(): String
expect fun currentTimeMillis(): Long

@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)
