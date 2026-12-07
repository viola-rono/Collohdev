package com.developersforrum.company.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.developersforrum.company.app.security.UserProfileRecord
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.DevHubPalette
import com.developersforrum.company.app.ui.theme.LocalDevHubColors
import com.developersforrum.company.app.ui.theme.PlusJakartaSansFamily
import com.developersforrum.company.app.ui.viewmodel.SettingsRoute
import com.developersforrum.company.app.ui.viewmodel.SettingsViewModel
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SettingsScreen(
    settingsViewModel: SettingsViewModel,
    profile: UserProfileRecord,
    onCloseSettings: () -> Unit,
    onLogOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDevHubColors.current
    val systemDark = isSystemInDarkTheme()
    var showLogOutDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (!settingsViewModel.navigateBack()) {
            onCloseSettings()
        }
    }

    val headerTitle = when (state.activeRoute) {
        SettingsRoute.Root -> stringResource(R.string.profile_settings)
        SettingsRoute.Notifications -> stringResource(R.string.settings_notifications_title)
        SettingsRoute.PrivacySecurity -> stringResource(R.string.settings_privacy_title)
        SettingsRoute.DataStorage -> stringResource(R.string.settings_data_title)
        SettingsRoute.DownloadSettings -> stringResource(R.string.settings_download_title)
        SettingsRoute.ShareProfileQr -> stringResource(R.string.settings_share_title)
        SettingsRoute.BlockedAccounts -> stringResource(R.string.settings_blocked_title)
        SettingsRoute.TermsConditions -> stringResource(R.string.settings_terms_title)
        SettingsRoute.Policies -> stringResource(R.string.settings_policies_title)
        SettingsRoute.SafetyCenter -> stringResource(R.string.settings_safety_title)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("settings_screen_root")
    ) {
        // Curved crimson wave backdrop matching reference top bar
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .align(Alignment.TopCenter)
        ) {
            val w = size.width
            val h = size.height
            val backWave = Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                lineTo(w, h * 0.72f)
                cubicTo(w * 0.78f, h * 0.96f, w * 0.52f, h * 0.30f, w * 0.25f, h * 0.62f)
                cubicTo(w * 0.12f, h * 0.78f, w * 0.04f, h * 0.56f, 0f, h * 0.45f)
                close()
            }
            drawPath(
                path = backWave,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        DevHubPalette.CrimsonDeep.copy(alpha = 0.78f),
                        DevHubPalette.CrimsonBright.copy(alpha = 0.62f),
                        DevHubPalette.CrimsonDeep.copy(alpha = 0.85f)
                    )
                )
            )
            val frontWave = Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                lineTo(w, h * 0.45f)
                cubicTo(w * 0.74f, h * 0.75f, w * 0.46f, h * 0.08f, 0f, h * 0.54f)
                close()
            }
            drawPath(
                path = frontWave,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFFBA0A13),
                        Color(0xFFE31620),
                        Color(0xFF7B050C)
                    )
                )
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: Back button, title, Moon/Sun theme switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .shadow(6.dp, CircleShape, spotColor = colors.accentCrimson)
                            .clip(CircleShape)
                            .background(colors.accentCrimson)
                            .clickable {
                                if (!settingsViewModel.navigateBack()) {
                                    onCloseSettings()
                                }
                            }
                            .testTag("settings_back_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = LucideIcons.ArrowLeft,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = PlusJakartaSansFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp
                        ),
                        color = if (colors.isDark) Color.White else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("settings_header_title")
                    )
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(colors.iconCircleContainer.copy(alpha = 0.9f))
                        .border(1.dp, colors.iconCircleBorder, CircleShape)
                        .clickable { settingsViewModel.cycleQuickTheme(systemDark) }
                        .testTag("settings_quick_theme_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (colors.isDark) LucideIcons.Moon else LucideIcons.Sun,
                        contentDescription = stringResource(R.string.cd_toggle_theme),
                        tint = if (colors.isDark) Color.White else colors.textPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // Route content
            Crossfade(
                targetState = state.activeRoute,
                animationSpec = tween(durationMillis = 180),
                modifier = Modifier.weight(1f),
                label = "settings_subscreen_crossfade"
            ) { route ->
                when (route) {
                    SettingsRoute.Root -> {
                        SettingsRootContent(
                            profile = profile,
                            appearanceMode = state.settings.appearanceMode,
                            autoPlayMedia = state.settings.autoPlayMedia,
                            onSelectAppearance = { mode ->
                                settingsViewModel.updateSettings { it.copy(appearanceMode = mode) }
                            },
                            onToggleAutoPlay = { enabled ->
                                settingsViewModel.updateSettings { it.copy(autoPlayMedia = enabled) }
                            },
                            onNavigate = settingsViewModel::navigateTo,
                            onRequestLogOut = { showLogOutDialog = true }
                        )
                    }
                    SettingsRoute.Notifications -> {
                        NotificationsSubscreen(
                            settings = state.settings,
                            onUpdate = settingsViewModel::updateSettings
                        )
                    }
                    SettingsRoute.PrivacySecurity -> {
                        PrivacySecuritySubscreen(
                            settings = state.settings,
                            onUpdate = settingsViewModel::updateSettings
                        )
                    }
                    SettingsRoute.DataStorage -> {
                        DataStorageSubscreen(
                            usage = state.storageUsage,
                            isClearing = state.isClearingCache,
                            cacheClearedBanner = state.cacheClearedBanner,
                            onClearCache = settingsViewModel::clearCache
                        )
                    }
                    SettingsRoute.DownloadSettings -> {
                        DownloadSettingsSubscreen(
                            settings = state.settings,
                            onUpdate = settingsViewModel::updateSettings
                        )
                    }
                    SettingsRoute.ShareProfileQr -> {
                        ShareProfileQrSubscreen(
                            profile = profile,
                            shareUrl = settingsViewModel.buildShareUrl(profile.username),
                            qrColorHex = state.settings.qrColorHex,
                            linkCopiedVisible = state.linkCopiedVisible,
                            qrSaving = state.qrSaving,
                            qrSavedPath = state.qrSavedPath,
                            onSelectColor = settingsViewModel::setQrColor,
                            onResetColor = settingsViewModel::resetQrColor,
                            onCopyLink = settingsViewModel::notifyLinkCopied,
                            onDownloadQr = { colorInt ->
                                settingsViewModel.downloadQrCard(profile, colorInt)
                            }
                        )
                    }
                    SettingsRoute.BlockedAccounts -> {
                        BlockedAccountsSubscreen(
                            blocked = state.blockedAccounts,
                            onUnblock = settingsViewModel::unblockAccount
                        )
                    }
                    SettingsRoute.TermsConditions -> {
                        TermsAndConditionsSubscreen()
                    }
                    SettingsRoute.Policies -> {
                        PoliciesSubscreen()
                    }
                    SettingsRoute.SafetyCenter -> {
                        SafetyCenterSubscreen(
                            tickets = state.tickets,
                            isSubmitting = state.isSubmittingTicket,
                            feedback = state.ticketFeedback,
                            errorMessage = state.ticketError,
                            onSubmitTicket = settingsViewModel::submitTicket
                        )
                    }
                }
            }
        }
    }

    if (showLogOutDialog) {
        AlertDialog(
            onDismissRequest = { showLogOutDialog = false },
            containerColor = colors.cardBackground,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = {
                Text(
                    text = stringResource(R.string.settings_logout),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(text = stringResource(R.string.settings_logout_confirm))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogOutDialog = false
                        onLogOut()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentCrimson,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("settings_logout_confirm_btn")
                ) {
                    Text(stringResource(R.string.settings_logout))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLogOutDialog = false },
                    modifier = Modifier.testTag("settings_logout_cancel_btn")
                ) {
                    Text(
                        text = stringResource(R.string.profile_crop_cancel),
                        color = colors.textSecondary
                    )
                }
            }
        )
    }
}

