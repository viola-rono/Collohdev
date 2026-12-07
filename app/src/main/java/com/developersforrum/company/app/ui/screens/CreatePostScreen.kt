package com.developersforrum.company.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.data.remote.dto.FormattingRunDto
import com.developersforrum.company.app.media.PostMediaHelper
import com.developersforrum.company.app.media.PreparedPostPhoto
import com.developersforrum.company.app.security.UserProfileRecord
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.LocalDevHubColors
import com.developersforrum.company.app.ui.theme.PlusJakartaSansFamily
import com.developersforrum.company.app.ui.viewmodel.CreatePostViewModel
import com.example.R
import java.io.File

@Composable
fun CreatePostScreen(
    viewModel: CreatePostViewModel,
    ownerProfile: UserProfileRecord?,
    onBack: () -> Unit,
    onPostPublished: (offlineQueued: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDevHubColors.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showAudienceSheet by remember { mutableStateOf(false) }
    var showBgGallerySheet by remember { mutableStateOf(false) }
    var showFontsSheet by remember { mutableStateOf(false) }
    var showColorsSheet by remember { mutableStateOf(false) }
    var editingCaptionPhoto by remember { mutableStateOf<PreparedPostPhoto?>(null) }
    var showVideoTrimSheet by remember { mutableStateOf(false) }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(PostMediaHelper.MAX_PHOTOS_PER_POST)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addPhotos(uris)
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.attachVideo(uri)
    }

    val customThumbPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.setCustomVideoThumbnail(uri)
    }

    LaunchedEffect(state.publishedSuccessOffline) {
        val offlineFlag = state.publishedSuccessOffline
        if (offlineFlag != null) {
            viewModel.consumePublishedBanner()
            onPostPublished(offlineFlag)
        }
    }

    BackHandler(onBack = onBack)

    val displayName = ownerProfile?.displayName?.ifBlank { "devuser" } ?: "devuser"
    val avatarPath = ownerProfile?.avatarPath ?: ""
    val hasActiveBg = state.selectedBackgroundId.isNotEmpty()
    val fontFamily = CreatePostCatalog.resolveFontFamily(state.fontId)
    val baseFontWeight = if (state.fontId == "display") FontWeight.Bold else FontWeight.Medium

    val pulseTransition = rememberInfiniteTransition(label = "auto_type_cursor")
    val cursorAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cursor_blink"
    )

    val hasAnyContent = state.textValue.text.isNotBlank() ||
        state.attachedPhotos.isNotEmpty() ||
        state.attachedVideo != null

    val visualTransform = remember(state.formattingRuns) {
        RichFormattingVisualTransformation(state.formattingRuns)
    }

    val previewBackgroundTiles = remember {
        listOf("bg_sunset", "grad_violet", "grad_cobalt", "bg_circuit")
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("create_post_back_btn")
                ) {
                    Icon(
                        imageVector = LucideIcons.ChevronLeft,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = colors.accentCrimson,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(Modifier.width(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.brand_dev),
                        color = colors.brandDevText,
                        fontFamily = PlusJakartaSansFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 23.sp
                    )
                    Text(
                        text = stringResource(R.string.brand_hub),
                        color = colors.brandHubText,
                        fontFamily = PlusJakartaSansFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 23.sp
                    )
                }

                Spacer(Modifier.weight(1f))

                Button(
                    onClick = { viewModel.publishPost() },
                    enabled = hasAnyContent && !state.isPublishing && !state.isPreparingMedia,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentCrimson,
                        contentColor = Color.White,
                        disabledContainerColor = colors.accentCrimson.copy(alpha = 0.45f),
                        disabledContentColor = Color.White.copy(alpha = 0.75f)
                    ),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                    modifier = Modifier
                        .height(42.dp)
                        .testTag("create_post_publish_btn")
                ) {
                    if (state.isPublishing) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.post_publish_btn),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {
                Text(
                    text = stringResource(R.string.post_screen_title),
                    color = colors.textPrimary,
                    fontFamily = PlusJakartaSansFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 27.sp
                )

                Spacer(Modifier.height(14.dp))

                // Author + Audience Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(48.dp)) {
                        if (avatarPath.isNotBlank() && File(avatarPath).exists()) {
                            LocalMediaBitmapImage(
                                filePath = avatarPath,
                                contentDescription = displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .border(1.5.dp, colors.accentCrimson, CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(colors.accentCrimson),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = displayName.firstOrNull()?.uppercase() ?: "D",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 19.sp
                                )
                            }
                        }
                        // Online indicator dot
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(Color(0xFF22C55E))
                                .border(2.dp, colors.background, CircleShape)
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    Text(
                        text = displayName,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.width(6.dp))

                    // Verified badge
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1D9BF0)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = LucideIcons.Check,
                            contentDescription = stringResource(R.string.profile_verified_badge),
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    val audienceLabel = when (state.audience) {
                        "friends" -> stringResource(R.string.post_audience_friends)
                        "subscribers" -> stringResource(R.string.post_audience_subscribers)
                        "nobody" -> stringResource(R.string.post_audience_nobody)
                        else -> stringResource(R.string.post_audience_public)
                    }
                    val audienceIcon = when (state.audience) {
                        "friends" -> LucideIcons.Users
                        "subscribers" -> LucideIcons.Star
                        "nobody" -> LucideIcons.Lock
                        else -> LucideIcons.Globe
                    }

                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { showAudienceSheet = true }
                            .testTag("audience_selector_pill"),
                        color = colors.chipContainer,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = audienceIcon,
                                contentDescription = audienceLabel,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = audienceLabel,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = LucideIcons.ChevronDown,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Main Composer Card matching screenshot
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.cardBackground,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Editor Area (with optional animated background up to 130 chars)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 215.dp)
                                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                        ) {
                            if (hasActiveBg) {
                                PostBackgroundArtwork(
                                    backgroundId = state.selectedBackgroundId,
                                    modifier = Modifier.matchParentSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(Color.Black.copy(alpha = 0.25f))
                                )
                            }

                            val textColor = when {
                                state.activeTextColorHex != null -> Color(android.graphics.Color.parseColor(state.activeTextColorHex))
                                hasActiveBg -> Color.White
                                else -> colors.textPrimary
                            }

                            val placeholderColor = if (hasActiveBg) {
                                Color.White.copy(alpha = 0.85f)
                            } else {
                                colors.textSecondary.copy(alpha = 0.85f)
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 20.dp),
                                contentAlignment = if (hasActiveBg) Alignment.Center else Alignment.TopStart
                            ) {
                                if (state.textValue.text.isEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = if (hasActiveBg) Arrangement.Center else Arrangement.Start,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val promptText = buildAnnotatedString {
                                            append(state.animatedPlaceholder)
                                            withStyle(
                                                SpanStyle(
                                                    color = colors.accentCrimson.copy(alpha = if (state.isAutoTypingPaused) 0.45f else cursorAlpha),
                                                    fontWeight = FontWeight.Light
                                                )
                                            ) {
                                                append(" |")
                                            }
                                        }
                                        Text(
                                            text = promptText,
                                            color = placeholderColor,
                                            fontFamily = fontFamily,
                                            fontSize = state.fontSizeSp.sp,
                                            lineHeight = (state.fontSizeSp + 7).sp,
                                            textAlign = if (hasActiveBg) TextAlign.Center else TextAlign.Start
                                        )
                                    }
                                }

                                BasicTextField(
                                    value = state.textValue,
                                    onValueChange = { viewModel.onTextValueChange(it) },
                                    textStyle = TextStyle(
                                        color = textColor,
                                        fontFamily = fontFamily,
                                        fontWeight = if (state.activeBold) FontWeight.Bold else baseFontWeight,
                                        fontStyle = if (state.activeItalic) FontStyle.Italic else FontStyle.Normal,
                                        textDecoration = if (state.activeUnderline) TextDecoration.Underline else TextDecoration.None,
                                        fontSize = state.fontSizeSp.sp,
                                        lineHeight = (state.fontSizeSp + 7).sp,
                                        textAlign = if (hasActiveBg) TextAlign.Center else TextAlign.Start
                                    ),
                                    cursorBrush = SolidColor(colors.accentCrimson),
                                    visualTransformation = visualTransform,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 165.dp)
                                        .onFocusChanged { viewModel.onEditorFocused(it.isFocused) }
                                        .testTag("create_post_editor_input")
                                )
                            }

                            if (hasActiveBg) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = "${state.textValue.text.length}/${NativeCoreBridge.MAX_BG_POST_CHARS}",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.55f))

                        // Inline Formatting + Background Strip inside Composer Card
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                FormatToolBox(
                                    active = state.activeBold,
                                    onClick = { viewModel.toggleBold() },
                                    testTag = "format_bold_btn"
                                ) {
                                    Text(
                                        text = "B",
                                        color = if (state.activeBold) colors.accentCrimson else colors.textPrimary,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp
                                    )
                                }
                            }
                            item {
                                FormatToolBox(
                                    active = state.activeItalic,
                                    onClick = { viewModel.toggleItalic() },
                                    testTag = "format_italic_btn"
                                ) {
                                    Text(
                                        text = "I",
                                        color = if (state.activeItalic) colors.accentCrimson else colors.textSecondary,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp
                                    )
                                }
                            }
                            item {
                                FormatToolBox(
                                    active = state.activeUnderline,
                                    onClick = { viewModel.toggleUnderline() },
                                    testTag = "format_underline_btn"
                                ) {
                                    Text(
                                        text = "U",
                                        color = if (state.activeUnderline) colors.accentCrimson else colors.textSecondary,
                                        textDecoration = TextDecoration.Underline,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                            item {
                                FormatToolBox(
                                    active = state.fontSizeSp != 18,
                                    onClick = { viewModel.cycleFontSize() },
                                    testTag = "format_size_btn"
                                ) {
                                    Text(
                                        text = "Aa",
                                        color = if (state.fontSizeSp != 18) colors.accentCrimson else colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp
                                    )
                                }
                            }
                            item {
                                FormatToolBox(
                                    active = state.activeTextColorHex != null,
                                    onClick = { showColorsSheet = true },
                                    testTag = "format_color_btn"
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.Palette,
                                        contentDescription = stringResource(R.string.cd_post_color),
                                        tint = state.activeTextColorHex?.let {
                                            Color(android.graphics.Color.parseColor(it))
                                        } ?: colors.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            items(previewBackgroundTiles, key = { it }) { bgId ->
                                val isSel = state.selectedBackgroundId == bgId
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = if (isSel) 2.dp else 1.dp,
                                            color = if (isSel) colors.accentCrimson else colors.cardBorder,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable { viewModel.selectBackground(bgId) }
                                        .testTag("bg_thumb_$bgId")
                                ) {
                                    PostBackgroundArtwork(backgroundId = bgId, modifier = Modifier.fillMaxSize())
                                }
                            }

                            item {
                                FormatToolBox(
                                    active = state.selectedBackgroundId.isNotEmpty() &&
                                        !previewBackgroundTiles.contains(state.selectedBackgroundId),
                                    onClick = { showBgGallerySheet = true },
                                    testTag = "bg_more_btn"
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.MoreHorizontal,
                                        contentDescription = stringResource(R.string.cd_post_more_bgs),
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Background character limit notice
                AnimatedVisibility(visible = state.backgroundLimitNotice) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        color = colors.accentCrimson.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.accentCrimson.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.post_bg_limit_removed),
                                color = colors.accentCrimson,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.clearBackgroundNotice() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = LucideIcons.X,
                                    contentDescription = stringResource(R.string.cd_close_sheet),
                                    tint = colors.accentCrimson,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                // Inline Validation / Rejection Feedback
                if (state.feedbackMessage != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        color = colors.accentCrimson.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = state.feedbackMessage ?: "",
                            color = colors.accentCrimson,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                if (state.isPreparingMedia) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = colors.accentCrimson,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Sanitizing media...",
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }

                // Attached Photos Strip (up to 20 with captions)
                if (state.attachedPhotos.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.attachedPhotos, key = { it.id }) { photo ->
                            Column(
                                modifier = Modifier.width(116.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(116.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                        .clickable { editingCaptionPhoto = photo }
                                ) {
                                    LocalMediaBitmapImage(
                                        filePath = photo.localPath,
                                        contentDescription = photo.caption.ifBlank { stringResource(R.string.post_action_photo) },
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .clickable { viewModel.removePhoto(photo.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = LucideIcons.X,
                                            contentDescription = "Remove photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(6.dp)
                                    ) {
                                        Text(
                                            text = if (photo.caption.isBlank()) "Caption" else photo.caption,
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Attached Video Card (with Trim & Thumbnail picker)
                val video = state.attachedVideo
                if (video != null) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showVideoTrimSheet = true }
                            .testTag("attached_video_card"),
                        color = colors.cardBackground,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val thumbPath = video.customThumbnailPath
                                ?: video.suggestedThumbnailPaths.getOrNull(video.selectedThumbnailIndex)
                            Box(
                                modifier = Modifier
                                    .size(width = 96.dp, height = 64.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.chipContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                if (thumbPath != null) {
                                    LocalMediaBitmapImage(
                                        filePath = thumbPath,
                                        contentDescription = stringResource(R.string.post_action_video),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Icon(
                                    imageVector = LucideIcons.PlayCircle,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${formatVideoTimeMs(video.trimStartMs)} – ${formatVideoTimeMs(video.trimEndMs)}",
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = LucideIcons.Scissors,
                                        contentDescription = null,
                                        tint = colors.accentCrimson,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = stringResource(R.string.post_video_trim_title),
                                        color = colors.accentCrimson,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.removeVideo() }) {
                                Icon(
                                    imageVector = LucideIcons.X,
                                    contentDescription = "Remove video",
                                    tint = colors.textSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Bottom 3 Action Cards: Add Photo | Add Video | Fonts
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BottomActionCard(
                        label = if (state.attachedPhotos.isEmpty()) {
                            stringResource(R.string.post_action_photo)
                        } else {
                            "${state.attachedPhotos.size}/${PostMediaHelper.MAX_PHOTOS_PER_POST}"
                        },
                        onClick = {
                            multiPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        testTag = "action_add_photo_btn",
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = LucideIcons.ImageIcon,
                            contentDescription = stringResource(R.string.post_action_photo),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    BottomActionCard(
                        label = stringResource(R.string.post_action_video),
                        onClick = {
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        testTag = "action_add_video_btn",
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = LucideIcons.PlayCircle,
                            contentDescription = stringResource(R.string.post_action_video),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    BottomActionCard(
                        label = stringResource(R.string.post_action_fonts),
                        onClick = { showFontsSheet = true },
                        testTag = "action_fonts_btn",
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Aa",
                            color = colors.accentCrimson,
                            fontFamily = PlusJakartaSansFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 24.sp
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showAudienceSheet) {
        AudiencePickerSheet(
            selectedAudience = state.audience,
            onSelect = { viewModel.setAudience(it) },
            onDismiss = { showAudienceSheet = false }
        )
    }

    if (showBgGallerySheet) {
        BackgroundGallerySheet(
            selectedBackgroundId = state.selectedBackgroundId,
            onSelectBackground = { viewModel.selectBackground(it) },
            onDismiss = { showBgGallerySheet = false }
        )
    }

    if (showFontsSheet) {
        FontsPickerSheet(
            selectedFontId = state.fontId,
            selectedSizeSp = state.fontSizeSp,
            onSelectFont = { viewModel.setFontStyle(it) },
            onSelectSize = { viewModel.setFontSize(it) },
            onDismiss = { showFontsSheet = false }
        )
    }

    if (showColorsSheet) {
        TextColorPickerSheet(
            selectedColorHex = state.activeTextColorHex,
            onSelectColor = { viewModel.setTextColor(it) },
            onDismiss = { showColorsSheet = false }
        )
    }

    editingCaptionPhoto?.let { photo ->
        PhotoCaptionDialog(
            photo = photo,
            onSaveCaption = { cap -> viewModel.updatePhotoCaption(photo.id, cap) },
            onDismiss = { editingCaptionPhoto = null }
        )
    }

    if (showVideoTrimSheet && state.attachedVideo != null) {
        VideoTrimmerAndThumbSheet(
            video = state.attachedVideo!!,
            onTrimChanged = { s, e -> viewModel.updateVideoTrim(s, e) },
            onSelectSuggestedThumb = { viewModel.selectSuggestedThumbnail(it) },
            onPickCustomThumbnail = {
                customThumbPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onCaptionChanged = { viewModel.updateVideoCaption(it) },
            onDismiss = { showVideoTrimSheet = false }
        )
    }
}

@Composable
private fun FormatToolBox(
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    val colors = LocalDevHubColors.current
    Surface(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = if (active) colors.accentCrimson.copy(alpha = 0.16f) else colors.chipContainer,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) colors.accentCrimson else colors.cardBorder
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun BottomActionCard(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    iconContent: @Composable () -> Unit
) {
    val colors = LocalDevHubColors.current
    Surface(
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = colors.cardBackground,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            iconContent()
            Spacer(Modifier.height(8.dp))
            Text(
                text = label,
                color = colors.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private class RichFormattingVisualTransformation(
    private val runs: List<FormattingRunDto>
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (runs.isEmpty() || text.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val builder = AnnotatedString.Builder(text.text)
        runs.forEach { run ->
            val s = run.start.coerceIn(0, text.length)
            val e = run.end.coerceIn(0, text.length)
            if (e > s) {
                val color = run.colorHex?.let {
                    runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
                } ?: Color.Unspecified
                builder.addStyle(
                    SpanStyle(
                        fontWeight = if (run.bold) FontWeight.Bold else null,
                        fontStyle = if (run.italic) FontStyle.Italic else null,
                        textDecoration = if (run.underline) TextDecoration.Underline else null,
                        color = color
                    ),
                    start = s,
                    end = e
                )
            }
        }
        return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
    }
}
