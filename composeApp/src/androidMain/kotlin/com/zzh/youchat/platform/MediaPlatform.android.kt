package com.zzh.youchat.platform

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.ref.WeakReference

object AndroidMediaController : PlatformMediaController {
    private var activityRef: WeakReference<ComponentActivity>? = null
    private var imageLauncher: ActivityResultLauncher<String>? = null
    private var videoLauncher: ActivityResultLauncher<String>? = null
    private var fileLauncher: ActivityResultLauncher<Array<String>>? = null
    private var micPermissionLauncher: ActivityResultLauncher<String>? = null

    private var pendingImageCb: ((PickedMedia?) -> Unit)? = null
    private var pendingVideoCb: ((PickedMedia?) -> Unit)? = null
    private var pendingFileCb: ((PickedMedia?) -> Unit)? = null
    private var pendingMicCb: ((Boolean, String?) -> Unit)? = null

    private var recorder: MediaRecorder? = null
    private var currentVoiceFile: File? = null
    private var recordStartMs: Long = 0L
    private var mediaPlayer: MediaPlayer? = null

    private val _isRecordingVoice = MutableStateFlow(false)
    override val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    private val _isPlayingAudioId = MutableStateFlow<String?>(null)
    override val isPlayingAudioId: StateFlow<String?> = _isPlayingAudioId.asStateFlow()

    fun attachActivity(
        activity: ComponentActivity,
        pickImageLauncher: ActivityResultLauncher<String>,
        pickVideoLauncher: ActivityResultLauncher<String>,
        pickFileLauncher: ActivityResultLauncher<Array<String>>,
        recordAudioPermissionLauncher: ActivityResultLauncher<String>
    ) {
        activityRef = WeakReference(activity)
        imageLauncher = pickImageLauncher
        videoLauncher = pickVideoLauncher
        fileLauncher = pickFileLauncher
        micPermissionLauncher = recordAudioPermissionLauncher
    }

    fun detachActivity(activity: ComponentActivity) {
        if (activityRef?.get() === activity) {
            activityRef = null
            imageLauncher = null
            videoLauncher = null
            fileLauncher = null
            micPermissionLauncher = null
        }
    }

    fun onImagePicked(uri: Uri?) {
        val cb = pendingImageCb.also { pendingImageCb = null } ?: return
        if (uri == null) {
            cb(null)
            return
        }
        val media = readUriAsPickedMedia(uri, defaultMime = "image/jpeg", isImage = true, isVideo = false)
        cb(media)
    }

    fun onVideoPicked(uri: Uri?) {
        val cb = pendingVideoCb.also { pendingVideoCb = null } ?: return
        if (uri == null) {
            cb(null)
            return
        }
        val media = readUriAsPickedMedia(uri, defaultMime = "video/mp4", isImage = false, isVideo = true)
        cb(media)
    }

    fun onFilePicked(uri: Uri?) {
        val cb = pendingFileCb.also { pendingFileCb = null } ?: return
        if (uri == null) {
            cb(null)
            return
        }
        val media = readUriAsPickedMedia(uri, defaultMime = "application/octet-stream", isImage = false, isVideo = false)
        cb(media)
    }

    fun onMicPermissionResult(granted: Boolean) {
        val cb = pendingMicCb.also { pendingMicCb = null } ?: return
        if (granted) {
            beginRecordingInternal(cb)
        } else {
            cb(false, "麦克风权限被拒绝")
        }
    }

    override fun pickImage(onResult: (PickedMedia?) -> Unit) {
        val launcher = imageLauncher ?: run { onResult(null); return }
        pendingImageCb = onResult
        runCatching { launcher.launch("image/*") }.onFailure {
            pendingImageCb = null
            onResult(null)
        }
    }

    override fun pickVideo(onResult: (PickedMedia?) -> Unit) {
        val launcher = videoLauncher ?: run { onResult(null); return }
        pendingVideoCb = onResult
        runCatching { launcher.launch("video/*") }.onFailure {
            pendingVideoCb = null
            onResult(null)
        }
    }

