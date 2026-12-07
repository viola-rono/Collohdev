package com.developersforrum.company.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.data.remote.dto.CommunityUserDto
import com.developersforrum.company.app.data.remote.dto.PublicUserProfileDto
import com.developersforrum.company.app.media.CommunityAvatarLoader
import com.developersforrum.company.app.security.DeviceIdentityProvider
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.DevHubPalette
import com.developersforrum.company.app.ui.theme.LocalDevHubColors
import com.developersforrum.company.app.ui.theme.PlusJakartaSansFamily
import com.developersforrum.company.app.ui.viewmodel.ConnectionsModalState
import com.developersforrum.company.app.ui.viewmodel.ProfileConnectionType
import com.developersforrum.company.app.ui.viewmodel.ReportFlowState
import com.developersforrum.company.app.ui.viewmodel.ReportStep
import com.developersforrum.company.app.ui.viewmodel.UserProfileViewModel
import com.example.R
import kotlinx.coroutines.delay

private enum class PublicContentTab {
    Posts,
    Reels,
    Repost
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileScreen(
    viewModel: UserProfileViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToUser: (CommunityUserDto) -> Unit,
    onUserBlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDevHubColors.current
    val context = LocalContext.current

    var activeContentTab by remember { mutableStateOf(PublicContentTab.Posts) }
    var menuExpanded by remember { mutableStateOf(false) }
    var bioExpanded by remember(state.profile?.userId) { mutableStateOf(false) }
    var bioHasOverflow by remember(state.profile?.userId) { mutableStateOf(false) }

    BackHandler {
        when {
            state.isFullAvatarVisible -> viewModel.openFullAvatar(false)
            state.reportFlow.open -> viewModel.closeReportFlow()
            state.connectionsModal.open -> viewModel.closeConnectionsList()
            else -> onNavigateBack()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("user_profile_screen_root")
    ) {
        when {
            state.isLoadingSkeleton -> {
                UserProfileSkeleton(onNavigateBack = onNavigateBack)
            }
            state.isNoInternetEmpty && state.profile == null -> {
                UserProfileErrorBox(
                    icon = LucideIcons.WifiOff,
                    title = stringResource(R.string.error_no_internet),
                    showRetry = true,
                    onBack = onNavigateBack,
                    onRetry = viewModel::retryLoad
                )
            }
            state.isUnavailable || state.profile == null -> {
                UserProfileErrorBox(
                    icon = LucideIcons.Ban,
                    title = stringResource(R.string.uprof_unavailable),
                    showRetry = false,
                    onBack = onNavigateBack,
                    onRetry = viewModel::retryLoad
                )
            }
            else -> {
                val profile = state.profile!!
                val displayPrimary = profile.nickname?.takeIf { it.isNotBlank() } ?: profile.displayName
                val hasNickname = !profile.nickname.isNullOrBlank()
                val relationship = remember(profile.iFollowThem, profile.theyFollowMe, profile.relationshipState) {
                    if (profile.relationshipState.isNotBlank()) {
                        NativeCoreBridge.CommunityRelationship.fromWire(profile.relationshipState)
                    } else {
                        NativeCoreBridge.CommunityRelationship.fromFlags(profile.iFollowThem, profile.theyFollowMe)
                    }
                }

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
                        // Top Cover Banner (5s auto-changing background photos + curved bottom contour + < & ⋮ buttons)
                        Box(modifier = Modifier.fillMaxWidth()) {
                            PublicProfileCoverBanner(
                                userId = profile.userId,
                                backgroundUrls = profile.backgroundUrls,
                                bearerToken = state.bearerToken,
                                deviceIdentityProvider = viewModel.deviceIdentityProvider,
                                bottomCurveColor = colors.background
                            )

                            // Top overlay navigation row (< back on left, ⋮ menu on right)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0x88111318),
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onNavigateBack)
                                        .minimumInteractiveComponentSize()
                                        .testTag("user_profile_back_btn")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = LucideIcons.ChevronLeft,
                                            contentDescription = stringResource(R.string.cd_back),
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }

                                Box {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0x88111318),
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .clickable { menuExpanded = true }
                                            .minimumInteractiveComponentSize()
                                            .testTag("user_profile_more_btn")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = LucideIcons.MoreVertical,
                                                contentDescription = stringResource(R.string.cd_profile_menu),
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    DropdownMenu(
                                        expanded = menuExpanded,
                                        onDismissRequest = { menuExpanded = false },
                                        modifier = Modifier.background(colors.cardBackground)
                                    ) {
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                Icon(LucideIcons.Copy, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                                            },
                                            text = {
                                                Text(stringResource(R.string.uprof_copy_link), color = colors.textPrimary)
                                            },
                                            onClick = {
                                                menuExpanded = false
                                                val link = viewModel.buildDeepLinkUrl(profile.username)
                                                copyTextToClipboard(context, "DevHub profile link", link)
                                                viewModel.showToast(context.getString(R.string.uprof_link_copied))
                                            }
                                        )

                                        if (!profile.isSelf) {
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(LucideIcons.Tag, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                                                },
                                                text = {
                                                    Text(stringResource(R.string.uprof_give_nickname), color = colors.textPrimary)
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    viewModel.openNicknameDialog()
                                                }
                                            )

                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(LucideIcons.Ban, null, tint = colors.accentCrimson, modifier = Modifier.size(18.dp))
                                                },
                                                text = {
                                                    Text(stringResource(R.string.uprof_block_user), color = colors.accentCrimson)
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    viewModel.openBlockConfirm(true)
                                                }
                                            )

                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(LucideIcons.Flag, null, tint = colors.accentCrimson, modifier = Modifier.size(18.dp))
                                                },
                                                text = {
                                                    Text(stringResource(R.string.uprof_report_user), color = colors.accentCrimson)
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    viewModel.openReportFlow()
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Overlapping left avatar + right Name & @handle block matching reference screenshot
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 128.dp, start = 16.dp, end = 16.dp),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                PublicProfileAvatarRing(
                                    userId = profile.userId,
                                    displayName = displayPrimary,
                                    avatarUrl = profile.avatarUrl,
                                    bearerToken = state.bearerToken,
                                    deviceIdentityProvider = viewModel.deviceIdentityProvider,
                                    ringColor = colors.background,
                                    onClick = { viewModel.openFullAvatar(true) }
                                )

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(bottom = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = displayPrimary,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = PlusJakartaSansFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 23.sp
                                        ),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("user_profile_display_name")
                                    )
                                    Text(
                                        text = "@${profile.username}",
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("user_profile_username")
                                    )
                                    if (hasNickname) {
                                        Text(
                                            text = profile.displayName,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("user_profile_real_name")
                                        )
                                    }
                                }
                            }
                        }

                        // Toast / Error strip
                        AnimatedVisibility(
                            visible = !state.toastBanner.isNullOrBlank() || !state.errorBanner.isNullOrBlank(),
                            enter = fadeIn(tween(150)),
                            exit = fadeOut(tween(200))
                        ) {
                            val msg = state.errorBanner ?: state.toastBanner.orEmpty()
                            val isErr = !state.errorBanner.isNullOrBlank()
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isErr) colors.accentCrimson.copy(alpha = 0.14f) else DevHubPalette.SuccessGreen.copy(alpha = 0.14f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isErr) colors.accentCrimson.copy(alpha = 0.4f) else DevHubPalette.SuccessGreen.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .clickable { viewModel.clearErrorBanner() }
                            ) {
                                Text(
                                    text = msg,
                                    color = if (isErr) colors.accentCrimson else DevHubPalette.SuccessGreen,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                )
                            }
                        }

                        // Quoted Bio + Read more toggle for long bios
                        if (profile.bio.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "❝  ${profile.bio}",
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 14.5.sp,
                                        lineHeight = 20.sp
                                    ),
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = if (bioExpanded) Int.MAX_VALUE else 3,
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = { layout ->
                                        if (!bioExpanded) {
                                            bioHasOverflow = layout.hasVisualOverflow
                                        }
                                    },
                                    modifier = Modifier.testTag("user_profile_bio")
                                )
                                if (bioHasOverflow || bioExpanded) {
                                    Text(
                                        text = stringResource(
                                            if (bioExpanded) R.string.uprof_show_less else R.string.uprof_read_more
                                        ),
                                        color = colors.accentCrimson,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .padding(top = 4.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { bioExpanded = !bioExpanded }
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                            .testTag("user_profile_read_more_btn")
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        // Clickable 3-column Stats Row: Followers | Following | Subscribers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatCounterColumn(
                                count = profile.followersCount,
                                label = stringResource(R.string.profile_followers),
                                onClick = { viewModel.openConnectionsList(ProfileConnectionType.Followers) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("user_profile_stat_followers")
                            )
                            VerticalDivider(
                                modifier = Modifier.height(34.dp),
                                color = colors.cardBorder
                            )
                            StatCounterColumn(
                                count = profile.followingCount,
                                label = stringResource(R.string.profile_following),
                                onClick = { viewModel.openConnectionsList(ProfileConnectionType.Following) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("user_profile_stat_following")
                            )
                            VerticalDivider(
                                modifier = Modifier.height(34.dp),
                                color = colors.cardBorder
                            )
                            StatCounterColumn(
                                count = profile.subscribersCount,
                                label = stringResource(R.string.uprof_subscribers),
                                onClick = { viewModel.openConnectionsList(ProfileConnectionType.Subscribers) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("user_profile_stat_subscribers")
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // 3 Primary Action Pills matching reference: Follow | Message | Subscribe
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val followBg = when (relationship) {
                                NativeCoreBridge.CommunityRelationship.NONE,
                                NativeCoreBridge.CommunityRelationship.FOLLOW_BACK -> colors.accentCrimson
                                NativeCoreBridge.CommunityRelationship.FOLLOWING -> colors.chipContainer
                                NativeCoreBridge.CommunityRelationship.FRIENDS -> DevHubPalette.SuccessGreen.copy(alpha = 0.16f)
                            }
                            val followTextColor = when (relationship) {
                                NativeCoreBridge.CommunityRelationship.NONE,
                                NativeCoreBridge.CommunityRelationship.FOLLOW_BACK -> Color.White
                                NativeCoreBridge.CommunityRelationship.FOLLOWING -> colors.textPrimary
                                NativeCoreBridge.CommunityRelationship.FRIENDS -> DevHubPalette.SuccessGreen
                            }
                            val followIcon = when (relationship) {
                                NativeCoreBridge.CommunityRelationship.FOLLOWING -> LucideIcons.UserCheck
                                NativeCoreBridge.CommunityRelationship.FRIENDS -> LucideIcons.Users
                                else -> LucideIcons.UserPlus
                            }
                            val followLabel = stringResource(
                                when (relationship) {
                                    NativeCoreBridge.CommunityRelationship.NONE -> R.string.comm_follow
                                    NativeCoreBridge.CommunityRelationship.FOLLOW_BACK -> R.string.comm_follow_back
                                    NativeCoreBridge.CommunityRelationship.FOLLOWING -> R.string.comm_following
                                    NativeCoreBridge.CommunityRelationship.FRIENDS -> R.string.comm_friends
                                }
                            )

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = followBg,
                                border = if (relationship == NativeCoreBridge.CommunityRelationship.FOLLOWING) {
                                    BorderStroke(1.dp, colors.cardBorder)
                                } else if (relationship == NativeCoreBridge.CommunityRelationship.FRIENDS) {
                                    BorderStroke(1.dp, DevHubPalette.SuccessGreen.copy(alpha = 0.55f))
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .shadow(
                                        elevation = if (relationship == NativeCoreBridge.CommunityRelationship.NONE ||
                                            relationship == NativeCoreBridge.CommunityRelationship.FOLLOW_BACK
                                        ) 6.dp else 0.dp,
                                        shape = RoundedCornerShape(50),
                                        spotColor = colors.accentCrimson
                                    )
                                    .clip(RoundedCornerShape(50))
                                    .clickable(enabled = !state.isFollowMutating && !profile.isSelf) {
                                        viewModel.toggleFollow()
                                    }
                                    .minimumInteractiveComponentSize()
                                    .testTag("user_profile_follow_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = followIcon,
                                        contentDescription = followLabel,
                                        tint = followTextColor,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = followLabel,
                                        color = followTextColor,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val messageTitle = stringResource(R.string.uprof_message)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.cardBackground,
                                border = BorderStroke(1.dp, colors.cardBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(50))
                                    .clickable { viewModel.openComingSoon(messageTitle) }
                                    .minimumInteractiveComponentSize()
                                    .testTag("user_profile_message_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.MessageCircle,
                                        contentDescription = messageTitle,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = messageTitle,
                                        color = colors.textPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val subscribeTitle = stringResource(R.string.uprof_subscribe)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.accentCrimson,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .shadow(6.dp, RoundedCornerShape(50), spotColor = colors.accentCrimson)
                                    .clip(RoundedCornerShape(50))
                                    .clickable { viewModel.openComingSoon(subscribeTitle) }
                                    .minimumInteractiveComponentSize()
                                    .testTag("user_profile_subscribe_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.Crown,
                                        contentDescription = subscribeTitle,
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = subscribeTitle,
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Posts | Reels | Repost filter pills matching reference
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                Triple(PublicContentTab.Posts, R.string.uprof_tab_posts, LucideIcons.LayoutGrid),
                                Triple(PublicContentTab.Reels, R.string.uprof_tab_reels, LucideIcons.Film),
                                Triple(PublicContentTab.Repost, R.string.uprof_tab_repost, LucideIcons.Repeat2)
                            ).forEach { (tab, labelRes, icon) ->
                                val selected = activeContentTab == tab
                                val label = stringResource(labelRes)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) colors.accentCrimson else colors.cardBackground,
                                        border = if (selected) null else BorderStroke(1.dp, colors.cardBorder),
                                        modifier = Modifier
                                            .height(40.dp)
                                            .clip(RoundedCornerShape(50))
                                            .clickable { activeContentTab = tab }
                                            .minimumInteractiveComponentSize()
                                            .testTag("user_profile_tab_${tab.name.lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 18.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = label,
                                                tint = if (selected) Color.White else colors.textPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = label,
                                                fontSize = 13.5.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) Color.White else colors.textPrimary
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .width(64.dp)
                                                .height(2.5.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(colors.accentCrimson)
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.height(6.5.dp))
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Clapperboard Coming Soon section matching uploaded reference
                        ClapperboardComingSoonHero()

                        Spacer(modifier = Modifier.height(28.dp))
                    }
                }
            }
        }
    }

    // Full-screen profile photo modal
    val activeProfile = state.profile
    if (state.isFullAvatarVisible && activeProfile != null) {
        FullScreenAvatarDialog(
            profile = activeProfile,
            bearerToken = state.bearerToken,
            deviceIdentityProvider = viewModel.deviceIdentityProvider,
            onDismiss = { viewModel.openFullAvatar(false) }
        )
    }

    // Give nickname dialog (never alters real name)
    if (state.isNicknameDialogOpen && activeProfile != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissNicknameDialog,
            containerColor = colors.cardBackground,
            title = {
                Text(stringResource(R.string.uprof_give_nickname), color = colors.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.nicknameDraft,
                        onValueChange = viewModel::onNicknameDraftChanged,
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.uprof_nickname_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("nickname_input_field")
                    )
                    Text(
                        text = stringResource(R.string.uprof_nickname_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = viewModel::saveNickname,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentCrimson),
                    modifier = Modifier.testTag("nickname_save_btn")
                ) {
                    Text(stringResource(R.string.profile_save), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissNicknameDialog) {
                    Text(stringResource(R.string.profile_crop_cancel), color = colors.textSecondary)
                }
            }
        )
    }

    // Block confirmation dialog
    if (state.isBlockConfirmOpen && activeProfile != null) {
        AlertDialog(
            onDismissRequest = { viewModel.openBlockConfirm(false) },
            containerColor = colors.cardBackground,
            title = {
                Text(
                    text = stringResource(R.string.uprof_block_confirm_title, activeProfile.displayName),
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.uprof_block_confirm_body),
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmBlockUser(onUserBlocked) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentCrimson),
                    modifier = Modifier.testTag("block_confirm_btn")
                ) {
                    Text(stringResource(R.string.uprof_block_action), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.openBlockConfirm(false) }) {
                    Text(stringResource(R.string.profile_crop_cancel), color = colors.textSecondary)
                }
            }
        )
    }

    // Message / Subscribe Coming soon modal
    val comingTitle = state.comingSoonModalTitle
    if (!comingTitle.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = { viewModel.openComingSoon(null) },
            containerColor = colors.cardBackground,
            title = {
                Text(comingTitle, color = colors.textPrimary)
            },
            text = {
                Text(stringResource(R.string.coming_soon_title), color = colors.textSecondary)
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.openComingSoon(null) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentCrimson)
                ) {
                    Text(stringResource(R.string.uprof_report_done), color = Color.White)
                }
            }
        )
    }

    // Followers / Following / Subscribers privacy-aware bottom sheet
    if (state.connectionsModal.open) {
        ConnectionsListBottomSheet(
            modal = state.connectionsModal,
            bearerToken = state.bearerToken,
            deviceIdentityProvider = viewModel.deviceIdentityProvider,
            onDismiss = viewModel::closeConnectionsList,
            onSelectUser = { selected ->
                viewModel.closeConnectionsList()
                onNavigateToUser(selected)
            }
        )
    }

    // Multistep Report sheet
    if (state.reportFlow.open) {
        MultistepReportSheet(
            flow = state.reportFlow,
            onSelectReason = viewModel::selectReportReason,
            onAdvanceToDetails = viewModel::advanceReportToDetails,
            onBack = viewModel::backReportStep,
            onDetailsChanged = viewModel::onReportDetailsChanged,
            onSubmit = viewModel::submitReport,
            onClose = viewModel::closeReportFlow
        )
    }
}

