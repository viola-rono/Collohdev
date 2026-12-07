package com.developersforrum.company.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersforrum.company.app.data.remote.dto.UserSettingsDto
import com.developersforrum.company.app.data.repository.StorageUsageBreakdown
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.DevHubPalette
import com.developersforrum.company.app.ui.theme.LocalDevHubColors
import java.util.Locale

@Composable
internal fun SubscreenContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
internal fun DevHubToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val colors = LocalDevHubColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.cardBackground,
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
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
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp),
                    color = colors.textPrimary
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                        color = colors.textSecondary
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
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

@Composable
private fun AudienceDropdownRow(
    title: String,
    value: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    testTag: String
) {
    val colors = LocalDevHubColors.current
    var expanded by remember { mutableStateOf(false) }
    val displayValue = options.firstOrNull { it.first == value }?.second ?: "Anyone"

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { expanded = true }
                .minimumInteractiveComponentSize()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.5.sp),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = colors.chipContainer,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = displayValue,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accentCrimson
                    )
                    Icon(
                        imageVector = LucideIcons.ChevronDown,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(colors.cardBackground)
        ) {
            options.forEach { (key, label) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            color = if (key == value) colors.accentCrimson else colors.textPrimary,
                            fontWeight = if (key == value) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(key)
                    }
                )
            }
        }
    }
}

@Composable
fun NotificationsSubscreen(
    settings: UserSettingsDto,
    onUpdate: ((UserSettingsDto) -> UserSettingsDto) -> Unit
) {
    SubscreenContainer {
        DevHubToggleRow(
            icon = LucideIcons.Bell,
            title = "Push Notifications",
            subtitle = "Alerts for messages, replies, and activity",
            checked = settings.pushNotifications,
            onCheckedChange = { enabled -> onUpdate { it.copy(pushNotifications = enabled) } },
            testTag = "notif_push_switch"
        )
        DevHubToggleRow(
            icon = LucideIcons.FileText,
            title = "Email Notifications",
            subtitle = "Security notices and account updates",
            checked = settings.emailNotifications,
            onCheckedChange = { enabled -> onUpdate { it.copy(emailNotifications = enabled) } },
            testTag = "notif_email_switch"
        )
        DevHubToggleRow(
            icon = LucideIcons.PhoneCall,
            title = "SMS Notifications",
            subtitle = "Verification codes and critical sign-in alerts",
            checked = settings.smsNotifications,
            onCheckedChange = { enabled -> onUpdate { it.copy(smsNotifications = enabled) } },
            testTag = "notif_sms_switch"
        )
    }
}

