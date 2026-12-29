package com.zzh.youchat.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zzh.youchat.platform.cropSquareImage
import com.zzh.youchat.platform.decodeImageBitmap
import com.zzh.youchat.ui.theme.YouChatTheme

@Composable
fun AvatarCropDialog(
    imageBytes: ByteArray,
    title: String = "裁剪头像",
    onDismiss: () -> Unit,
    onConfirm: (ByteArray) -> Unit
) {
    val colors = YouChatTheme.colors
    val previewBitmap = remember(imageBytes) { decodeImageBitmap(imageBytes) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var cropping by remember { mutableStateOf(false) }
    var cropError by remember { mutableStateOf<String?>(null) }

    val frameSizeDp = 252.dp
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

    Dialog(
        onDismissRequest = { if (!cropping) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = colors.surface,
            border = BorderStroke(0.6.dp, colors.hairline)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "拖动或双指缩放调整取景区域",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(16.dp))

                if (previewBitmap == null) {
                    Box(
                        modifier = Modifier
                            .size(frameSizeDp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.dangerSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "无法解析所选图片\n请重新选择",
                            color = colors.danger,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(frameSizeDp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0A0D12))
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
                        // Circular crop guide overlay with subtle rule-of-thirds lines
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        ) {
                            val r = size.minDimension / 2f - 8.dp.toPx()
                            val center = Offset(size.width / 2f, size.height / 2f)
                            drawRect(color = Color.Black.copy(alpha = 0.56f))
                            drawCircle(
                                color = Color.Transparent,
                                radius = r,
                                center = center,
                                blendMode = BlendMode.Clear
                            )
                            // Rule of thirds subtly inside crop circle
                            val third = r * 2f / 3f
                            val left = center.x - r
                            val top = center.y - r
                            val guideColor = Color.White.copy(alpha = 0.22f)
                            val strokeW = 0.8.dp.toPx()
                            val inset = r * 0.14f
                            drawLine(guideColor, Offset(left + third, top + inset), Offset(left + third, top + r * 2 - inset), strokeW)
                            drawLine(guideColor, Offset(left + third * 2, top + inset), Offset(left + third * 2, top + r * 2 - inset), strokeW)
                            drawLine(guideColor, Offset(left + inset, top + third), Offset(left + r * 2 - inset, top + third), strokeW)
                            drawLine(guideColor, Offset(left + inset, top + third * 2), Offset(left + r * 2 - inset, top + third * 2), strokeW)

                            drawCircle(
                                color = Color.White.copy(alpha = 0.92f),
                                radius = r,
                                center = center,
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    val zoomLabel = "${((zoom * 10).toInt() / 10.0)}x"
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("缩放", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                        Text(zoomLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = colors.accent)
                    }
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
                        colors = SliderDefaults.colors(
                            thumbColor = colors.accent,
                            activeTrackColor = colors.accent,
                            inactiveTrackColor = colors.surfaceSubtle
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (cropError != null) {
                    Text(
                        text = cropError!!,
                        color = colors.danger,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    YouChatSecondaryButton(
                        text = "取消",
                        enabled = !cropping,
                        onClick = onDismiss,
                        height = 44.dp,
                        modifier = Modifier.weight(1f)
                    )
                    YouChatPrimaryButton(
                        text = "确认使用",
                        loading = cropping,
                        enabled = previewBitmap != null && !cropping,
                        height = 44.dp,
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
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
