package com.developersforrum.company.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.developersforrum.company.app.security.UserProfileRecord
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.LocalDevHubColors
import com.developersforrum.company.app.ui.theme.PlusJakartaSansFamily
import com.developersforrum.company.app.ui.viewmodel.CommunityViewModel
import com.developersforrum.company.app.ui.viewmodel.CreatePostViewModel
import com.developersforrum.company.app.ui.viewmodel.ProfileViewModel
import com.developersforrum.company.app.ui.viewmodel.SettingsViewModel
import com.developersforrum.company.app.ui.viewmodel.UserProfileViewModel
import com.example.R

private enum class HomeBottomTab {
    Home,
    Communities,
    Post,
    Chats,
    Profile
}

private enum class HomeDestination {
    Home,
    Communities,
    Post,
    Chats,
    Profile,
    Search,
    Notifications,
    Clips
}

@Composable
fun DevHubHomeScreen(
    profileViewModel: ProfileViewModel,
    settingsViewModel: SettingsViewModel,
    communityViewModel: CommunityViewModel,
    userProfileViewModel: UserProfileViewModel,
    createPostViewModel: CreatePostViewModel,
    openProfileSignal: Int = 0,
    deepLinkTargetUsername: String? = null,
    onLogOut: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalDevHubColors.current
    val profileState by profileViewModel.uiState.collectAsStateWithLifecycle()
    val categories = listOf(
        stringResource(R.string.cat_all),
        stringResource(R.string.cat_web_dev),
        stringResource(R.string.cat_mobile_dev),
        stringResource(R.string.cat_python),
        stringResource(R.string.cat_ai),
        stringResource(R.string.cat_data_science)
    )

    var selectedTab by remember { mutableStateOf(HomeBottomTab.Home) }
    var activeDestination by remember { mutableStateOf(HomeDestination.Home) }
    var selectedCategoryIndex by remember { mutableIntStateOf(0) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var isViewingUserProfile by remember { mutableStateOf(false) }
    var isCreatingPost by remember { mutableStateOf(false) }

    LaunchedEffect(openProfileSignal) {
        if (openProfileSignal > 0) {
            showSettingsScreen = false
            val ownerUsername = profileState.profile?.username
            val target = deepLinkTargetUsername?.trim()?.takeIf { it.isNotBlank() }
            if (target == null || (ownerUsername != null && target.equals(ownerUsername, ignoreCase = true))) {
                isViewingUserProfile = false
                selectedTab = HomeBottomTab.Profile
                activeDestination = HomeDestination.Profile
            } else {
                isViewingUserProfile = true
                userProfileViewModel.openByUsername(target)
            }
        }
    }

    if (showSettingsScreen) {
        val currentProfile = profileState.profile ?: UserProfileRecord(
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
        SettingsScreen(
            settingsViewModel = settingsViewModel,
            profile = currentProfile,
            onCloseSettings = {
                settingsViewModel.resetToRoot()
                showSettingsScreen = false
                communityViewModel.refreshUsers(isPullToRefresh = false)
            },
            onLogOut = {
                settingsViewModel.resetToRoot()
                showSettingsScreen = false
                isViewingUserProfile = false
                onLogOut()
            },
            modifier = modifier
        )
        return
    }

    if (isViewingUserProfile) {
        UserProfileScreen(
            viewModel = userProfileViewModel,
            onNavigateBack = { isViewingUserProfile = false },
            onNavigateToUser = { targetUser ->
                val ownUsername = profileState.profile?.username
                if (ownUsername != null && targetUser.username.equals(ownUsername, ignoreCase = true)) {
                    isViewingUserProfile = false
                    selectedTab = HomeBottomTab.Profile
                    activeDestination = HomeDestination.Profile
                } else {
                    userProfileViewModel.openByUser(targetUser)
                }
            },
            onUserBlocked = {
                isViewingUserProfile = false
                communityViewModel.refreshUsers(isPullToRefresh = false)
                settingsViewModel.syncWhenAuthenticated()
            },
            modifier = modifier
        )
        return
    }

    if (isCreatingPost) {
        CreatePostScreen(
            viewModel = createPostViewModel,
            ownerProfile = profileState.profile,
            onBack = { isCreatingPost = false },
            onPostPublished = { _ ->
                isCreatingPost = false
            },
            modifier = modifier
        )
        return
    }

    BackHandler(enabled = activeDestination != HomeDestination.Home || selectedCategoryIndex != 0) {
        selectedTab = HomeBottomTab.Home
        activeDestination = HomeDestination.Home
        selectedCategoryIndex = 0
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (activeDestination != HomeDestination.Profile &&
                activeDestination != HomeDestination.Communities
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.background)
                        .statusBarsPadding()
                ) {
                    DevHubHomeTopBar(
                        onSearchClick = { activeDestination = HomeDestination.Search },
                        onNotificationsClick = { activeDestination = HomeDestination.Notifications },
                        onClipsClick = { activeDestination = HomeDestination.Clips }
                    )

                    CategoryFilterBar(
                        categories = categories,
                        selectedIndex = selectedCategoryIndex,
                        onSelectCategory = { index ->
                            selectedCategoryIndex = index
                            selectedTab = HomeBottomTab.Home
                            activeDestination = HomeDestination.Home
                        },
                        onMoreClick = {
                            selectedCategoryIndex = (selectedCategoryIndex + 1) % categories.size
                            selectedTab = HomeBottomTab.Home
                            activeDestination = HomeDestination.Home
                        }
                    )
                }
            }
        },
        bottomBar = {
            DevHubBottomBar(
                selectedTab = selectedTab,
                onSelectTab = { tab ->
                    if (tab == HomeBottomTab.Post) {
                        isCreatingPost = true
                    } else {
                        selectedTab = tab
                        activeDestination = when (tab) {
                            HomeBottomTab.Home -> HomeDestination.Home
                            HomeBottomTab.Communities -> HomeDestination.Communities
                            HomeBottomTab.Post -> HomeDestination.Post
                            HomeBottomTab.Chats -> HomeDestination.Chats
                            HomeBottomTab.Profile -> HomeDestination.Profile
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        when (activeDestination) {
            HomeDestination.Profile -> {
                OwnerProfileScreen(
                    viewModel = profileViewModel,
                    onOpenSettings = {
                        settingsViewModel.resetToRoot()
                        settingsViewModel.syncWhenAuthenticated()
                        showSettingsScreen = true
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding())
                )
            }
            HomeDestination.Communities -> {
                CommunityScreen(
                    viewModel = communityViewModel,
                    onUserClick = { user ->
                        val ownUsername = profileState.profile?.username
                        if (ownUsername != null && user.username.equals(ownUsername, ignoreCase = true)) {
                            selectedTab = HomeBottomTab.Profile
                            activeDestination = HomeDestination.Profile
                        } else {
                            userProfileViewModel.openByUser(user)
                            isViewingUserProfile = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding())
                )
            }
            else -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                val (label, icon) = when (activeDestination) {
                    HomeDestination.Home -> {
                        val cat = categories[selectedCategoryIndex]
                        val title = if (selectedCategoryIndex == 0) {
                            stringResource(R.string.nav_home)
                        } else {
                            cat
                        }
                        title to LucideIcons.Home
                    }
                    HomeDestination.Communities -> stringResource(R.string.nav_communities) to LucideIcons.Users
                    HomeDestination.Post -> stringResource(R.string.nav_post) to LucideIcons.Plus
                    HomeDestination.Chats -> stringResource(R.string.nav_chats) to LucideIcons.MessageCircle
                    HomeDestination.Profile -> stringResource(R.string.nav_profile) to LucideIcons.User
                    HomeDestination.Search -> stringResource(R.string.top_search) to LucideIcons.Search
                    HomeDestination.Notifications -> stringResource(R.string.top_notifications) to LucideIcons.Bell
                    HomeDestination.Clips -> stringResource(R.string.top_clips) to LucideIcons.Clapperboard
                }

                ComingSoonStateCard(
                    sectionLabel = label,
                    icon = icon
                )
            }
        }
        }
    }
}

@Composable
private fun DevHubHomeTopBar(
    onSearchClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onClipsClick: () -> Unit
) {
    val colors = LocalDevHubColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.testTag("home_brand_header")
        ) {
            HomeCodeLogoMark(
                tint = colors.accentCrimson,
                modifier = Modifier.size(width = 34.dp, height = 26.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = colors.brandDevText)) {
                        append(stringResource(R.string.brand_dev))
                    }
                    withStyle(SpanStyle(color = colors.brandHubText)) {
                        append(stringResource(R.string.brand_hub))
                    }
                },
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = PlusJakartaSansFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 24.sp,
                    letterSpacing = (-0.5).sp
                )
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TopBarActionCircle(
                icon = LucideIcons.Search,
                tint = colors.textPrimary,
                contentDescription = stringResource(R.string.top_search),
                onClick = onSearchClick,
                modifier = Modifier.testTag("top_search_button")
            )

            Box(contentAlignment = Alignment.TopEnd) {
                TopBarActionCircle(
                    icon = LucideIcons.Bell,
                    tint = colors.textPrimary,
                    contentDescription = stringResource(R.string.top_notifications),
                    onClick = onNotificationsClick,
                    modifier = Modifier.testTag("top_notifications_button")
                )
                Box(
                    modifier = Modifier
                        .offset(x = (-2).dp, y = 2.dp)
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(colors.accentCrimson),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "3",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            TopBarActionCircle(
                icon = LucideIcons.Clapperboard,
                tint = colors.accentCrimson,
                contentDescription = stringResource(R.string.top_clips),
                onClick = onClipsClick,
                modifier = Modifier.testTag("top_clips_button")
            )
        }
    }
}

@Composable
private fun HomeCodeLogoMark(
    tint: Color,
    modifier: Modifier = Modifier
) {
    val cd = stringResource(R.string.cd_brand_logo)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

        val left = Path().apply {
            moveTo(w * 0.27f, h * 0.22f)
            lineTo(w * 0.06f, h * 0.50f)
            lineTo(w * 0.27f, h * 0.78f)
        }
        val right = Path().apply {
            moveTo(w * 0.73f, h * 0.22f)
            lineTo(w * 0.94f, h * 0.50f)
            lineTo(w * 0.73f, h * 0.78f)
        }
        val slash = Path().apply {
            moveTo(w * 0.58f, h * 0.12f)
            lineTo(w * 0.42f, h * 0.88f)
        }
        drawPath(left, color = tint, style = stroke)
        drawPath(right, color = tint, style = stroke)
        drawPath(slash, color = tint, style = stroke)
    }
}

