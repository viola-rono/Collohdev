package com.developersforrum.company.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.developersforrum.company.app.core.CountryCatalog
import com.developersforrum.company.app.security.UserProfileRecord
import com.developersforrum.company.app.ui.components.EditProfileSheet
import com.developersforrum.company.app.ui.components.ImageCropperModal
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.LocalDevHubColors
import com.developersforrum.company.app.ui.theme.PlusJakartaSansFamily
import com.developersforrum.company.app.ui.viewmodel.ProfileViewModel
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

private enum class OwnerProfileTab(val icon: ImageVector) {
    Posts(LucideIcons.LayoutGrid),
    Reposts(LucideIcons.Repeat2),
    Locked(LucideIcons.Lock),
    Saved(LucideIcons.Bookmark)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerProfileScreen(
    viewModel: ProfileViewModel,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDevHubColors.current
    val context = LocalContext.current

    var activeTab by remember { mutableStateOf(OwnerProfileTab.Posts) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        viewModel.onAvatarSelected(uri)
    }

    val backgroundPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        viewModel.onBackgroundsSelected(uris)
    }

    val profile = state.profile ?: UserProfileRecord(
        displayName = "devuser",
        username = "dev13939313",
        countryIso = "US",
        gender = "prefer_not_to_say",
        dateOfBirth = "",
        phoneE164 = "",
        phoneVerified = false,
        bio = "",
        followersCount = 0,
        followingCount = 0,
        avatarPath = "",
        avatarFingerprint = "",
        backgroundPaths = emptyList(),
        backgroundFingerprints = emptyList()
    )