@Composable
private fun SettingsRootContent(
    profile: UserProfileRecord,
    appearanceMode: String,
    autoPlayMedia: Boolean,
    onSelectAppearance: (String) -> Unit,
    onToggleAutoPlay: (Boolean) -> Unit,
    onNavigate: (SettingsRoute) -> Unit,
    onRequestLogOut: () -> Unit
) {
    val colors = LocalDevHubColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Spacer(modifier = Modifier.height(2.dp))

            // Owner profile card matching reference (NO verification badge checkmark)
            SettingsOwnerBannerCard(profile = profile)

            Spacer(modifier = Modifier.height(2.dp))

            SettingsNavRow(
                icon = LucideIcons.Bell,
                title = stringResource(R.string.settings_notifications_title),
                subtitle = stringResource(R.string.settings_notifications_sub),
                onClick = { onNavigate(SettingsRoute.Notifications) },
                testTag = "settings_row_notifications"
            )

            SettingsNavRow(
                icon = LucideIcons.ShieldLock,
                title = stringResource(R.string.settings_privacy_title),
                subtitle = stringResource(R.string.settings_privacy_sub),
                onClick = { onNavigate(SettingsRoute.PrivacySecurity) },
                testTag = "settings_row_privacy"
            )

            SettingsAppearanceRow(
                appearanceMode = appearanceMode,
                onSelectMode = onSelectAppearance
            )

            SettingsNavRow(
                icon = LucideIcons.Database,
                title = stringResource(R.string.settings_data_title),
                subtitle = stringResource(R.string.settings_data_sub),
                onClick = { onNavigate(SettingsRoute.DataStorage) },
                testTag = "settings_row_data_storage"
            )

            SettingsAutoPlayRow(
                checked = autoPlayMedia,
                onCheckedChange = onToggleAutoPlay
            )

            SettingsNavRow(
                icon = LucideIcons.Download,
                title = stringResource(R.string.settings_download_title),
                subtitle = stringResource(R.string.settings_download_sub),
                onClick = { onNavigate(SettingsRoute.DownloadSettings) },
                testTag = "settings_row_download"
            )

            SettingsNavRow(
                icon = LucideIcons.QrCode,
                title = stringResource(R.string.settings_share_title),
                subtitle = stringResource(R.string.settings_share_sub),
                onClick = { onNavigate(SettingsRoute.ShareProfileQr) },
                testTag = "settings_row_share_profile"
            )

            SettingsNavRow(
                icon = LucideIcons.Ban,
                title = stringResource(R.string.settings_blocked_title),
                subtitle = stringResource(R.string.settings_blocked_sub),
                onClick = { onNavigate(SettingsRoute.BlockedAccounts) },
                testTag = "settings_row_blocked"
            )

            SettingsNavRow(
                icon = LucideIcons.FileText,
                title = stringResource(R.string.settings_terms_title),
                subtitle = stringResource(R.string.settings_terms_sub),
                onClick = { onNavigate(SettingsRoute.TermsConditions) },
                testTag = "settings_row_terms"
            )

            SettingsNavRow(
                icon = LucideIcons.ShieldCheck,
                title = stringResource(R.string.settings_policies_title),
                subtitle = stringResource(R.string.settings_policies_sub),
                onClick = { onNavigate(SettingsRoute.Policies) },
                testTag = "settings_row_policies"
            )

            SettingsNavRow(
                icon = LucideIcons.LifeBuoy,
                title = stringResource(R.string.settings_safety_title),
                subtitle = stringResource(R.string.settings_safety_sub),
                onClick = { onNavigate(SettingsRoute.SafetyCenter) },
                testTag = "settings_row_safety"
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Vibrant crimson Log Out pill button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .shadow(10.dp, RoundedCornerShape(50), spotColor = colors.accentCrimson)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xFFEF1E28), Color(0xFFC20E17))
                        )
                    )
                    .clickable(onClick = onRequestLogOut)
                    .testTag("settings_logout_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = LucideIcons.LogOut,
                        contentDescription = stringResource(R.string.cd_sign_out),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.settings_logout),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@Composable
