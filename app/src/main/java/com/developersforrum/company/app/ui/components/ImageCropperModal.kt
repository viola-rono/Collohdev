package com.developersforrum.company.app.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.developersforrum.company.app.media.CropViewportParams
import com.developersforrum.company.app.media.MediaCropKind
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.LocalDevHubColors
import com.example.R
import kotlin.math.max
import kotlin.math.min

@Composable
fun ImageCropperModal(
    bitmap: Bitmap,
    kind: MediaCropKind,
    currentIndex: Int,
    totalCount: Int,
    isProcessing: Boolean,
    onApply: (CropViewportParams) -> Unit,
    onCancel: () -> Unit
) {
    val colors = LocalDevHubColors.current
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }

    var zoom by remember(bitmap) { mutableFloatStateOf(1f) }
    var panX by remember(bitmap) { mutableFloatStateOf(0f) }
    var panY by remember(bitmap) { mutableFloatStateOf(0f) }
    var measuredMaxTransX by remember(bitmap) { mutableFloatStateOf(0f) }
    var measuredMaxTransY by remember(bitmap) { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = { if (!isProcessing) onCancel() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isProcessing,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler(enabled = !isProcessing, onBack = onCancel)

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF09090B)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onCancel,
                        enabled = !isProcessing,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("crop_cancel_icon")
                    ) {
                        Icon(
                            imageVector = LucideIcons.X,
                            contentDescription = stringResource(R.string.profile_crop_cancel),
                            tint = Color.White
                        )
                    }

                    Text(
                        text = if (totalCount > 1) {
                            "${stringResource(R.string.profile_crop_title)} (${currentIndex + 1}/$totalCount)"
                        } else {
                            stringResource(R.string.profile_crop_title)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )

                    Spacer(modifier = Modifier.size(48.dp))
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 540.dp)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val density = LocalDensity.current
                    val availW = with(density) { maxWidth.toPx() }
                    val availH = with(density) { maxHeight.toPx() }

                    val frameW: Float
                    val frameH: Float
                    if (availW / max(1f, availH) > kind.aspectRatio) {
                        frameH = availH * 0.86f
                        frameW = frameH * kind.aspectRatio
                    } else {
                        frameW = availW * 0.94f
                        frameH = frameW / kind.aspectRatio
                    }

                    val frameWidthDp = with(density) { frameW.toDp() }
                    val frameHeightDp = with(density) { frameH.toDp() }

                    val srcW = bitmap.width.toFloat().coerceAtLeast(1f)
                    val srcH = bitmap.height.toFloat().coerceAtLeast(1f)
                    val baseScale = max(frameW / srcW, frameH / srcH)
                    val dispW = srcW * baseScale * zoom
                    val dispH = srcH * baseScale * zoom
                    val maxTransX = max(0f, (dispW - frameW) / 2f)
                    val maxTransY = max(0f, (dispH - frameH) / 2f)
                    measuredMaxTransX = maxTransX
                    measuredMaxTransY = maxTransY

                    val clampedPanX = panX.coerceIn(-maxTransX, maxTransX)
                    val clampedPanY = panY.coerceIn(-maxTransY, maxTransY)

                    Box(
                        modifier = Modifier
                            .size(frameWidthDp, frameHeightDp)
                            .clip(RoundedCornerShape(if (kind == MediaCropKind.AVATAR) 20.dp else 16.dp))
                            .background(Color(0xFF141418))
                            .pointerInput(bitmap, frameW, frameH) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    val nextZoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                                    val nextDispW = srcW * baseScale * nextZoom
                                    val nextDispH = srcH * baseScale * nextZoom
                                    val nextMaxX = max(0f, (nextDispW - frameW) / 2f)
                                    val nextMaxY = max(0f, (nextDispH - frameH) / 2f)
                                    zoom = nextZoom
                                    panX = (panX + pan.x).coerceIn(-nextMaxX, nextMaxX)
                                    panY = (panY + pan.y).coerceIn(-nextMaxY, nextMaxY)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = stringResource(R.string.profile_crop_title),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = zoom,
                                    scaleY = zoom,
                                    translationX = clampedPanX,
                                    translationY = clampedPanY
                                )
                        )

                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            if (kind == MediaCropKind.AVATAR) {
                                val radius = min(w, h) / 2f
                                val overlayPath = Path().apply {
                                    fillType = PathFillType.EvenOdd
                                    addRect(Rect(0f, 0f, w, h))
                                    addOval(
                                        Rect(
                                            Offset(w / 2f - radius, h / 2f - radius),
                                            Size(radius * 2f, radius * 2f)
                                        )
                                    )
                                }
                                drawPath(overlayPath, color = Color(0x99000000))
                                drawCircle(
                                    color = Color.White,
                                    radius = radius - 1.dp.toPx(),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            } else {
                                drawRect(
                                    color = Color.White.copy(alpha = 0.9f),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                ) {
                    Slider(
                        value = zoom,
                        onValueChange = { next -> zoom = next.coerceIn(1f, 4f) },
                        valueRange = 1f..4f,
                        enabled = !isProcessing,
                        colors = SliderDefaults.colors(
                            thumbColor = colors.accentCrimson,
                            activeTrackColor = colors.accentCrimson,
                            inactiveTrackColor = Color(0xFF27272D)
                        ),
                        modifier = Modifier.testTag("crop_zoom_slider")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            enabled = !isProcessing,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("crop_cancel_button")
                        ) {
                            Text(
                                text = stringResource(R.string.profile_crop_cancel),
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Button(
                            onClick = {
                                val fracX = if (measuredMaxTransX > 0.5f) {
                                    (panX / measuredMaxTransX).coerceIn(-1f, 1f)
                                } else {
                                    0f
                                }
                                val fracY = if (measuredMaxTransY > 0.5f) {
                                    (panY / measuredMaxTransY).coerceIn(-1f, 1f)
                                } else {
                                    0f
                                }
                                onApply(
                                    CropViewportParams(
                                        zoom = zoom,
                                        panXFraction = fracX,
                                        panYFraction = fracY
                                    )
                                )
                            },
                            enabled = !isProcessing,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accentCrimson,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("crop_apply_button")
                        ) {
                            if (isProcessing) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.profile_crop_apply),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