    val country = remember(profile.countryIso) {
        CountryCatalog.findByIso(profile.countryIso)
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = viewModel::refreshProfile,
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("owner_profile_pull_refresh")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            ) {
                // Header: animated cover banner + overlapping avatar + Edit Profile & Settings buttons
                Box(modifier = Modifier.fillMaxWidth()) {
                    ProfileCoverBanner(
                        backgroundPaths = profile.backgroundPaths,
                        onChangeBackgroundClick = {
                            backgroundPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 152.dp, start = 16.dp, end = 16.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ProfileAvatarBadge(
                            displayName = profile.displayName,
                            avatarPath = profile.avatarPath,
                            ringColor = colors.background,
                            onChangeAvatarClick = {
                                avatarPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )

                        Row(
                            modifier = Modifier.padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.cardBackground,
                                border = BorderStroke(1.dp, colors.cardBorder),
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = viewModel::openEditSheet)
                                    .minimumInteractiveComponentSize()
                                    .testTag("profile_edit_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.Pencil,
                                        contentDescription = null,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.profile_edit),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = colors.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.cardBackground,
                                border = BorderStroke(1.dp, colors.cardBorder),
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onOpenSettings)
                                    .minimumInteractiveComponentSize()
                                    .testTag("profile_settings_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.Settings,
                                        contentDescription = null,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.profile_settings),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = colors.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Inline error feedback when outside modals
                if (!state.errorMessage.isNullOrBlank() && !state.isEditSheetOpen && state.cropSession == null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.accentCrimson.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, colors.accentCrimson.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clickable(onClick = viewModel::clearError)
                    ) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            color = colors.accentCrimson,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                // Identity block
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = PlusJakartaSansFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 23.sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("profile_display_name")
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    // Clickable @username to copy
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                copyUsernameToClipboard(context, "@${profile.username}")
                                viewModel.notifyUsernameCopied()
                            }
                            .padding(vertical = 4.dp)
                            .testTag("profile_username_copy_row")
                    ) {
                        Text(
                            text = "@${profile.username}",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            color = colors.textSecondary
                        )

                        AnimatedVisibility(
                            visible = state.usernameCopiedVisible,
                            enter = fadeIn(tween(150)),
                            exit = fadeOut(tween(200))
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.accentCrimson.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.Check,
                                        contentDescription = stringResource(R.string.cd_copy_username),
                                        tint = colors.accentCrimson,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.profile_copied),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.accentCrimson
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Quote glyph + Bio + Country Flag
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "❝",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = colors.textPrimary
                        )
                        if (profile.bio.isNotBlank()) {
                            Text(
                                text = profile.bio,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        if (country != null) {
                            Text(
                                text = country.flagEmoji,
                                fontSize = 19.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Followers | Following + Share Profile CTA
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = profile.followersCount.toString(),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.profile_followers),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = colors.textSecondary
                            )
                        }

                        VerticalDivider(
                            modifier = Modifier.height(34.dp),
                            color = colors.cardBorder
                        )

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = profile.followingCount.toString(),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.profile_following),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = colors.textSecondary
                            )
                        }
                    }

                    Button(
                        onClick = { shareOwnerProfile(context, profile) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentCrimson,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("profile_share_button")
                    ) {
                        Icon(
                            imageVector = LucideIcons.Share2,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.profile_share),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Posts / Reposts / Locked / Saved pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OwnerProfileTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        val tabLabel = stringResource(
                            when (tab) {
                                OwnerProfileTab.Posts -> R.string.profile_tab_posts
                                OwnerProfileTab.Reposts -> R.string.profile_tab_reposts
                                OwnerProfileTab.Locked -> R.string.profile_tab_locked
                                OwnerProfileTab.Saved -> R.string.profile_tab_saved
                            }
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (selected) colors.accentCrimson else colors.cardBackground,
                            border = if (selected) null else BorderStroke(1.dp, colors.cardBorder),
                            modifier = Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable { activeTab = tab }
                                .minimumInteractiveComponentSize()
                                .testTag("profile_tab_${tab.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tabLabel,
                                    tint = if (selected) Color.White else colors.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = tabLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) Color.White else colors.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Coming soon state card matching reference screenshot
                val activeLabel = stringResource(
                    when (activeTab) {
                        OwnerProfileTab.Posts -> R.string.profile_tab_posts
                        OwnerProfileTab.Reposts -> R.string.profile_tab_reposts
                        OwnerProfileTab.Locked -> R.string.profile_tab_locked
                        OwnerProfileTab.Saved -> R.string.profile_tab_saved
                    }
                )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.cardBackground,
                    border = BorderStroke(1.dp, colors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("profile_tab_coming_soon_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 34.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(colors.accentCrimson.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = activeTab.icon,
                                contentDescription = activeLabel,
                                tint = colors.accentCrimson,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                        Text(
                            text = activeLabel,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.coming_soon_title),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = colors.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }

    val activeCrop = state.cropSession
    if (activeCrop != null) {
        val currentBitmap = activeCrop.queue.getOrNull(activeCrop.currentIndex)
        if (currentBitmap != null) {
            ImageCropperModal(
                bitmap = currentBitmap,
                kind = activeCrop.kind,
                currentIndex = activeCrop.currentIndex,
                totalCount = activeCrop.queue.size,
                isProcessing = activeCrop.isProcessing,
                onApply = viewModel::applyCurrentCrop,
                onCancel = viewModel::cancelCrop
            )
        }
    }

    if (state.isEditSheetOpen && state.profile != null) {
        EditProfileSheet(
            profile = state.profile!!,
            isSaving = state.isSavingProfile,
            errorMessage = state.errorMessage,
            phoneVerifyState = state.phoneVerify,
            onSendPhoneOtp = viewModel::startInlinePhoneVerification,
            onOtpDigitsChanged = viewModel::onInlineOtpChanged,
            onConfirmPhoneOtp = viewModel::confirmInlinePhoneVerification,
            onSave = viewModel::saveProfileEdits,
            onDismiss = viewModel::closeEditSheet
        )
    }
}

@Composable
private fun ProfileCoverBanner(
    backgroundPaths: List<String>,
    onChangeBackgroundClick: () -> Unit
) {
    val validPaths = remember(backgroundPaths) {
        backgroundPaths.filter { it.isNotBlank() && File(it).exists() }
    }
    var activeIndex by remember(validPaths) { mutableIntStateOf(0) }

    LaunchedEffect(validPaths) {
        activeIndex = 0
        if (validPaths.size > 1) {
            while (true) {
                delay(3000L)
                activeIndex = (activeIndex + 1) % validPaths.size
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(206.dp)
    ) {
        if (validPaths.isEmpty()) {
            DefaultSunsetMountainCover(modifier = Modifier.fillMaxSize())
        } else {
            val safeIndex = activeIndex.coerceIn(0, validPaths.lastIndex)
            Crossfade(
                targetState = validPaths[safeIndex],
                animationSpec = tween(durationMillis = 700),
                modifier = Modifier.fillMaxSize(),
                label = "profile_bg_carousel"
            ) { path ->
                val bmp by produceState<Bitmap?>(initialValue = null, key1 = path) {
                    value = withContext(Dispatchers.IO) {
                        BitmapFactory.decodeFile(path)
                    }
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp!!.asImageBitmap(),
                        contentDescription = stringResource(R.string.cd_change_background),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    DefaultSunsetMountainCover(modifier = Modifier.fillMaxSize())
                }
            }
        }

        // Top crimson header wave contour matching uploaded profile screenshot
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .align(Alignment.TopCenter)
        ) {
            val w = size.width
            val h = size.height
            val wave = Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                lineTo(w, h * 0.46f)
                cubicTo(
                    w * 0.85f, h * 0.72f,
                    w * 0.65f, h * 0.12f,
                    w * 0.46f, h * 0.16f
                )
                cubicTo(
                    w * 0.25f, h * 0.20f,
                    w * 0.14f, h * 0.88f,
                    0f, h * 0.62f
                )
                close()
            }
            drawPath(
                path = wave,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFFC80C15),
                        Color(0xFFE3121C)
                    )
                )
            )
        }

        // Slide pagination dots when multiple background images uploaded
        if (validPaths.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                repeat(validPaths.size) { idx ->
                    Box(
                        modifier = Modifier
                            .size(if (idx == activeIndex % validPaths.size) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(
                                if (idx == activeIndex % validPaths.size) Color.White
                                else Color.White.copy(alpha = 0.45f)
                            )
                    )
                }
            }
        }

        // Change Background translucent overlay button (bottom-right)
        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xBA111318),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .statusBarsPadding()
                .padding(end = 14.dp, bottom = 14.dp)
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onChangeBackgroundClick)
                .minimumInteractiveComponentSize()
                .testTag("profile_change_bg_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = LucideIcons.Camera,
                    contentDescription = stringResource(R.string.cd_change_background),
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.profile_change_bg),
                    color = Color.White,
                    fontSize = 11.5.sp,
                    lineHeight = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Start
                )
            }
        }
    }
}