private fun SettingsOwnerBannerCard(profile: UserProfileRecord) {
    val initial = profile.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "D"
    val validFile = remember(profile.avatarPath) {
        profile.avatarPath.isNotBlank() && File(profile.avatarPath).exists()
    }
    val avatarBmp by produceState<Bitmap?>(initialValue = null, key1 = profile.avatarPath, key2 = validFile) {
        value = if (validFile) {
            withContext(Dispatchers.IO) { BitmapFactory.decodeFile(profile.avatarPath) }
        } else {
            null
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF150406),
        border = BorderStroke(1.dp, Color(0xFF68141A)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_owner_card")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Subtle crimson wave art matching reference card
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFF7D0910),
                            Color(0xFF1D0407),
                            Color(0xFF8A0A12)
                        )
                    )
                )
                val arc1 = Path().apply {
                    moveTo(w * 0.45f, h)
                    cubicTo(w * 0.60f, h * 0.35f, w * 0.80f, h * 0.25f, w, h * 0.15f)
                    lineTo(w, h)
                    close()
                }
                drawPath(arc1, color = Color(0x36EE1B24))

                val arc2 = Path().apply {
                    moveTo(w * 0.62f, h)
                    cubicTo(w * 0.74f, h * 0.55f, w * 0.88f, h * 0.45f, w, h * 0.38f)
                    lineTo(w, h)
                    close()
                }
                drawPath(arc2, color = Color(0x45FF242E))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF3E0A0E))
                        .border(2.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                        .clip(CircleShape)
                        .background(Color(0xFF0A0304)),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarBmp != null) {
                        Image(
                            bitmap = avatarBmp!!.asImageBitmap(),
                            contentDescription = profile.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = initial,
                            color = Color(0xFFE51A24),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = PlusJakartaSansFamily
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = profile.displayName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = PlusJakartaSansFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("settings_owner_name")
                    )
                    Text(
                        text = "@${profile.username}",
                        color = Color(0xFFD4D4D8),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("settings_owner_username")
                    )
                    if (profile.bio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = profile.bio,
                            color = Color(0xFFE4E4E7),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = LocalDevHubColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.cardBackground,
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = colors.accentCrimson,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = LucideIcons.ChevronRight,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SettingsAppearanceRow(
    appearanceMode: String,
    onSelectMode: (String) -> Unit
) {
    val colors = LocalDevHubColors.current
    val options = listOf("light" to "Light", "dark" to "Dark", "auto" to "Auto")

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.cardBackground,
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_row_appearance")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = LucideIcons.Palette,
                contentDescription = stringResource(R.string.settings_appearance_title),
                tint = colors.accentCrimson,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_appearance_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.settings_appearance_sub),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = colors.chipContainer,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    options.forEach { (key, label) ->
                        val selected = appearanceMode == key
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) colors.accentCrimson else Color.Transparent)
                                .clickable { onSelectMode(key) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("appearance_mode_$key"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else colors.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsAutoPlayRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalDevHubColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.cardBackground,
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_row_autoplay")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = LucideIcons.Play,
                contentDescription = stringResource(R.string.settings_autoplay_title),
                tint = colors.accentCrimson,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_autoplay_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = stringResource(R.string.settings_autoplay_sub),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag("settings_autoplay_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = colors.accentCrimson,
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedTrackColor = colors.chipContainer,
                    uncheckedBorderColor = colors.cardBorder
                )
            )
        }
    }
}