    override fun pickFile(onResult: (PickedMedia?) -> Unit) {
        val launcher = fileLauncher ?: run { onResult(null); return }
        pendingFileCb = onResult
        runCatching { launcher.launch(arrayOf("*/*")) }.onFailure {
            pendingFileCb = null
            onResult(null)
        }
    }

    override fun startVoiceRecording(onResult: (Boolean, String?) -> Unit) {
        val ctx = AndroidPlatformContext.requireContext()
        val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            beginRecordingInternal(onResult)
        } else {
            val launcher = micPermissionLauncher ?: run { onResult(false, "无法申请麦克风权限"); return }
            pendingMicCb = onResult
            launcher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    @Suppress("DEPRECATION")
    private fun beginRecordingInternal(onResult: (Boolean, String?) -> Unit) {
        cancelVoiceRecording()
        stopAudio()
        val ctx = AndroidPlatformContext.requireContext()
        val dir = File(ctx.cacheDir, "voice").apply { mkdirs() }
        val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
        runCatching {
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(ctx)
            } else {
                MediaRecorder()
            }
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64_000)
            r.setAudioSamplingRate(22_050)
            r.setOutputFile(file.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            currentVoiceFile = file
            recordStartMs = System.currentTimeMillis()
            _isRecordingVoice.value = true
            onResult(true, null)
        }.onFailure { err ->
            runCatching { file.delete() }
            recorder = null
            currentVoiceFile = null
            _isRecordingVoice.value = false
            onResult(false, err.message ?: "启动录音失败")
        }
    }

    override fun stopVoiceRecording(onResult: (PickedMedia?) -> Unit) {
        val r = recorder
        val file = currentVoiceFile
        recorder = null
        currentVoiceFile = null
        _isRecordingVoice.value = false
        if (r == null || file == null) {
            onResult(null)
            return
        }
        val duration = (System.currentTimeMillis() - recordStartMs).coerceAtLeast(300L)
        runCatching {
            r.stop()
            r.release()
            if (!file.exists() || file.length() == 0L) {
                onResult(null)
                return
            }
            val bytes = file.readBytes()
            file.delete()
            onResult(
                PickedMedia(
                    fileName = file.name,
                    mimeType = "audio/mp4",
                    bytes = bytes,
                    durationMs = duration
                )
            )
        }.onFailure {
            runCatching { r.release() }
            runCatching { file.delete() }
            onResult(null)
        }
    }

    override fun cancelVoiceRecording() {
        val r = recorder
        val file = currentVoiceFile
        recorder = null
        currentVoiceFile = null
        _isRecordingVoice.value = false
        if (r != null) {
            runCatching { r.stop() }
            runCatching { r.release() }
        }
        file?.let { runCatching { it.delete() } }
    }

    override fun playAudio(id: String, url: String, headers: Map<String, String>, onComplete: () -> Unit) {
        stopAudio()
        val ctx = AndroidPlatformContext.requireContext()
        runCatching {
            val mp = MediaPlayer()
            if (headers.isNotEmpty()) {
                mp.setDataSource(ctx, Uri.parse(url), headers)
            } else {
                mp.setDataSource(url)
            }
            mp.setOnPreparedListener {
                _isPlayingAudioId.value = id
                it.start()
            }
            mp.setOnCompletionListener {
                _isPlayingAudioId.value = null
                it.release()
                mediaPlayer = null
                onComplete()
            }
            mp.setOnErrorListener { player, _, _ ->
                _isPlayingAudioId.value = null
                player.release()
                mediaPlayer = null
                onComplete()
                true
            }
            mediaPlayer = mp
            mp.prepareAsync()
        }.onFailure {
            _isPlayingAudioId.value = null
            onComplete()
        }
    }

    override fun stopAudio() {
        mediaPlayer?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        mediaPlayer = null
        _isPlayingAudioId.value = null
    }