@Composable
private fun TopBarActionCircle(
    icon: ImageVector,
    tint: Color,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDevHubColors.current
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(42.dp)
            .clip(CircleShape)
            .background(colors.iconCircleContainer)
            .border(1.dp, colors.iconCircleBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun CategoryFilterBar(
    categories: List<String>,
    selectedIndex: Int,
    onSelectCategory: (Int) -> Unit,
    onMoreClick: () -> Unit
) {
    val colors = LocalDevHubColors.current

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 10.dp)
            .testTag("top_category_bar"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(categories) { index, label ->
            val selected = index == selectedIndex
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (selected) colors.chipSelected else colors.chipContainer,
                border = if (selected) null else BorderStroke(1.dp, colors.chipBorder),
                modifier = Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onSelectCategory(index) }
                    .testTag("category_chip_$index")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 13.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) Color.White else colors.chipText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        item {
            Surface(
                shape = CircleShape,
                color = colors.chipContainer,
                border = BorderStroke(1.dp, colors.chipBorder),
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMoreClick)
                    .testTag("category_more_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = LucideIcons.ChevronRight,
                        contentDescription = stringResource(R.string.cd_more_categories),
                        tint = colors.chipText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ComingSoonStateCard(
    sectionLabel: String,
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
            .testTag("coming_soon_card")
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
                    contentDescription = sectionLabel,
                    tint = colors.accentCrimson,
                    modifier = Modifier.size(26.dp)
                )
            }

            Text(
                text = sectionLabel,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )

            Text(
                text = stringResource(R.string.coming_soon_title),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun DevHubBottomBar(
    selectedTab: HomeBottomTab,
    onSelectTab: (HomeBottomTab) -> Unit
) {
    val colors = LocalDevHubColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bottomBarBackground)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = colors.bottomBarBorder)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            BottomNavItem(
                label = stringResource(R.string.nav_home),
                icon = if (selectedTab == HomeBottomTab.Home) LucideIcons.HomeFilled else LucideIcons.Home,
                selected = selectedTab == HomeBottomTab.Home,
                onClick = { onSelectTab(HomeBottomTab.Home) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_home_button")
            )

            BottomNavItem(
                label = stringResource(R.string.nav_communities),
                icon = LucideIcons.Users,
                selected = selectedTab == HomeBottomTab.Communities,
                onClick = { onSelectTab(HomeBottomTab.Communities) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_communities_button")
            )

            // Center raised crimson '+' Post action matching reference screenshot
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectTab(HomeBottomTab.Post) }
                    .minimumInteractiveComponentSize()
                    .padding(vertical = 2.dp)
                    .testTag("nav_post_button"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(8.dp, CircleShape, spotColor = colors.accentCrimson)
                        .clip(CircleShape)
                        .background(colors.accentCrimson),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = LucideIcons.Plus,
                        contentDescription = stringResource(R.string.nav_post),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.nav_post),
                    fontSize = 11.5.sp,
                    fontWeight = if (selectedTab == HomeBottomTab.Post) FontWeight.Bold else FontWeight.Medium,
                    color = if (selectedTab == HomeBottomTab.Post) colors.accentCrimson else colors.textSecondary,
                    maxLines = 1
                )
            }

            BottomNavItem(
                label = stringResource(R.string.nav_chats),
                icon = LucideIcons.MessageCircle,
                selected = selectedTab == HomeBottomTab.Chats,
                badgeCount = 2,
                onClick = { onSelectTab(HomeBottomTab.Chats) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_chats_button")
            )

            BottomNavItem(
                label = stringResource(R.string.nav_profile),
                icon = LucideIcons.User,
                selected = selectedTab == HomeBottomTab.Profile,
                onClick = { onSelectTab(HomeBottomTab.Profile) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_profile_button")
            )
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int? = null
) {
    val colors = LocalDevHubColors.current
    val tint = if (selected) colors.accentCrimson else colors.textSecondary

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(23.dp)
            )
            if (badgeCount != null && badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .offset(x = 7.dp, y = (-5).dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(colors.accentCrimson),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeCount.toString(),
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
