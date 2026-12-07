package com.developersforrum.company.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.data.remote.dto.CommunityUserDto
import com.developersforrum.company.app.media.CommunityAvatarLoader
import com.developersforrum.company.app.security.DeviceIdentityProvider
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.DevHubPalette
import com.developersforrum.company.app.ui.theme.LocalDevHubColors
import com.developersforrum.company.app.ui.theme.PlusJakartaSansFamily
import com.developersforrum.company.app.ui.viewmodel.CommunityQuickFilter
import com.developersforrum.company.app.ui.viewmodel.CommunitySortMode
import com.developersforrum.company.app.ui.viewmodel.CommunityTab
import com.developersforrum.company.app.ui.viewmodel.CommunityUiState
import com.developersforrum.company.app.ui.viewmodel.CommunityViewModel
import com.example.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityScreen(
    viewModel: CommunityViewModel,
    onUserClick: (CommunityUserDto) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDevHubColors.current

    LaunchedEffect(Unit) {
        viewModel.ensureLoaded()
    }

    val displayedUsers = remember(
        state.allUsers,
        state.blockedUserIds,
        state.activeTab,
        state.searchQuery,
        state.sortMode,
        state.quickFilter
    ) {
        viewModel.filteredAndSortedUsers(state)
    }

    var sortMenuExpanded by remember { mutableStateOf(false) }
    var filterMenuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("community_screen_root")
    ) {
        // Subtle ambient crimson corner glow matching reference dark/light feel
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .align(Alignment.TopCenter)
        ) {
            val w = size.width
            val h = size.height
            val glow = Path().apply {
                moveTo(0f, 0f)
                lineTo(w * 0.55f, 0f)
                cubicTo(w * 0.34f, h * 0.45f, w * 0.16f, h * 0.30f, 0f, h * 0.72f)
                close()
            }
            drawPath(
                path = glow,
                brush = Brush.radialGradient(
                    colors = listOf(
                        DevHubPalette.CrimsonBright.copy(alpha = if (colors.isDark) 0.14f else 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(0f, 0f),
                    radius = w * 0.65f
                )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
            ) {
                // 5 top category tiles: All, Followers, Following, Groups, Channels
                CommunityCategoryTilesRow(
                    activeTab = state.activeTab,
                    onSelectTab = viewModel::selectTab
                )

                // Search bar + filter sliders button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.chipContainer,
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("community_search_box")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = LucideIcons.Search,
                                contentDescription = stringResource(R.string.top_search),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (state.searchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.comm_search_hint),
                                        color = colors.textSecondary,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = state.searchQuery,
                                    onValueChange = viewModel::onSearchQueryChanged,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = colors.textPrimary,
                                        fontSize = 14.5.sp
                                    ),
                                    cursorBrush = SolidColor(colors.accentCrimson),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("community_search_input")
                                )
                            }
                            if (state.searchQuery.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable { viewModel.onSearchQueryChanged("") },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.X,
                                        contentDescription = stringResource(R.string.cd_close_sheet),
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    Box {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable { filterMenuExpanded = true }
                                .testTag("community_filter_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = LucideIcons.SlidersHorizontal,
                                contentDescription = stringResource(R.string.cd_comm_filter),
                                tint = if (state.quickFilter != CommunityQuickFilter.All) {
                                    colors.accentCrimson
                                } else {
                                    colors.textPrimary
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = filterMenuExpanded,
                            onDismissRequest = { filterMenuExpanded = false },
                            modifier = Modifier.background(colors.cardBackground)
                        ) {
                            listOf(
                                CommunityQuickFilter.All to stringResource(R.string.comm_tab_all),
                                CommunityQuickFilter.Friends to stringResource(R.string.comm_friends),
                                CommunityQuickFilter.FollowBack to stringResource(R.string.comm_follow_back)
                            ).forEach { (filter, label) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            color = if (state.quickFilter == filter) {
                                                colors.accentCrimson
                                            } else {
                                                colors.textPrimary
                                            },
                                            fontWeight = if (state.quickFilter == filter) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Medium
                                            }
                                        )
                                    },
                                    onClick = {
                                        filterMenuExpanded = false
                                        viewModel.selectQuickFilter(filter)
                                    }
                                )
                            }
                        }
                    }
                }

                // Section title + Sort by dropdown row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val sectionTitle = when (state.activeTab) {
                        CommunityTab.All -> stringResource(R.string.comm_discover_people)
                        CommunityTab.Followers -> stringResource(R.string.comm_tab_followers)
                        CommunityTab.Following -> stringResource(R.string.comm_tab_following)
                        CommunityTab.Groups -> stringResource(R.string.comm_tab_groups)
                        CommunityTab.Channels -> stringResource(R.string.comm_tab_channels)
                    }
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = PlusJakartaSansFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (state.activeTab != CommunityTab.Groups && state.activeTab != CommunityTab.Channels) {
                        Box {
                            val sortLabel = stringResource(
                                when (state.sortMode) {
                                    CommunitySortMode.Default -> R.string.comm_sort_default
                                    CommunitySortMode.NameAsc -> R.string.comm_sort_name
                                    CommunitySortMode.MutualFirst -> R.string.comm_sort_mutual
                                    CommunitySortMode.Newest -> R.string.comm_sort_newest
                                }
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { sortMenuExpanded = true }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                                    .testTag("community_sort_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${stringResource(R.string.comm_sort_prefix)} $sortLabel",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                    color = colors.textPrimary
                                )
                                Icon(
                                    imageVector = LucideIcons.ChevronDown,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false },
                                modifier = Modifier.background(colors.cardBackground)
                            ) {
                                listOf(
                                    CommunitySortMode.Default to stringResource(R.string.comm_sort_default),
                                    CommunitySortMode.NameAsc to stringResource(R.string.comm_sort_name),
                                    CommunitySortMode.MutualFirst to stringResource(R.string.comm_sort_mutual),
                                    CommunitySortMode.Newest to stringResource(R.string.comm_sort_newest)
                                ).forEach { (mode, label) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = label,
                                                color = if (state.sortMode == mode) {
                                                    colors.accentCrimson
                                                } else {
                                                    colors.textPrimary
                                                },
                                                fontWeight = if (state.sortMode == mode) {
                                                    FontWeight.Bold
                                                } else {
                                                    FontWeight.Medium
                                                }
                                            )
                                        },
                                        onClick = {
                                            sortMenuExpanded = false
                                            viewModel.selectSortMode(mode)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Error / offline cache status strip when applicable
                if (!state.errorBanner.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.accentCrimson.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, colors.accentCrimson.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .clickable(onClick = viewModel::clearErrorBanner)
                            .testTag("community_error_banner")
                    ) {
                        Text(
                            text = state.errorBanner.orEmpty(),
                            color = colors.accentCrimson,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                } else if (state.isOfflineWithCache && displayedUsers.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.chipContainer,
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = LucideIcons.WifiOff,
                                    contentDescription = stringResource(R.string.error_no_internet),
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.comm_offline_cached),
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.comm_retry),
                                color = colors.accentCrimson,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier
                                    .clickable { viewModel.refreshUsers(isPullToRefresh = true) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Tab Body
            if (state.activeTab == CommunityTab.Groups || state.activeTab == CommunityTab.Channels) {
                val (label, icon) = if (state.activeTab == CommunityTab.Groups) {
                    stringResource(R.string.comm_tab_groups) to LucideIcons.Users
                } else {
                    stringResource(R.string.comm_tab_channels) to LucideIcons.Send
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CommunityComingSoonCard(label = label, icon = icon)
                }
            } else {
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { viewModel.refreshUsers(isPullToRefresh = true) },
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxSize()
                        .testTag("community_pull_refresh")
                ) {
                    when {
                        state.isLoadingSkeleton -> {
                            CommunitySkeletonList()
                        }
                        state.isNoInternetEmpty && displayedUsers.isEmpty() -> {
                            CommunityInternetErrorState(
                                onRetry = { viewModel.refreshUsers(isPullToRefresh = false) }
                            )
                        }
                        displayedUsers.isEmpty() -> {
                            CommunityEmptyState(activeTab = state.activeTab)
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("community_users_list"),
                                contentPadding = PaddingValues(
                                    start = 14.dp,
                                    end = 14.dp,
                                    top = 4.dp,
                                    bottom = 24.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(displayedUsers, key = { it.userId }) { user ->
                                    CommunityUserRowCard(
                                        user = user,
                                        bearerToken = state.bearerToken,
                                        deviceIdentityProvider = viewModel.deviceIdentityProvider,
                                        isMutating = state.mutatingUserIds.contains(user.userId),
                                        onToggleFollow = { viewModel.toggleFollow(user) },
                                        onUserClick = { onUserClick(user) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommunityCategoryTilesRow(
    activeTab: CommunityTab,
    onSelectTab: (CommunityTab) -> Unit
) {
    val colors = LocalDevHubColors.current
    val items = listOf(
        Triple(CommunityTab.All, stringResource(R.string.comm_tab_all), LucideIcons.Users),
        Triple(CommunityTab.Followers, stringResource(R.string.comm_tab_followers), LucideIcons.Star),
        Triple(CommunityTab.Following, stringResource(R.string.comm_tab_following), LucideIcons.UserPlus),
        Triple(CommunityTab.Groups, stringResource(R.string.comm_tab_groups), LucideIcons.Users),
        Triple(CommunityTab.Channels, stringResource(R.string.comm_tab_channels), LucideIcons.Send)
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("community_top_tiles"),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (tab, label, icon) ->
            val selected = tab == activeTab
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selected) colors.accentCrimson else colors.cardBackground,
                border = if (selected) null else BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier
                    .weight(1f)
                    .height(62.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectTab(tab) }
                    .minimumInteractiveComponentSize()
                    .testTag("comm_tile_${tab.name.lowercase()}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (selected) Color.White else colors.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CommunityUserRowCard(
    user: CommunityUserDto,
    bearerToken: String?,
    deviceIdentityProvider: DeviceIdentityProvider,
    isMutating: Boolean,
    onToggleFollow: () -> Unit,
    onUserClick: () -> Unit
) {
    val colors = LocalDevHubColors.current
    val context = LocalContext.current
    val relationship = remember(user.iFollowThem, user.theyFollowMe, user.relationshipState) {
        if (user.relationshipState.isNotBlank()) {
            NativeCoreBridge.CommunityRelationship.fromWire(user.relationshipState)
        } else {
            NativeCoreBridge.CommunityRelationship.fromFlags(user.iFollowThem, user.theyFollowMe)
        }
    }

    val avatarBmp by produceState<Bitmap?>(
        initialValue = null,
        key1 = user.userId,
        key2 = user.avatarUrl,
        key3 = bearerToken
    ) {
        value = CommunityAvatarLoader.loadAvatar(
            context = context,
            userId = user.userId,
            avatarPathOrUrl = user.avatarUrl,
            bearerToken = bearerToken,
            deviceIdentityProvider = deviceIdentityProvider
        )
    }

    val initial = user.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "D"

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.cardBackground,
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onUserClick)
            .testTag("community_user_card_${user.userId}")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Subtle dark crimson sheen on bottom-left corner matching reference card texture
            if (colors.isDark) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x1EE51A24), Color.Transparent),
                            center = Offset(0f, size.height),
                            radius = size.height * 1.4f
                        )
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Circular owner avatar (no online dot/badge clutter, no bio)
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(colors.chipContainer)
                        .border(1.5.dp, colors.cardBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarBmp != null) {
                        Image(
                            bitmap = avatarBmp!!.asImageBitmap(),
                            contentDescription = user.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = initial,
                            color = colors.accentCrimson,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = PlusJakartaSansFamily
                        )
                    }
                }

                // Name + @username (no verification badge, no bio as requested)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = user.displayName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = PlusJakartaSansFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("community_user_name_${user.userId}")
                    )
                    Text(
                        text = "@${user.username}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("community_user_handle_${user.userId}")
                    )
                }

                // Follow / Follow Back / Following / Friends action pill
                FollowStateActionButton(
                    relationship = relationship,
                    isMutating = isMutating,
                    onClick = onToggleFollow,
                    testTag = "community_follow_btn_${user.userId}"
                )
            }
        }
    }
}

@Composable
private fun FollowStateActionButton(
    relationship: NativeCoreBridge.CommunityRelationship,
    isMutating: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = LocalDevHubColors.current

    val (bg, contentColor, border, icon, label) = when (relationship) {
        NativeCoreBridge.CommunityRelationship.NONE -> Quintuple(
            colors.accentCrimson,
            Color.White,
            null,
            LucideIcons.UserPlus,
            stringResource(R.string.comm_follow)
        )
        NativeCoreBridge.CommunityRelationship.FOLLOW_BACK -> Quintuple(
            colors.accentCrimson,
            Color.White,
            BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
            LucideIcons.UserPlus,
            stringResource(R.string.comm_follow_back)
        )
        NativeCoreBridge.CommunityRelationship.FOLLOWING -> Quintuple(
            colors.chipContainer,
            colors.textPrimary,
            BorderStroke(1.dp, colors.cardBorder),
            LucideIcons.UserCheck,
            stringResource(R.string.comm_following)
        )
        NativeCoreBridge.CommunityRelationship.FRIENDS -> Quintuple(
            DevHubPalette.SuccessGreen.copy(alpha = 0.16f),
            DevHubPalette.SuccessGreen,
            BorderStroke(1.dp, DevHubPalette.SuccessGreen.copy(alpha = 0.55f)),
            LucideIcons.Users,
            stringResource(R.string.comm_friends)
        )
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        border = border,
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(50))
            .clickable(enabled = !isMutating, onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                color = contentColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)

@Composable
private fun CommunitySkeletonList() {
    val colors = LocalDevHubColors.current
    val pulseTransition = rememberInfiniteTransition(label = "community_skeleton_pulse")
    val alpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    val shimmer = colors.chipBorder.copy(alpha = alpha)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("community_skeleton_list"),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(6) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.cardBackground,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(shimmer)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.58f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmer)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.38f)
                                .height(11.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmer)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(92.dp)
                            .height(38.dp)
                            .clip(RoundedCornerShape(50))
                            .background(shimmer)
                    )
                }
            }
        }
    }
}