@Composable
private fun DefaultSunsetMountainCover(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFD670),
                    Color(0xFFEA7D24),
                    Color(0xFF9C4228),
                    Color(0xFF3E292E)
                ),
                center = Offset(w * 0.45f, h * 0.48f),
                radius = w * 0.72f
            )
        )

        val farMountains = Path().apply {
            moveTo(0f, h * 0.78f)
            lineTo(w * 0.16f, h * 0.56f)
            lineTo(w * 0.45f, h * 0.76f)
            lineTo(w * 0.80f, h * 0.42f)
            lineTo(w, h * 0.62f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(farMountains, color = Color(0xFF3E3538))

        val frontMountains = Path().apply {
            moveTo(0f, h * 0.84f)
            lineTo(w * 0.18f, h * 0.68f)
            lineTo(w * 0.44f, h * 0.89f)
            lineTo(w * 0.74f, h * 0.65f)
            lineTo(w, h * 0.85f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(frontMountains, color = Color(0xFF23222A))
    }
}

@Composable
private fun ProfileAvatarBadge(
    displayName: String,
    avatarPath: String,
    ringColor: Color,
    onChangeAvatarClick: () -> Unit
) {
    val colors = LocalDevHubColors.current
    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "D"
    val validFile = remember(avatarPath) {
        avatarPath.isNotBlank() && File(avatarPath).exists()
    }
    val avatarBmp by produceState<Bitmap?>(initialValue = null, key1 = avatarPath, key2 = validFile) {
        value = if (validFile) {
            withContext(Dispatchers.IO) { BitmapFactory.decodeFile(avatarPath) }
        } else {
            null
        }
    }

    Box(modifier = Modifier.size(98.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(ringColor)
                .padding(4.dp)
                .clip(CircleShape)
                .background(Color(0xFFC81018))
                .clickable(onClick = onChangeAvatarClick)
                .testTag("profile_avatar_circle"),
            contentAlignment = Alignment.Center
        ) {
            if (avatarBmp != null) {
                Image(
                    bitmap = avatarBmp!!.asImageBitmap(),
                    contentDescription = stringResource(R.string.cd_change_avatar),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = initial,
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = PlusJakartaSansFamily
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-1).dp, y = (-1).dp)
                .size(32.dp)
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(colors.cardBackground)
                .border(1.dp, colors.cardBorder, CircleShape)
                .clickable(onClick = onChangeAvatarClick)
                .testTag("profile_avatar_camera_badge"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = LucideIcons.Camera,
                contentDescription = stringResource(R.string.cd_change_avatar),
                tint = colors.textPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

private fun copyUsernameToClipboard(context: Context, handle: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("DevHub username", handle))
}

private fun shareOwnerProfile(context: Context, profile: UserProfileRecord) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, profile.displayName)
        putExtra(
            Intent.EXTRA_TEXT,
            "${profile.displayName} (@${profile.username})\nhttps://devhub.developersforrum.com/u/${profile.username}"
        )
    }
    context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.profile_share)))
}