@Composable
private fun PublicProfileCoverBanner(
    userId: String,
    backgroundUrls: List<String>,
    bearerToken: String?,
    deviceIdentityProvider: DeviceIdentityProvider,
    bottomCurveColor: Color
) {
    val context = LocalContext.current
    var activeIndex by remember(backgroundUrls) { mutableIntStateOf(0) }

    LaunchedEffect(backgroundUrls) {
        activeIndex = 0
        if (backgroundUrls.size > 1) {
            while (true) {
                delay(5000L)
                activeIndex = (activeIndex + 1) % backgroundUrls.size
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(198.dp)
    ) {
        if (backgroundUrls.isEmpty()) {
            SunsetLakeCoverCanvas(modifier = Modifier.fillMaxSize())
        } else {
            val safeIdx = activeIndex.coerceIn(0, backgroundUrls.lastIndex)
            Crossfade(
                targetState = backgroundUrls[safeIdx],
                animationSpec = tween(durationMillis = 700),
                modifier = Modifier.fillMaxSize(),
                label = "public_profile_bg_5s"
            ) { url ->
                val bmp by produceState<Bitmap?>(initialValue = null, key1 = userId, key2 = url, key3 = bearerToken) {
                    value = CommunityAvatarLoader.loadBackground(
                        context = context,
                        userId = userId,
                        backgroundPathOrUrl = url,
                        bearerToken = bearerToken,
                        deviceIdentityProvider = deviceIdentityProvider
                    )
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    SunsetLakeCoverCanvas(modifier = Modifier.fillMaxSize())
                }
            }
        }

        // Smooth curved hill cutout at bottom of cover matching uploaded photo
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .align(Alignment.BottomCenter)
        ) {
            val w = size.width
            val h = size.height
            val curve = Path().apply {
                moveTo(0f, h)
                lineTo(0f, h * 0.72f)
                cubicTo(w * 0.32f, h * 0.15f, w * 0.72f, 0f, w, h * 0.42f)
                lineTo(w, h)
                close()
            }
            drawPath(curve, color = bottomCurveColor)
        }
    }
}

@Composable
private fun SunsetLakeCoverCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF8E24AA),
                    Color(0xFFE91E63),
                    Color(0xFFFF8F00),
                    Color(0xFF4A148C)
                )
            )
        )
        drawCircle(
            color = Color(0xFFFFEE58),
            radius = w * 0.12f,
            center = Offset(w * 0.48f, h * 0.48f)
        )
        val mountain = Path().apply {
            moveTo(0f, h * 0.70f)
            lineTo(w * 0.22f, h * 0.44f)
            lineTo(w * 0.48f, h * 0.68f)
            lineTo(w * 0.76f, h * 0.36f)
            lineTo(w, h * 0.56f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(mountain, color = Color(0xFF1D243B))
    }
}

@Composable
private fun PublicProfileAvatarRing(
    userId: String,
    displayName: String,
    avatarUrl: String?,
    bearerToken: String?,
    deviceIdentityProvider: DeviceIdentityProvider,
    ringColor: Color,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "D"
    val avatarBmp by produceState<Bitmap?>(initialValue = null, key1 = userId, key2 = avatarUrl, key3 = bearerToken) {
        value = CommunityAvatarLoader.loadAvatar(
            context = context,
            userId = userId,
            avatarPathOrUrl = avatarUrl,
            bearerToken = bearerToken,
            deviceIdentityProvider = deviceIdentityProvider
        )
    }

    Box(
        modifier = Modifier
            .size(106.dp)
            .shadow(8.dp, CircleShape)
            .clip(CircleShape)
            .background(ringColor)
            .padding(4.dp)
            .clip(CircleShape)
            .background(Color(0xFFC81018))
            .clickable(onClick = onClick)
            .testTag("user_profile_avatar_ring"),
        contentAlignment = Alignment.Center
    ) {
        if (avatarBmp != null) {
            Image(
                bitmap = avatarBmp!!.asImageBitmap(),
                contentDescription = stringResource(R.string.cd_avatar_full),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initial,
                color = Color.White,
                fontSize = 38.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = PlusJakartaSansFamily
            )
        }
    }
}