    override fun openVideo(url: String, fileName: String, headers: Map<String, String>) {
        val ctx = AndroidPlatformContext.requireContext()
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(url), "video/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
        }
    }

    override fun openFile(bytes: ByteArray, fileName: String, mimeType: String) {
        val ctx = AndroidPlatformContext.requireContext()
        runCatching {
            val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._\\-\\u4e00-\\u9fff]"), "_").ifBlank { "file.bin" }
            val file = File(dir, safeName)
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(Intent.createChooser(intent, "打开文件").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun readUriAsPickedMedia(
        uri: Uri,
        defaultMime: String,
        isImage: Boolean,
        isVideo: Boolean
    ): PickedMedia? {
        val ctx = AndroidPlatformContext.requireContext()
        val resolver = ctx.contentResolver
        return runCatching {
            val mime = resolver.getType(uri) ?: defaultMime
            var name = when {
                isImage -> "image.jpg"
                isVideo -> "video.mp4"
                else -> "file.bin"
            }
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val n = cursor.getString(idx)
                        if (!n.isNullOrBlank()) name = n
                    }
                }
            }
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            var width: Int? = null
            var height: Int? = null
            var durationMs: Long? = null
            var thumbBytes: ByteArray? = null

            if (isImage) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                width = bounds.outWidth.takeIf { it > 0 }
                height = bounds.outHeight.takeIf { it > 0 }
                thumbBytes = createImageThumbnail(bytes, 360)
            } else if (isVideo) {
                runCatching {
                    val mmr = MediaMetadataRetriever()
                    mmr.setDataSource(ctx, uri)
                    durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    width = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                    height = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                    val frame = mmr.getFrameAtTime(0)
                    if (frame != null) {
                        val out = ByteArrayOutputStream()
                        val scaled = scaleBitmap(frame, 360)
                        scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
                        thumbBytes = out.toByteArray()
                        if (scaled !== frame) scaled.recycle()
                        frame.recycle()
                    }
                    mmr.release()
                }
            }
            PickedMedia(
                fileName = name,
                mimeType = mime,
                bytes = bytes,
                width = width,
                height = height,
                durationMs = durationMs,
                thumbnailBytes = thumbBytes
            )
        }.getOrNull()
    }
}

actual fun getPlatformMediaController(): PlatformMediaController = AndroidMediaController

actual fun cropSquareImage(
    bytes: ByteArray,
    normOffsetX: Float,
    normOffsetY: Float,
    zoom: Float,
    outputSize: Int
): ByteArray? {
    return runCatching {
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val minSide = minOf(src.width, src.height)
        val safeZoom = zoom.coerceIn(1f, 4f)
        val cropSize = (minSide / safeZoom).toInt().coerceIn(1, minSide)
        val maxShiftX = (src.width - cropSize) / 2f
        val maxShiftY = (src.height - cropSize) / 2f
        val centerX = src.width / 2f - normOffsetX.coerceIn(-1f, 1f) * maxShiftX
        val centerY = src.height / 2f - normOffsetY.coerceIn(-1f, 1f) * maxShiftY
        val left = (centerX - cropSize / 2f).toInt().coerceIn(0, src.width - cropSize)
        val top = (centerY - cropSize / 2f).toInt().coerceIn(0, src.height - cropSize)

        val dst = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(dst)
        canvas.drawBitmap(src, Rect(left, top, left + cropSize, top + cropSize), Rect(0, 0, outputSize, outputSize), null)
        val out = ByteArrayOutputStream()
        dst.compress(Bitmap.CompressFormat.JPEG, 88, out)
        dst.recycle()
        src.recycle()
        out.toByteArray()
    }.getOrNull()
}

actual fun createImageThumbnail(bytes: ByteArray, maxDimension: Int): ByteArray? {
    return runCatching {
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val scaled = scaleBitmap(src, maxDimension)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
        if (scaled !== src) scaled.recycle()
        src.recycle()
        out.toByteArray()
    }.getOrNull()
}

private fun scaleBitmap(src: Bitmap, maxDimension: Int): Bitmap {
    val w = src.width
    val h = src.height
    if (w <= maxDimension && h <= maxDimension) return src
    val ratio = maxDimension.toFloat() / maxOf(w, h).toFloat()
    val tw = (w * ratio).toInt().coerceAtLeast(1)
    val th = (h * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(src, tw, th, true)
}
