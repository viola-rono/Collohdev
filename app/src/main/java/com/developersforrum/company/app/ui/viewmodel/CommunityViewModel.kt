package com.developersforrum.company.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.data.remote.NetworkClientFactory
import com.developersforrum.company.app.data.remote.dto.CommunityUserDto
import com.developersforrum.company.app.data.repository.AuthenticationRepository
import com.developersforrum.company.app.data.repository.CommunityFetchOutcome
import com.developersforrum.company.app.data.repository.CommunityRepository
import com.developersforrum.company.app.data.repository.FollowToggleOutcome
import com.developersforrum.company.app.network.ConnectivityObserver
import com.developersforrum.company.app.security.DeviceIdentityProvider
import com.developersforrum.company.app.security.EncryptedCommunityVault
import com.developersforrum.company.app.security.EncryptedSessionVault
import com.developersforrum.company.app.security.EncryptedSettingsVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CommunityTab {
    All,
    Followers,
    Following,
    Groups,
    Channels
}

enum class CommunitySortMode(val wire: String) {
    Default("default"),
    NameAsc("name_asc"),
    MutualFirst("mutual_first"),
    Newest("newest")
}

enum class CommunityQuickFilter {
    All,
    Friends,
    FollowBack
}

data class CommunityUiState(
    val activeTab: CommunityTab = CommunityTab.All,
    val searchQuery: String = "",
    val sortMode: CommunitySortMode = CommunitySortMode.Default,
    val quickFilter: CommunityQuickFilter = CommunityQuickFilter.All,
    val allUsers: List<CommunityUserDto> = emptyList(),
    val blockedUserIds: Set<String> = emptySet(),
    val isLoadingSkeleton: Boolean = false,
    val isRefreshing: Boolean = false,
    val isNoInternetEmpty: Boolean = false,
    val isOfflineWithCache: Boolean = false,
    val errorBanner: String? = null,
    val bearerToken: String? = null,
    val pendingSyncCount: Int = 0,
    val mutatingUserIds: Set<String> = emptySet()
)

class CommunityViewModel(application: Application) : AndroidViewModel(application) {

    val deviceIdentityProvider = DeviceIdentityProvider(application)
    private val sessionVault = EncryptedSessionVault(application, deviceIdentityProvider)
    private val communityVault = EncryptedCommunityVault(application)
    private val settingsVault = EncryptedSettingsVault(application)
    private val connectivityObserver = ConnectivityObserver(application)
    private val api = NetworkClientFactory.createAuthApi(deviceIdentityProvider)
    private val authRepository = AuthenticationRepository(
        deviceIdentityProvider = deviceIdentityProvider,
        sessionVault = sessionVault,
        connectivityObserver = connectivityObserver,
        api = api
    )
    private val repository = CommunityRepository(
        context = application,
        communityVault = communityVault,
        connectivityObserver = connectivityObserver,
        authRepository = authRepository,
        api = api
    )

    private val _uiState = MutableStateFlow(CommunityUiState())
    val uiState: StateFlow<CommunityUiState> = _uiState.asStateFlow()

    private var initialLoaded = false

    init {
        viewModelScope.launch {
            repository.observeBundle().collect { bundle ->
                _uiState.update { state ->
                    state.copy(
                        allUsers = bundle.users,
                        pendingSyncCount = bundle.pendingMutations.size
                    )
                }
            }
        }
        viewModelScope.launch {
            settingsVault.bundleFlow.collect { settingsBundle ->
                val blocked = settingsBundle.blockedAccounts.map { it.blockedUserId }.toSet()
                _uiState.update { state -> state.copy(blockedUserIds = blocked) }
            }
        }
    }

    fun ensureLoaded() {
        if (!initialLoaded) {
            initialLoaded = true
            refreshUsers(isPullToRefresh = false)
        }
    }

    fun syncWhenAuthenticated() {
        if (!initialLoaded) {
            initialLoaded = true
            refreshUsers(isPullToRefresh = false)
        }
    }

    fun resetOnLogout() {
        initialLoaded = false
        _uiState.value = CommunityUiState()
        viewModelScope.launch {
            repository.clearCache()
        }
    }