@Composable
private fun StatCounterColumn(
    count: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDevHubColors.current
    val compact = remember(count) { NativeCoreBridge.formatCompactCount(count) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = compact,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = PlusJakartaSansFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp
            ),
            color = colors.textPrimary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            color = colors.textSecondary
        )
    }
}

@Composable
private fun ClapperboardComingSoonHero() {
    val colors = LocalDevHubColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 14.dp)
            .testTag("user_profile_coming_soon_hero"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Stylized 3D clapperboard illustration matching uploaded reference
        Canvas(modifier = Modifier.size(width = 160.dp, height = 112.dp)) {
            val w = size.width
            val h = size.height

            // Soft crimson shadow ellipse
            drawOval(
                color = Color(0x1EE51A24),
                topLeft = Offset(w * 0.18f, h * 0.84f),
                size = Size(w * 0.64f, h * 0.14f)
            )

            // Decorative crimson confetti ticks
            drawLine(Color(0xFFE51A24), Offset(w * 0.08f, h * 0.36f), Offset(w * 0.16f, h * 0.44f), strokeWidth = 4.dp.toPx())
            drawLine(Color(0xFFE51A24), Offset(w * 0.06f, h * 0.56f), Offset(w * 0.15f, h * 0.54f), strokeWidth = 4.dp.toPx())
            drawLine(Color(0xFFE51A24), Offset(w * 0.85f, h * 0.44f), Offset(w * 0.94f, h * 0.36f), strokeWidth = 4.dp.toPx())
            drawLine(Color(0xFFE51A24), Offset(w * 0.86f, h * 0.56f), Offset(w * 0.95f, h * 0.58f), strokeWidth = 4.dp.toPx())

            // Main dark slate clapperboard body
            val bodyTop = h * 0.32f
            val bodyW = w * 0.48f
            val bodyH = h * 0.52f
            val bodyLeft = (w - bodyW) / 2f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF282C38), Color(0xFF151820))
                ),
                topLeft = Offset(bodyLeft, bodyTop),
                size = Size(bodyW, bodyH),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            )

            // Tilted clapper top arm
            rotate(degrees = -12f, pivot = Offset(bodyLeft, bodyTop)) {
                drawRoundRect(
                    color = Color(0xFF222630),
                    topLeft = Offset(bodyLeft, bodyTop - h * 0.15f),
                    size = Size(bodyW, h * 0.14f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                for (i in 0 until 3) {
                    val sx = bodyLeft + (i * bodyW * 0.30f) + bodyW * 0.10f
                    drawLine(
                        color = Color(0xFFE5E7EB),
                        start = Offset(sx, bodyTop - h * 0.15f),
                        end = Offset(sx + 6.dp.toPx(), bodyTop - 1.dp.toPx()),
                        strokeWidth = 6.dp.toPx()
                    )
                }
            }

            // Crimson Play triangle in center
            val cx = w * 0.50f
            val cy = bodyTop + bodyH * 0.52f
            val playPath = Path().apply {
                moveTo(cx - 8.dp.toPx(), cy - 10.dp.toPx())
                lineTo(cx + 12.dp.toPx(), cy)
                lineTo(cx - 8.dp.toPx(), cy + 10.dp.toPx())
                close()
            }
            drawPath(playPath, color = Color(0xFFEF1E28))
        }

        Text(
            text = stringResource(R.string.uprof_coming_hero_title),
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = PlusJakartaSansFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp
            ),
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )

        Surface(
            shape = RoundedCornerShape(50),
            color = colors.accentCrimson,
            modifier = Modifier.shadow(8.dp, RoundedCornerShape(50), spotColor = colors.accentCrimson)
        ) {
            Text(
                text = stringResource(R.string.uprof_coming_soon_caps),
                color = Color.White,
                fontFamily = PlusJakartaSansFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 9.dp)
            )
        }

        Text(
            text = stringResource(R.string.uprof_coming_hero_sub),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )

        Row(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HorizontalDivider(modifier = Modifier.weight(1f), color = colors.cardBorder)
            Icon(
                imageVector = LucideIcons.Heart,
                contentDescription = null,
                tint = colors.accentCrimson,
                modifier = Modifier.size(16.dp)
            )
            HorizontalDivider(modifier = Modifier.weight(1f), color = colors.cardBorder)
        }
    }
}

@Composable
private fun FullScreenAvatarDialog(
    profile: PublicUserProfileDto,
    bearerToken: String?,
    deviceIdentityProvider: DeviceIdentityProvider,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val avatarBmp by produceState<Bitmap?>(initialValue = null, key1 = profile.userId, key2 = profile.avatarUrl) {
        value = CommunityAvatarLoader.loadAvatar(
            context = context,
            userId = profile.userId,
            avatarPathOrUrl = profile.avatarUrl,
            bearerToken = bearerToken,
            deviceIdentityProvider = deviceIdentityProvider
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xEE090A0D))
                .clickable(onClick = onDismiss)
                .testTag("full_screen_avatar_dialog")
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF1F2229),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(18.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(LucideIcons.X, stringResource(R.string.cd_close_sheet), tint = Color.White)
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(280.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFC81018))
                        .border(3.dp, Color.White.copy(alpha = 0.85f), CircleShape),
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
                            text = profile.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "D",
                            color = Color.White,
                            fontSize = 84.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Text(
                    text = profile.displayName,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
                Text(
                    text = "@${profile.username}",
                    color = Color(0xFFB4B6C0),
                    fontSize = 14.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectionsListBottomSheet(
    modal: ConnectionsModalState,
    bearerToken: String?,
    deviceIdentityProvider: DeviceIdentityProvider,
    onDismiss: () -> Unit,
    onSelectUser: (CommunityUserDto) -> Unit
) {
    val colors = LocalDevHubColors.current
    val title = stringResource(
        when (modal.type) {
            ProfileConnectionType.Followers -> R.string.profile_followers
            ProfileConnectionType.Following -> R.string.profile_following
            ProfileConnectionType.Subscribers -> R.string.uprof_subscribers
        }
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.cardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
                .testTag("connections_list_sheet")
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(12.dp))

            when {
                modal.isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = colors.accentCrimson)
                    }
                }
                !modal.allowed -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(LucideIcons.Lock, null, tint = colors.accentCrimson, modifier = Modifier.size(30.dp))
                        Text(
                            text = stringResource(R.string.uprof_list_private),
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                modal.users.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(stringResource(R.string.uprof_list_empty), color = colors.textSecondary)
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(modal.users, key = { it.userId }) { user ->
                            ConnectionUserRow(
                                user = user,
                                bearerToken = bearerToken,
                                deviceIdentityProvider = deviceIdentityProvider,
                                onClick = { onSelectUser(user) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionUserRow(
    user: CommunityUserDto,
    bearerToken: String?,
    deviceIdentityProvider: DeviceIdentityProvider,
    onClick: () -> Unit
) {
    val colors = LocalDevHubColors.current
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(initialValue = null, key1 = user.userId, key2 = user.avatarUrl) {
        value = CommunityAvatarLoader.loadAvatar(
            context = context,
            userId = user.userId,
            avatarPathOrUrl = user.avatarUrl,
            bearerToken = bearerToken,
            deviceIdentityProvider = deviceIdentityProvider
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.chipContainer,
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.accentCrimson),
                contentAlignment = Alignment.Center
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp!!.asImageBitmap(),
                        contentDescription = user.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = user.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "D",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(user.displayName, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1)
                Text("@${user.username}", fontSize = 13.sp, color = colors.textSecondary, maxLines = 1)
            }
            Icon(LucideIcons.ChevronRight, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MultistepReportSheet(
    flow: ReportFlowState,
    onSelectReason: (String) -> Unit,
    onAdvanceToDetails: () -> Unit,
    onBack: () -> Unit,
    onDetailsChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalDevHubColors.current
    val reasons = listOf(
        "spam" to "Spam or bot behavior",
        "harassment" to "Harassment or bullying",
        "impersonation" to "Impersonation",
        "inappropriate" to "Inappropriate content",
        "scam" to "Scam or phishing",
        "other" to "Other issue"
    )

    ModalBottomSheet(
        onDismissRequest = onClose,
        containerColor = colors.cardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
                .testTag("multistep_report_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (flow.step) {
                ReportStep.SelectReason -> {
                    Text(
                        text = stringResource(R.string.uprof_report_step1_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    reasons.forEach { (key, label) ->
                        val selected = flow.selectedReason == key
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) colors.accentCrimson.copy(alpha = 0.14f) else colors.chipContainer,
                            border = BorderStroke(
                                1.dp,
                                if (selected) colors.accentCrimson else colors.cardBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectReason(key) }
                                .testTag("report_reason_$key")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(label, color = colors.textPrimary, fontWeight = FontWeight.Medium)
                                if (selected) {
                                    Icon(LucideIcons.Check, null, tint = colors.accentCrimson, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    Button(
                        onClick = onAdvanceToDetails,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentCrimson),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("report_step1_next_btn")
                    ) {
                        Text(stringResource(R.string.uprof_report_next), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                ReportStep.AddDetails -> {
                    Text(
                        text = stringResource(R.string.uprof_report_step2_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    OutlinedTextField(
                        value = flow.details,
                        onValueChange = onDetailsChanged,
                        minLines = 3,
                        maxLines = 5,
                        placeholder = { Text(stringResource(R.string.uprof_report_details_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("report_details_input")
                    )
                    if (!flow.errorMessage.isNullOrBlank()) {
                        Text(flow.errorMessage, color = colors.accentCrimson, fontSize = 13.sp)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onBack,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Text(stringResource(R.string.cd_back), color = colors.textPrimary)
                        }
                        Button(
                            onClick = onSubmit,
                            enabled = !flow.isSubmitting,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentCrimson),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("report_submit_btn")
                        ) {
                            Text(stringResource(R.string.uprof_report_submit), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                ReportStep.Submitted -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                            .testTag("report_submitted_state"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(DevHubPalette.SuccessGreen.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(LucideIcons.Check, null, tint = DevHubPalette.SuccessGreen, modifier = Modifier.size(28.dp))
                        }
                        Text(
                            text = stringResource(R.string.uprof_report_submitted_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (flow.syncedOnline) {
                                stringResource(R.string.uprof_report_submitted_sub, flow.submittedRefId)
                            } else {
                                stringResource(R.string.uprof_report_queued_sub, flow.submittedRefId)
                            },
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onClose,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentCrimson),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("report_done_btn")
                        ) {
                            Text(stringResource(R.string.uprof_report_done), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserProfileSkeleton(onNavigateBack: () -> Unit) {
    val colors = LocalDevHubColors.current
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(198.dp)
                .background(colors.chipBorder.copy(alpha = 0.4f))
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0x88111318),
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(14.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onNavigateBack)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(LucideIcons.ChevronLeft, stringResource(R.string.cd_back), tint = Color.White)
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.5f)
                    .height(22.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.chipBorder.copy(alpha = 0.45f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.32f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.chipBorder.copy(alpha = 0.35f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.chipBorder.copy(alpha = 0.3f))
            )
        }
    }
}

@Composable
private fun UserProfileErrorBox(
    icon: ImageVector,
    title: String,
    showRetry: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit
) {
    val colors = LocalDevHubColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = colors.cardBackground,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier
                .statusBarsPadding()
                .size(42.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack)
                .align(Alignment.TopStart)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(LucideIcons.ChevronLeft, stringResource(R.string.cd_back), tint = colors.textPrimary)
            }
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.cardBackground,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .align(Alignment.Center)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(icon, title, tint = colors.accentCrimson, modifier = Modifier.size(34.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, textAlign = TextAlign.Center)
                if (showRetry) {
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentCrimson)
                    ) {
                        Text(stringResource(R.string.comm_retry), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
