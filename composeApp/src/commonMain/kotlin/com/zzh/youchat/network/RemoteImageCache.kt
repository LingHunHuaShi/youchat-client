package com.zzh.youchat.network

import androidx.compose.ui.graphics.ImageBitmap
import com.zzh.youchat.platform.decodeImageBitmap

object RemoteImageCache {
    private const val MAX_ENTRIES = 80
    private val cache = LinkedHashMap<String, ImageBitmap>()

    var apiClient: YouChatApiClient? = null

    fun get(url: String): ImageBitmap? = cache[url]

    suspend fun load(url: String): ImageBitmap? {
        if (url.isBlank()) return null
        val client = apiClient ?: return null
        val fullUrl = client.resolveUrl(url)
        cache[fullUrl]?.let { return it }
        return when (val res = client.downloadBytes(fullUrl)) {
            is ApiResult.Success -> {
                val bmp = decodeImageBitmap(res.data)
                if (bmp != null) {
                    if (cache.size >= MAX_ENTRIES) {
                        val firstKey = cache.keys.firstOrNull()
                        if (firstKey != null) cache.remove(firstKey)
                    }
                    cache[fullUrl] = bmp
                }
                bmp
            }
            is ApiResult.Failure -> null
        }
    }

    fun resolveUrl(url: String): String = apiClient?.resolveUrl(url) ?: url

    fun clear() {
        cache.clear()
    }
}