@Composable
fun PrivacySecuritySubscreen(
    settings: UserSettingsDto,
    onUpdate: ((UserSettingsDto) -> UserSettingsDto) -> Unit
) {
    val colors = LocalDevHubColors.current
    val threeWay = remember {
        listOf("anyone" to "Anyone", "friends" to "Friends", "nobody" to "Nobody")
    }
    val twoWay = remember {
        listOf("anyone" to "Anyone", "nobody" to "Nobody")
    }

    SubscreenContainer {
        Text(
            text = "Visibility & Interactions",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.cardBackground,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AudienceDropdownRow(
                    title = "Who can view your profile",
                    value = settings.whoViewProfile,
                    options = threeWay,
                    onSelect = { v -> onUpdate { it.copy(whoViewProfile = v) } },
                    testTag = "priv_view_profile"
                )
                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                AudienceDropdownRow(
                    title = "Who can send message requests",
                    value = settings.whoMessageRequest,
                    options = threeWay,
                    onSelect = { v -> onUpdate { it.copy(whoMessageRequest = v) } },
                    testTag = "priv_message_request"
                )
                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                AudienceDropdownRow(
                    title = "Who can copy messages",
                    value = settings.whoCopyMessages,
                    options = threeWay,
                    onSelect = { v -> onUpdate { it.copy(whoCopyMessages = v) } },
                    testTag = "priv_copy_messages"
                )
                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                AudienceDropdownRow(
                    title = "Who can download media",
                    value = settings.whoDownloadMedia,
                    options = threeWay,
                    onSelect = { v -> onUpdate { it.copy(whoDownloadMedia = v) } },
                    testTag = "priv_download_media"
                )
                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                AudienceDropdownRow(
                    title = "Who can forward messages",
                    value = settings.whoForwardMessages,
                    options = threeWay,
                    onSelect = { v -> onUpdate { it.copy(whoForwardMessages = v) } },
                    testTag = "priv_forward_messages"
                )
                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                AudienceDropdownRow(
                    title = "Who can screenshot chats",
                    value = settings.whoScreenshotChats,
                    options = twoWay,
                    onSelect = { v -> onUpdate { it.copy(whoScreenshotChats = v) } },
                    testTag = "priv_screenshot_chats"
                )
                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                AudienceDropdownRow(
                    title = "Who can see follower list",
                    value = settings.whoSeeFollowers,
                    options = threeWay,
                    onSelect = { v -> onUpdate { it.copy(whoSeeFollowers = v) } },
                    testTag = "priv_see_followers"
                )
                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                AudienceDropdownRow(
                    title = "Who can see subscribers list",
                    value = settings.whoSeeSubscribers,
                    options = threeWay,
                    onSelect = { v -> onUpdate { it.copy(whoSeeSubscribers = v) } },
                    testTag = "priv_see_subscribers"
                )
                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                AudienceDropdownRow(
                    title = "Last seen",
                    value = settings.whoLastSeen,
                    options = threeWay,
                    onSelect = { v -> onUpdate { it.copy(whoLastSeen = v) } },
                    testTag = "priv_last_seen"
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Activity & Status Indicators",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        DevHubToggleRow(
            icon = LucideIcons.User,
            title = "Online Indicators",
            subtitle = "Show when you are active",
            checked = settings.onlineIndicators,
            onCheckedChange = { enabled -> onUpdate { it.copy(onlineIndicators = enabled) } },
            testTag = "priv_online_indicators"
        )
        DevHubToggleRow(
            icon = LucideIcons.MessageCircle,
            title = "Typing Indicators",
            subtitle = "Show when you are typing in chats",
            checked = settings.typingIndicators,
            onCheckedChange = { enabled -> onUpdate { it.copy(typingIndicators = enabled) } },
            testTag = "priv_typing_indicators"
        )
        DevHubToggleRow(
            icon = LucideIcons.Check,
            title = "Read Receipts",
            subtitle = "Let others know when messages are read",
            checked = settings.readReceipts,
            onCheckedChange = { enabled -> onUpdate { it.copy(readReceipts = enabled) } },
            testTag = "priv_read_receipts"
        )
        DevHubToggleRow(
            icon = LucideIcons.Send,
            title = "Delivery Status",
            subtitle = "Show message delivery confirmations",
            checked = settings.deliveryStatus,
            onCheckedChange = { enabled -> onUpdate { it.copy(deliveryStatus = enabled) } },
            testTag = "priv_delivery_status"
        )
    }
}

@Composable
fun DataStorageSubscreen(
    usage: StorageUsageBreakdown,
    isClearing: Boolean,
    cacheClearedBanner: Boolean,
    onClearCache: () -> Unit
) {
    val colors = LocalDevHubColors.current
    val total = usage.totalUsedBytes.coerceAtLeast(1L)
    val mediaFraction = (usage.mediaBytes.toFloat() / total).coerceIn(0f, 1f)
    val cacheFraction = (usage.cacheBytes.toFloat() / total).coerceIn(0f, 1f)

    SubscreenContainer {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.cardBackground,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Used Storage",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                        Text(
                            text = formatByteSize(usage.totalUsedBytes),
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp),
                            color = colors.textPrimary,
                            modifier = Modifier.testTag("storage_total_text")
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colors.accentCrimson.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = LucideIcons.Database,
                            contentDescription = null,
                            tint = colors.accentCrimson,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Segmented storage indicator bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.chipContainer)
                ) {
                    if (mediaFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(mediaFraction.coerceAtLeast(0.05f))
                                .height(10.dp)
                                .background(colors.accentCrimson)
                        )
                    }
                    if (cacheFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(cacheFraction.coerceAtLeast(0.05f))
                                .height(10.dp)
                                .background(Color(0xFFF59E0B))
                        )
                    }
                    val rest = (1f - mediaFraction - cacheFraction).coerceAtLeast(0.05f)
                    Box(
                        modifier = Modifier
                            .weight(rest)
                            .height(10.dp)
                            .background(colors.cardBorder)
                    )
                }

                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                StorageMetricRow("Sanitized Profile Media", formatByteSize(usage.mediaBytes), colors.accentCrimson)
                StorageMetricRow("Temporary App Cache", formatByteSize(usage.cacheBytes), Color(0xFFF59E0B))
                StorageMetricRow("Encrypted Offline Vault", formatByteSize(usage.vaultDataBytes), colors.textSecondary)
            }
        }

        if (cacheClearedBanner) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DevHubPalette.SuccessGreen.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Cache cleared",
                    color = DevHubPalette.SuccessGreen,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        Button(
            onClick = onClearCache,
            enabled = !isClearing,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accentCrimson,
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("storage_clear_cache_button")
        ) {
            if (isClearing) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Icon(
                    imageVector = LucideIcons.Trash2,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Clear Cache",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun StorageMetricRow(label: String, sizeLabel: String, dotColor: Color) {
    val colors = LocalDevHubColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
        }
        Text(
            text = sizeLabel,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary
        )
    }
}

