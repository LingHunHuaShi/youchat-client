package com.zzh.youchat.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.zzh.youchat.platform.cropSquareImage
import com.zzh.youchat.platform.decodeImageBitmap

@Composable
fun AvatarCropDialog(
    imageBytes: ByteArray,
    title: String = "裁剪头像",
    onDismiss: () -> Unit,
    onConfirm: (ByteArray) -> Unit
) {
    val previewBitmap = remember(imageBytes) { decodeImageBitmap(imageBytes) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var cropping by remember { mutableStateOf(false) }
    var cropError by remember { mutableStateOf<String?>(null) }

    val frameSizeDp = 240.dp
    val framePx = with(LocalDensity.current) { frameSizeDp.toPx() }

    // Match cropSquareImage coordinate math: offset in [-framePx/2, framePx/2] scaled with zoom
    val imgW = previewBitmap?.width?.toFloat() ?: 1f
    val imgH = previewBitmap?.height?.toFloat() ?: 1f
    val minSide = minOf(imgW, imgH).coerceAtLeast(1f)
    val baseScale = framePx / minSide
    val drawW = imgW * baseScale
    val drawH = imgH * baseScale
    val maxPanX = ((drawW * zoom - framePx) / 2f).coerceAtLeast(0f)
    val maxPanY = ((drawH * zoom - framePx) / 2f).coerceAtLeast(0f)

    AlertDialog(
        onDismissRequest = { if (!cropping) onDismiss() },
        title = { Text(title) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (previewBitmap == null) {
                    Text("无法解析所选图片，请重新选择", color = MaterialTheme.colorScheme.error)
                } else {
                    Box(
                        modifier = Modifier
                            .size(frameSizeDp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                            .pointerInput(imgW, imgH) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    val newZoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                                    val newMaxX = ((drawW * newZoom - framePx) / 2f).coerceAtLeast(0f)
                                    val newMaxY = ((drawH * newZoom - framePx) / 2f).coerceAtLeast(0f)
                                    zoom = newZoom
                                    offsetX = (offsetX + pan.x).coerceIn(-newMaxX, newMaxX)
                                    offsetY = (offsetY + pan.y).coerceIn(-newMaxY, newMaxY)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = previewBitmap,
                            contentDescription = "拖动缩放裁剪头像",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(frameSizeDp)
                                .graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = offsetX
                                    translationY = offsetY
                                }
                        )
                        // Circular crop guide overlay
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        ) {
                            drawRect(color = Color.Black.copy(alpha = 0.48f))
                            drawCircle(
                                color = Color.Transparent,
                                radius = size.minDimension / 2f - 4f,
                                center = Offset(size.width / 2f, size.height / 2f),
                                blendMode = BlendMode.Clear
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.85f),
                                radius = size.minDimension / 2f - 4f,
                                center = Offset(size.width / 2f, size.height / 2f),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                            )
                        }
                    }

                    Text(
                        text = "拖动或双指缩放调整裁剪区域",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = zoom,
                        onValueChange = { z ->
                            zoom = z
                            val nx = ((drawW * z - framePx) / 2f).coerceAtLeast(0f)
                            val ny = ((drawH * z - framePx) / 2f).coerceAtLeast(0f)
                            offsetX = offsetX.coerceIn(-nx, nx)
                            offsetY = offsetY.coerceIn(-ny, ny)
                        },
                        valueRange = 1f..4f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (cropError != null) {
                    Text(cropError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = previewBitmap != null && !cropping,
                onClick = {
                    cropping = true
                    cropError = null
                    val normX = if (maxPanX > 0.5f) (offsetX / maxPanX).coerceIn(-1f, 1f) else 0f
                    val normY = if (maxPanY > 0.5f) (offsetY / maxPanY).coerceIn(-1f, 1f) else 0f
                    val cropped = cropSquareImage(
                        bytes = imageBytes,
                        normOffsetX = normX,
                        normOffsetY = normY,
                        zoom = zoom,
                        outputSize = 512
                    )
                    cropping = false
                    if (cropped != null && cropped.isNotEmpty()) {
                        onConfirm(cropped)
                    } else {
                        cropError = "裁剪失败，请重试"
                    }
                }
            ) {
                Text(if (cropping) "处理中..." else "确认使用")
            }
        },
        dismissButton = {
            TextButton(enabled = !cropping, onClick = onDismiss) { Text("取消") }
        }
    )
}