    fun refreshUsers(isPullToRefresh: Boolean = true) {
        if (_uiState.value.isLoadingSkeleton || _uiState.value.isRefreshing) return
        viewModelScope.launch {
            val existingCache = repository.getCachedUsers()
            val token = repository.currentBearerToken()

            _uiState.update {
                it.copy(
                    bearerToken = token,
                    isLoadingSkeleton = !isPullToRefresh && existingCache.isEmpty(),
                    isRefreshing = isPullToRefresh,
                    isNoInternetEmpty = false,
                    errorBanner = null
                )
            }

            when (val outcome = repository.refreshUsers()) {
                is CommunityFetchOutcome.Success -> {
                    _uiState.update {
                        it.copy(
                            allUsers = outcome.users,
                            isLoadingSkeleton = false,
                            isRefreshing = false,
                            isNoInternetEmpty = false,
                            isOfflineWithCache = false,
                            errorBanner = null
                        )
                    }
                }
                is CommunityFetchOutcome.OfflineWithCache -> {
                    _uiState.update {
                        it.copy(
                            allUsers = outcome.users,
                            isLoadingSkeleton = false,
                            isRefreshing = false,
                            isNoInternetEmpty = false,
                            isOfflineWithCache = true,
                            errorBanner = null
                        )
                    }
                }
                CommunityFetchOutcome.NoInternetEmpty -> {
                    _uiState.update {
                        it.copy(
                            allUsers = emptyList(),
                            isLoadingSkeleton = false,
                            isRefreshing = false,
                            isNoInternetEmpty = true,
                            isOfflineWithCache = false,
                            errorBanner = null
                        )
                    }
                }
                is CommunityFetchOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            allUsers = outcome.cachedUsers,
                            isLoadingSkeleton = false,
                            isRefreshing = false,
                            isNoInternetEmpty = outcome.cachedUsers.isEmpty(),
                            isOfflineWithCache = outcome.cachedUsers.isNotEmpty(),
                            errorBanner = outcome.message
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: CommunityTab) {
        _uiState.update { it.copy(activeTab = tab, errorBanner = null) }
    }

    fun onSearchQueryChanged(raw: String) {
        _uiState.update { it.copy(searchQuery = raw.take(64)) }
    }

    fun selectSortMode(mode: CommunitySortMode) {
        _uiState.update { it.copy(sortMode = mode) }
    }

    fun selectQuickFilter(filter: CommunityQuickFilter) {
        _uiState.update { it.copy(quickFilter = filter) }
    }

    fun toggleFollow(user: CommunityUserDto) {
        if (_uiState.value.mutatingUserIds.contains(user.userId)) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    mutatingUserIds = it.mutatingUserIds + user.userId,
                    errorBanner = null
                )
            }
            when (val res = repository.toggleFollow(user)) {
                is FollowToggleOutcome.Updated -> {
                    _uiState.update {
                        it.copy(
                            allUsers = res.users,
                            mutatingUserIds = it.mutatingUserIds - user.userId,
                            errorBanner = null
                        )
                    }
                }
                is FollowToggleOutcome.RateLimitedOrRiskBlocked -> {
                    _uiState.update {
                        it.copy(
                            mutatingUserIds = it.mutatingUserIds - user.userId,
                            errorBanner = res.message
                        )
                    }
                }
                is FollowToggleOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            mutatingUserIds = it.mutatingUserIds - user.userId,
                            errorBanner = res.message
                        )
                    }
                }
            }
        }
    }

    fun clearErrorBanner() {
        _uiState.update { it.copy(errorBanner = null) }
    }

    fun filteredAndSortedUsers(state: CommunityUiState): List<CommunityUserDto> {
        val visibleUsers = if (state.blockedUserIds.isEmpty()) {
            state.allUsers
        } else {
            state.allUsers.filterNot { state.blockedUserIds.contains(it.userId) }
        }
        val tabFiltered = when (state.activeTab) {
            CommunityTab.All -> visibleUsers
            CommunityTab.Followers -> visibleUsers.filter { it.theyFollowMe }
            CommunityTab.Following -> visibleUsers.filter { it.iFollowThem }
            CommunityTab.Groups, CommunityTab.Channels -> emptyList()
        }

        val quickFiltered = when (state.quickFilter) {
            CommunityQuickFilter.All -> tabFiltered
            CommunityQuickFilter.Friends -> tabFiltered.filter {
                NativeCoreBridge.CommunityRelationship.fromFlags(it.iFollowThem, it.theyFollowMe) ==
                    NativeCoreBridge.CommunityRelationship.FRIENDS
            }
            CommunityQuickFilter.FollowBack -> tabFiltered.filter {
                NativeCoreBridge.CommunityRelationship.fromFlags(it.iFollowThem, it.theyFollowMe) ==
                    NativeCoreBridge.CommunityRelationship.FOLLOW_BACK
            }
        }

        val q = NativeCoreBridge.sanitizeSearchQuery(state.searchQuery)
        val searched = if (q.isEmpty()) {
            quickFiltered
        } else {
            quickFiltered.filter {
                it.displayName.lowercase().contains(q) || it.username.lowercase().contains(q)
            }
        }

        return when (state.sortMode) {
            CommunitySortMode.Default -> searched
            CommunitySortMode.NameAsc -> searched.sortedBy { it.displayName.lowercase() }
            CommunitySortMode.MutualFirst -> searched.sortedBy { user ->
                when (NativeCoreBridge.CommunityRelationship.fromFlags(user.iFollowThem, user.theyFollowMe)) {
                    NativeCoreBridge.CommunityRelationship.FRIENDS -> 0
                    NativeCoreBridge.CommunityRelationship.FOLLOW_BACK -> 1
                    NativeCoreBridge.CommunityRelationship.FOLLOWING -> 2
                    NativeCoreBridge.CommunityRelationship.NONE -> 3
                }
            }
            CommunitySortMode.Newest -> searched.sortedByDescending { it.joinedAtEpochSec }
        }
    }
}
