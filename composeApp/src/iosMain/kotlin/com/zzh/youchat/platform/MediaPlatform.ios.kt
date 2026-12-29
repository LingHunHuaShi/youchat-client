package com.zzh.youchat.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import platform.Foundation.NSData
import platform.Foundation.dataWithBytes
import platform.posix.memcpy

interface IosNativeMediaHost {
    fun pickImage()
    fun pickVideo()
    fun pickFile()
    fun startVoiceRecording()
    fun stopVoiceRecording()
    fun cancelVoiceRecording()
    fun playAudio(id: String, url: String, headers: Map<String, String>)
    fun stopAudio()
    fun openVideo(url: String, fileName: String)
    fun openFile(data: NSData, fileName: String, mimeType: String)
}

object IosMediaBridge : PlatformMediaController {
    private var host: IosNativeMediaHost? = null

    private var pendingImageCb: ((PickedMedia?) -> Unit)? = null
    private var pendingVideoCb: ((PickedMedia?) -> Unit)? = null
    private var pendingFileCb: ((PickedMedia?) -> Unit)? = null
    private var pendingRecordStartCb: ((Boolean, String?) -> Unit)? = null
    private var pendingRecordStopCb: ((PickedMedia?) -> Unit)? = null
    private var pendingAudioCompleteCb: (() -> Unit)? = null

    private val _isRecordingVoice = MutableStateFlow(false)
    override val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    private val _isPlayingAudioId = MutableStateFlow<String?>(null)
    override val isPlayingAudioId: StateFlow<String?> = _isPlayingAudioId.asStateFlow()

    fun attachHost(nativeHost: IosNativeMediaHost) {
        host = nativeHost
    }

    override fun pickImage(onResult: (PickedMedia?) -> Unit) {
        val h = host ?: run { onResult(null); return }
        pendingImageCb = onResult
        h.pickImage()
    }

    override fun pickVideo(onResult: (PickedMedia?) -> Unit) {
        val h = host ?: run { onResult(null); return }
        pendingVideoCb = onResult
        h.pickVideo()
    }

    override fun pickFile(onResult: (PickedMedia?) -> Unit) {
        val h = host ?: run { onResult(null); return }
        pendingFileCb = onResult
        h.pickFile()
    }

    override fun startVoiceRecording(onResult: (Boolean, String?) -> Unit) {
        val h = host ?: run { onResult(false, "录音模块未初始化"); return }
        pendingRecordStartCb = onResult
        h.startVoiceRecording()
    }

    override fun stopVoiceRecording(onResult: (PickedMedia?) -> Unit) {
        val h = host ?: run { onResult(null); return }
        pendingRecordStopCb = onResult
        h.stopVoiceRecording()
    }

    override fun cancelVoiceRecording() {
        _isRecordingVoice.value = false
        host?.cancelVoiceRecording()
    }

    override fun playAudio(id: String, url: String, headers: Map<String, String>, onComplete: () -> Unit) {
        val h = host ?: run { onComplete(); return }
        pendingAudioCompleteCb = onComplete
        _isPlayingAudioId.value = id
        h.playAudio(id = id, url = url, headers = headers)
    }

    override fun stopAudio() {
        _isPlayingAudioId.value = null
        pendingAudioCompleteCb = null
        host?.stopAudio()
    }

    override fun openVideo(url: String, fileName: String, headers: Map<String, String>) {
        host?.openVideo(url = url, fileName = fileName)
    }

    override fun openFile(bytes: ByteArray, fileName: String, mimeType: String) {
        val data = bytes.toNSData() ?: return
        host?.openFile(data = data, fileName = fileName, mimeType = mimeType)
    }

    // Callbacks invoked from Swift AppDelegate
    fun onImagePicked(data: NSData?, fileName: String, mimeType: String, width: Int, height: Int) {
        val cb = pendingImageCb.also { pendingImageCb = null } ?: return
        val bytes = data?.toByteArray() ?: run { cb(null); return }
        cb(
            PickedMedia(
                fileName = fileName,
                mimeType = mimeType,
                bytes = bytes,
                width = width.takeIf { it > 0 },
                height = height.takeIf { it > 0 },
                thumbnailBytes = createImageThumbnail(bytes, 360)
            )
        )
    }

