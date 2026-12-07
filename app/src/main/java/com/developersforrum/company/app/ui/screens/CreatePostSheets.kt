package com.developersforrum.company.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersforrum.company.app.media.PreparedPostPhoto
import com.developersforrum.company.app.media.PreparedPostVideo
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.LocalDevHubColors
import com.example.R
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudiencePickerSheet(
    selectedAudience: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDevHubColors.current
    val options = listOf(
        Triple("public", stringResource(R.string.post_audience_public), LucideIcons.Globe),
        Triple("friends", stringResource(R.string.post_audience_friends), LucideIcons.Users),
        Triple("subscribers", stringResource(R.string.post_audience_subscribers), LucideIcons.Star),
        Triple("nobody", stringResource(R.string.post_audience_nobody), LucideIcons.Lock)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.cardBackground,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            options.forEach { (key, label, icon) ->
                val isSelected = selectedAudience == key
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onSelect(key)
                            onDismiss()
                        }
                        .testTag("audience_option_$key"),
                    color = if (isSelected) colors.accentCrimson.copy(alpha = 0.14f) else colors.chipContainer,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) colors.accentCrimson else colors.cardBorder
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (isSelected) colors.accentCrimson else colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = label,
                            color = colors.textPrimary,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 15.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = LucideIcons.Check,
                                contentDescription = label,
                                tint = colors.accentCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackgroundGallerySheet(
    selectedBackgroundId: String,
    onSelectBackground: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDevHubColors.current
    var activeCategory by remember { mutableStateOf<PostBackgroundCategory?>(null) }
    val filtered = remember(activeCategory) {
        if (activeCategory == null) CreatePostCatalog.backgrounds
        else CreatePostCatalog.backgrounds.filter { it.category == activeCategory }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.cardBackground,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.post_bg_picker_title),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = {
                        onSelectBackground("")
                        onDismiss()
                    },
                    modifier = Modifier.testTag("bg_clear_button")
                ) {
                    Text(stringResource(R.string.post_bg_none), color = colors.accentCrimson, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val cats = listOf(
                    null to "All (15)",
                    PostBackgroundCategory.IMAGE to "Scenes",
                    PostBackgroundCategory.GRADIENT to "Gradients",
                    PostBackgroundCategory.SOLID to "Solids"
                )
                cats.forEach { (cat, label) ->
                    val sel = activeCategory == cat
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { activeCategory = cat },
                        color = if (sel) colors.accentCrimson else colors.chipContainer,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, if (sel) colors.accentCrimson else colors.chipBorder)
                    ) {
                        Text(
                            text = label,
                            color = if (sel) Color.White else colors.chipText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.height(340.dp)
            ) {
                items(filtered, key = { it.id }) { bg ->
                    val isSelected = selectedBackgroundId == bg.id
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelectBackground(bg.id)
                                onDismiss()
                            }
                            .testTag("bg_grid_item_${bg.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.25f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) colors.accentCrimson else colors.cardBorder,
                                    shape = RoundedCornerShape(14.dp)
                                )
                        ) {
                            PostBackgroundArtwork(backgroundId = bg.id, modifier = Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = bg.label,
                            color = if (isSelected) colors.accentCrimson else colors.textSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontsPickerSheet(
    selectedFontId: String,
    selectedSizeSp: Int,
    onSelectFont: (String) -> Unit,
    onSelectSize: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDevHubColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.cardBackground,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.post_fonts_title),
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CreatePostCatalog.fontSizes.forEach { (label, spVal) ->
                    val sel = selectedSizeSp == spVal
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectSize(spVal) }
                            .testTag("font_size_$spVal"),
                        color = if (sel) colors.accentCrimson else colors.chipContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (sel) colors.accentCrimson else colors.chipBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = label,
                                color = if (sel) Color.White else colors.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                            Text(
                                text = "${spVal}sp",
                                color = if (sel) Color.White.copy(alpha = 0.85f) else colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.height(210.dp)
            ) {
                items(CreatePostCatalog.fonts, key = { it.id }) { font ->
                    val sel = selectedFontId == font.id
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectFont(font.id) }
                            .testTag("font_style_${font.id}"),
                        color = if (sel) colors.accentCrimson.copy(alpha = 0.14f) else colors.chipContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(if (sel) 1.6.dp else 1.dp, if (sel) colors.accentCrimson else colors.cardBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Aa",
                                fontFamily = font.fontFamily,
                                fontWeight = if (font.id == "display") FontWeight.ExtraBold else FontWeight.SemiBold,
                                fontSize = 20.sp,
                                color = if (sel) colors.accentCrimson else colors.textPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = font.label,
                                fontFamily = font.fontFamily,
                                fontSize = 13.sp,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextColorPickerSheet(
    selectedColorHex: String?,
    onSelectColor: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDevHubColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.cardBackground,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.post_colors_title),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = {
                    onSelectColor(null)
                    onDismiss()
                }) {
                    Text("Default", color = colors.accentCrimson)
                }
            }
            Spacer(Modifier.height(14.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(CreatePostCatalog.textColors) { _, hex ->
                    val swatch = Color(android.graphics.Color.parseColor(hex))
                    val isSel = selectedColorHex.equals(hex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (isSel) 3.dp else 1.dp,
                                color = if (isSel) colors.accentCrimson else colors.cardBorder,
                                shape = CircleShape
                            )
                            .clickable {
                                onSelectColor(hex)
                                onDismiss()
                            }
                            .testTag("text_color_$hex"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSel) {
                            Icon(
                                imageVector = LucideIcons.Check,
                                contentDescription = hex,
                                tint = if (hex.equals("#FFFFFF", true) || hex.equals("#D4D4D8", true)) Color.Black else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
fun PhotoCaptionDialog(
    photo: PreparedPostPhoto,
    onSaveCaption: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDevHubColors.current
    var captionText by remember(photo.id) { mutableStateOf(photo.caption) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardBackground,
        title = {
            Text(
                text = stringResource(R.string.post_photo_caption_title),
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LocalMediaBitmapImage(
                    filePath = photo.localPath,
                    contentDescription = photo.caption,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                OutlinedTextField(
                    value = captionText,
                    onValueChange = { if (it.length <= 240) captionText = it },
                    placeholder = { Text(stringResource(R.string.post_photo_caption_hint)) },
                    singleLine = false,
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentCrimson,
                        unfocusedBorderColor = colors.cardBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveCaption(captionText)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentCrimson)
            ) {
                Text(stringResource(R.string.profile_save), color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.profile_crop_cancel), color = colors.textSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoTrimmerAndThumbSheet(
    video: PreparedPostVideo,
    onTrimChanged: (Long, Long) -> Unit,
    onSelectSuggestedThumb: (Int) -> Unit,
    onPickCustomThumbnail: () -> Unit,
    onCaptionChanged: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDevHubColors.current
    val totalMs = video.durationMs.coerceAtLeast(1000L).toFloat()
    var sliderRange by remember(video.id, video.trimStartMs, video.trimEndMs) {
        mutableStateOf(video.trimStartMs.toFloat()..video.trimEndMs.toFloat())
    }
    var caption by remember(video.id) { mutableStateOf(video.caption) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.cardBackground,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.post_video_trim_title),
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            val previewPath: String? = video.customThumbnailPath
                ?: video.suggestedThumbnailPaths.getOrNull(video.selectedThumbnailIndex)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.chipContainer),
                contentAlignment = Alignment.Center
            ) {
                LocalMediaBitmapImage(
                    filePath = previewPath,
                    contentDescription = video.caption,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    color = Color.Black.copy(alpha = 0.6f),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = LucideIcons.Play,
                        contentDescription = stringResource(R.string.post_action_video),
                        tint = Color.White,
                        modifier = Modifier
                            .padding(14.dp)
                            .size(26.dp)
                    )
                }
            }

            // Trim Range Slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatVideoTimeMs(sliderRange.start.toLong()),
                        color = colors.accentCrimson,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "${((sliderRange.endInclusive - sliderRange.start) / 1000f).toInt()}s",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = formatVideoTimeMs(sliderRange.endInclusive.toLong()),
                        color = colors.accentCrimson,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                RangeSlider(
                    value = sliderRange,
                    onValueChange = { next ->
                        if (next.endInclusive - next.start >= 500f) {
                            sliderRange = next
                        }
                    },
                    onValueChangeFinished = {
                        onTrimChanged(sliderRange.start.toLong(), sliderRange.endInclusive.toLong())
                    },
                    valueRange = 0f..totalMs,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accentCrimson,
                        activeTrackColor = colors.accentCrimson,
                        inactiveTrackColor = colors.cardBorder
                    ),
                    modifier = Modifier.testTag("video_trim_slider")
                )
            }

            // Suggested Thumbnails + Custom Upload
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.post_video_suggested_thumbs),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp
                )
                OutlinedButton(
                    onClick = onPickCustomThumbnail,
                    border = BorderStroke(1.dp, colors.accentCrimson),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("custom_thumbnail_btn")
                ) {
                    Icon(
                        imageVector = LucideIcons.ImageIcon,
                        contentDescription = null,
                        tint = colors.accentCrimson,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.post_video_upload_thumb),
                        color = colors.accentCrimson,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (video.suggestedThumbnailPaths.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(video.suggestedThumbnailPaths) { idx, path ->
                        val isSel = video.customThumbnailPath == null && video.selectedThumbnailIndex == idx
                        LocalMediaBitmapImage(
                            filePath = path,
                            contentDescription = "Thumbnail ${idx + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 88.dp, height = 56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = if (isSel) 2.5.dp else 1.dp,
                                    color = if (isSel) colors.accentCrimson else colors.cardBorder,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectSuggestedThumb(idx) }
                                .testTag("suggested_thumb_$idx")
                        )
                    }
                }
            }

            OutlinedTextField(
                value = caption,
                onValueChange = {
                    if (it.length <= 240) {
                        caption = it
                        onCaptionChanged(it)
                    }
                },
                placeholder = { Text(stringResource(R.string.post_video_caption_hint)) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentCrimson,
                    unfocusedBorderColor = colors.cardBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentCrimson),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(stringResource(R.string.profile_crop_apply), color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

fun formatVideoTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}