@Composable
private fun CommunityInternetErrorState(onRetry: () -> Unit) {
    val colors = LocalDevHubColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
            .testTag("community_internet_error_state"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.cardBackground,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(colors.accentCrimson.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = LucideIcons.WifiOff,
                        contentDescription = stringResource(R.string.error_no_internet),
                        tint = colors.accentCrimson,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.error_no_internet),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentCrimson,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .height(46.dp)
                        .testTag("community_retry_button")
                ) {
                    Icon(
                        imageVector = LucideIcons.RefreshCw,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.comm_retry),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CommunityEmptyState(activeTab: CommunityTab) {
    val colors = LocalDevHubColors.current
    val msg = stringResource(
        when (activeTab) {
            CommunityTab.Followers -> R.string.comm_empty_followers
            CommunityTab.Following -> R.string.comm_empty_following
            else -> R.string.comm_empty_users
        }
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
            .testTag("community_empty_state"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.cardBackground,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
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
                        imageVector = LucideIcons.Users,
                        contentDescription = msg,
                        tint = colors.accentCrimson,
                        modifier = Modifier.size(25.dp)
                    )
                }
                Text(
                    text = msg,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
            }
        }
    }
}

@Composable
private fun CommunityComingSoonCard(
    label: String,
    icon: ImageVector
) {
    val colors = LocalDevHubColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.cardBackground,
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .testTag("community_coming_soon_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.accentCrimson.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = colors.accentCrimson,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
            Text(
                text = stringResource(R.string.coming_soon_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary
            )
        }
    }
}