    fun onVideoPicked(data: NSData?, fileName: String, mimeType: String, durationMs: Long, thumbData: NSData?) {
        val cb = pendingVideoCb.also { pendingVideoCb = null } ?: return
        val bytes = data?.toByteArray() ?: run { cb(null); return }
        cb(
            PickedMedia(
                fileName = fileName,
                mimeType = mimeType,
                bytes = bytes,
                durationMs = durationMs.takeIf { it > 0L },
                thumbnailBytes = thumbData?.toByteArray()
            )
        )
    }

    fun onFilePicked(data: NSData?, fileName: String, mimeType: String) {
        val cb = pendingFileCb.also { pendingFileCb = null } ?: return
        val bytes = data?.toByteArray() ?: run { cb(null); return }
        cb(PickedMedia(fileName = fileName, mimeType = mimeType, bytes = bytes))
    }

    fun onVoiceRecordingStarted(success: Boolean, errorMessage: String?) {
        _isRecordingVoice.value = success
        val cb = pendingRecordStartCb.also { pendingRecordStartCb = null }
        cb?.invoke(success, errorMessage)
    }

    fun onVoiceRecordingStopped(data: NSData?, fileName: String, durationMs: Long) {
        _isRecordingVoice.value = false
        val cb = pendingRecordStopCb.also { pendingRecordStopCb = null } ?: return
        val bytes = data?.toByteArray() ?: run { cb(null); return }
        cb(
            PickedMedia(
                fileName = fileName,
                mimeType = "audio/mp4",
                bytes = bytes,
                durationMs = durationMs.coerceAtLeast(300L)
            )
        )
    }

    fun onAudioPlaybackFinished() {
        _isPlayingAudioId.value = null
        val cb = pendingAudioCompleteCb.also { pendingAudioCompleteCb = null }
        cb?.invoke()
    }
}

actual fun getPlatformMediaController(): PlatformMediaController = IosMediaBridge

actual fun cropSquareImage(
    bytes: ByteArray,
    normOffsetX: Float,
    normOffsetY: Float,
    zoom: Float,
    outputSize: Int
): ByteArray? {
    return runCatching {
        val src = Image.makeFromEncoded(bytes)
        val minSide = minOf(src.width, src.height).toFloat()
        val safeZoom = zoom.coerceIn(1f, 4f)
        val cropSize = (minSide / safeZoom).coerceIn(1f, minSide)
        val maxShiftX = (src.width - cropSize) / 2f
        val maxShiftY = (src.height - cropSize) / 2f
        val centerX = src.width / 2f - normOffsetX.coerceIn(-1f, 1f) * maxShiftX
        val centerY = src.height / 2f - normOffsetY.coerceIn(-1f, 1f) * maxShiftY
        val left = (centerX - cropSize / 2f).coerceIn(0f, src.width - cropSize)
        val top = (centerY - cropSize / 2f).coerceIn(0f, src.height - cropSize)

        val surface = Surface.makeRasterN32Premul(outputSize, outputSize)
        val canvas = surface.canvas
        canvas.drawImageRect(
            src,
            Rect.makeXYWH(left, top, cropSize, cropSize),
            Rect.makeWH(outputSize.toFloat(), outputSize.toFloat())
        )
        val encoded = surface.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 88)
        encoded?.bytes
    }.getOrNull()
}

actual fun createImageThumbnail(bytes: ByteArray, maxDimension: Int): ByteArray? {
    return runCatching {
        val src = Image.makeFromEncoded(bytes)
        val w = src.width
        val h = src.height
        val (tw, th) = if (w <= maxDimension && h <= maxDimension) {
            w to h
        } else {
            val ratio = maxDimension.toFloat() / maxOf(w, h).toFloat()
            (w * ratio).toInt().coerceAtLeast(1) to (h * ratio).toInt().coerceAtLeast(1)
        }
        val surface = Surface.makeRasterN32Premul(tw, th)
        surface.canvas.drawImageRect(
            src,
            Rect.makeWH(w.toFloat(), h.toFloat()),
            Rect.makeWH(tw.toFloat(), th.toFloat())
        )
        surface.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 78)?.bytes
    }.getOrNull()
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size <= 0) return ByteArray(0)
    val srcPtr = bytes ?: return ByteArray(0)
    val out = ByteArray(size)
    out.usePinned { pinned ->
        memcpy(pinned.addressOf(0), srcPtr, length)
    }
    return out
}

@OptIn(ExperimentalForeignApi::class)
private fun ByteArray.toNSData(): NSData? {
    if (isEmpty()) return NSData()
    return usePinned { pinned ->
        NSData.dataWithBytes(bytes = pinned.addressOf(0), length = size.toULong())
    }
}