@Composable
fun DownloadSettingsSubscreen(
    settings: UserSettingsDto,
    onUpdate: ((UserSettingsDto) -> UserSettingsDto) -> Unit
) {
    val colors = LocalDevHubColors.current
    val networks = listOf("wifi_only" to "Wi-Fi Only", "wifi_and_cellular" to "Wi-Fi & Cellular", "ask" to "Ask Every Time")
    val qualities = listOf("original" to "Original", "high" to "High (1080p)", "standard" to "Standard (720p)", "data_saver" to "Data Saver")
    val sizeCaps = listOf(5, 10, 25, 50, 100)

    SubscreenContainer {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.cardBackground,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(LucideIcons.Wifi, contentDescription = null, tint = colors.accentCrimson, modifier = Modifier.size(18.dp))
                    Text("Download Network", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    networks.forEach { (key, label) ->
                        val selected = settings.downloadNetwork == key
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdate { it.copy(downloadNetwork = key) } },
                            label = { Text(label, fontSize = 13.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentCrimson,
                                selectedLabelColor = Color.White,
                                containerColor = colors.chipContainer,
                                labelColor = colors.textPrimary
                            )
                        )
                    }
                }

                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(LucideIcons.Download, contentDescription = null, tint = colors.accentCrimson, modifier = Modifier.size(18.dp))
                    Text("Media Quality", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    qualities.forEach { (key, label) ->
                        val selected = settings.downloadQuality == key
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdate { it.copy(downloadQuality = key) } },
                            label = { Text(label, fontSize = 13.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentCrimson,
                                selectedLabelColor = Color.White,
                                containerColor = colors.chipContainer,
                                labelColor = colors.textPrimary
                            )
                        )
                    }
                }

                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                Text("Max Auto-Download File Size", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sizeCaps.forEach { mb ->
                        val selected = settings.downloadMaxMb == mb
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdate { it.copy(downloadMaxMb = mb) } },
                            label = { Text("$mb MB", fontSize = 13.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentCrimson,
                                selectedLabelColor = Color.White,
                                containerColor = colors.chipContainer,
                                labelColor = colors.textPrimary
                            )
                        )
                    }
                }
            }
        }

        DevHubToggleRow(
            icon = LucideIcons.Camera,
            title = "Auto-Download Photos",
            checked = settings.autoDownloadPhotos,
            onCheckedChange = { v -> onUpdate { it.copy(autoDownloadPhotos = v) } },
            testTag = "dl_photos_switch"
        )
        DevHubToggleRow(
            icon = LucideIcons.Clapperboard,
            title = "Auto-Download Videos",
            checked = settings.autoDownloadVideos,
            onCheckedChange = { v -> onUpdate { it.copy(autoDownloadVideos = v) } },
            testTag = "dl_videos_switch"
        )
    }
}

private fun formatByteSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}
