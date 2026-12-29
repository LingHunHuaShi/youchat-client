package com.zzh.youchat.platform

import kotlinx.coroutines.flow.StateFlow

data class PickedMedia(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray,
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Long? = null,
    val thumbnailBytes: ByteArray? = null
)

interface PlatformMediaController {
    val isRecordingVoice: StateFlow<Boolean>
    val isPlayingAudioId: StateFlow<String?>

    fun pickImage(onResult: (PickedMedia?) -> Unit)
    fun pickVideo(onResult: (PickedMedia?) -> Unit)
    fun pickFile(onResult: (PickedMedia?) -> Unit)

    fun startVoiceRecording(onResult: (Boolean, String?) -> Unit)
    fun stopVoiceRecording(onResult: (PickedMedia?) -> Unit)
    fun cancelVoiceRecording()

    fun playAudio(id: String, url: String, headers: Map<String, String> = emptyMap(), onComplete: () -> Unit = {})
    fun stopAudio()

    fun openVideo(url: String, fileName: String, headers: Map<String, String> = emptyMap())
    fun openFile(bytes: ByteArray, fileName: String, mimeType: String)
}

expect fun getPlatformMediaController(): PlatformMediaController

expect fun cropSquareImage(
    bytes: ByteArray,
    normOffsetX: Float,
    normOffsetY: Float,
    zoom: Float,
    outputSize: Int = 512
): ByteArray?

expect fun createImageThumbnail(bytes: ByteArray, maxDimension: Int = 360): ByteArray?
