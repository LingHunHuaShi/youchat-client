package com.zzh.youchat.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.Darwin
import kotlinx.datetime.Clock
import org.jetbrains.skia.Image
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults

private class UserDefaultsKeyValueStore(
    private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults
) : KeyValueStore {
    override fun getString(key: String): String? = defaults.stringForKey(key)

    override fun putString(key: String, value: String?) {
        if (value == null) {
            defaults.removeObjectForKey(key)
        } else {
            defaults.setObject(value, forKey = key)
        }
    }

    override fun clearPrefix(prefix: String) {
        val dict = defaults.dictionaryRepresentation()
        for (k in dict.keys) {
            val ks = k as? String ?: continue
            if (ks.startsWith(prefix)) {
                defaults.removeObjectForKey(ks)
            }
        }
    }
}

actual fun createHttpClientEngine(): HttpClientEngineFactory<*> = Darwin

actual fun createKeyValueStore(): KeyValueStore = UserDefaultsKeyValueStore()

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? {
    return runCatching {
        Image.makeFromEncoded(bytes).toComposeImageBitmap()
    }.getOrNull()
}

actual fun generateClientMsgId(): String = NSUUID().UUIDString

actual fun currentTimeMillis(): Long = Clock.System.now().toEpochMilliseconds()

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit
