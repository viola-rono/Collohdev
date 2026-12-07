package com.developersforrum.company.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.data.remote.NetworkClientFactory
import com.developersforrum.company.app.data.remote.dto.CommunityUserDto
import com.developersforrum.company.app.data.remote.dto.PublicUserProfileDto
import com.developersforrum.company.app.data.repository.AuthenticationRepository
import com.developersforrum.company.app.data.repository.CommunityRepository
import com.developersforrum.company.app.data.repository.ConnectionsLoadOutcome
import com.developersforrum.company.app.data.repository.FollowToggleOutcome
import com.developersforrum.company.app.data.repository.PublicProfileLoadOutcome
import com.developersforrum.company.app.data.repository.ReportSubmitOutcome
import com.developersforrum.company.app.data.repository.UserProfileRepository
import com.developersforrum.company.app.network.ConnectivityObserver
import com.developersforrum.company.app.security.DeviceIdentityProvider
import com.developersforrum.company.app.security.EncryptedCommunityVault
import com.developersforrum.company.app.security.EncryptedSettingsVault
import com.developersforrum.company.app.security.EncryptedSessionVault
import com.developersforrum.company.app.security.EncryptedUserProfileVault
import com.example.BuildConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ProfileConnectionType(val wire: String) {
    Followers("followers"),
    Following("following"),
    Subscribers("subscribers")
}

enum class ReportStep {
    SelectReason,
    AddDetails,
    Submitted
}

data class ReportFlowState(
    val open: Boolean = false,
    val step: ReportStep = ReportStep.SelectReason,
    val selectedReason: String = "spam",
    val details: String = "",
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val submittedRefId: String = "",
    val syncedOnline: Boolean = true
)

data class ConnectionsModalState(
    val open: Boolean = false,
    val type: ProfileConnectionType = ProfileConnectionType.Followers,
    val isLoading: Boolean = false,
    val allowed: Boolean = true,
    val users: List<CommunityUserDto> = emptyList(),
    val errorMessage: String? = null
)

data class UserProfileUiState(
    val profile: PublicUserProfileDto? = null,
    val bearerToken: String? = null,
    val isLoadingSkeleton: Boolean = false,
    val isNoInternetEmpty: Boolean = false,
    val isUnavailable: Boolean = false,
    val isOfflineCache: Boolean = false,
    val isFollowMutating: Boolean = false,
    val errorBanner: String? = null,
    val toastBanner: String? = null,
    val isFullAvatarVisible: Boolean = false,
    val isNicknameDialogOpen: Boolean = false,
    val nicknameDraft: String = "",
    val isBlockConfirmOpen: Boolean = false,
    val comingSoonModalTitle: String? = null,
    val connectionsModal: ConnectionsModalState = ConnectionsModalState(),
    val reportFlow: ReportFlowState = ReportFlowState()
)

class UserProfileViewModel(application: Application) : AndroidViewModel(application) {

    val deviceIdentityProvider = DeviceIdentityProvider(application)
    private val sessionVault = EncryptedSessionVault(application, deviceIdentityProvider)
    private val communityVault = EncryptedCommunityVault(application)
    private val settingsVault = EncryptedSettingsVault(application)
    private val userProfileVault = EncryptedUserProfileVault(application)
    private val connectivityObserver = ConnectivityObserver(application)
    private val api = NetworkClientFactory.createAuthApi(deviceIdentityProvider)
    private val authRepository = AuthenticationRepository(
        deviceIdentityProvider = deviceIdentityProvider,
        sessionVault = sessionVault,
        connectivityObserver = connectivityObserver,
        api = api
    )
    private val communityRepository = CommunityRepository(
        context = application,
        communityVault = communityVault,
        connectivityObserver = connectivityObserver,
        authRepository = authRepository,
        api = api
    )
    private val repository = UserProfileRepository(
        context = application,
        userProfileVault = userProfileVault,
        communityVault = communityVault,
        settingsVault = settingsVault,
        connectivityObserver = connectivityObserver,
        authRepository = authRepository,
        communityRepository = communityRepository,
        api = api
    )

    private val _uiState = MutableStateFlow(UserProfileUiState())
    val uiState: StateFlow<UserProfileUiState> = _uiState.asStateFlow()

    private var toastJob: Job? = null
    private var lastTargetUserId: String? = null
    private var lastTargetUsername: String? = null
    private var lastSeedUser: CommunityUserDto? = null

    fun openByUser(user: CommunityUserDto) {
        lastTargetUserId = user.userId
        lastTargetUsername = user.username
        lastSeedUser = user
        loadInternal(user.userId, user.username, user)
    }

    fun openByUsername(username: String) {
        lastTargetUserId = null
        lastTargetUsername = username
        lastSeedUser = null
        loadInternal(null, username, null)
    }

    fun retryLoad() {
        loadInternal(lastTargetUserId, lastTargetUsername, lastSeedUser)
    }

    private fun loadInternal(
        userId: String?,
        username: String?,
        seedUser: CommunityUserDto?
    ) {
        viewModelScope.launch {
            val token = communityRepository.currentBearerToken()
            val cached = when {
                userId != null -> repository.getCachedProfile(userId)
                !username.isNullOrBlank() -> repository.getCachedProfileByUsername(username)
                else -> null
            } ?: seedUser?.let { s ->
                PublicUserProfileDto(
                    userId = s.userId,
                    displayName = s.displayName,
                    username = s.username,
                    avatarUrl = s.avatarUrl,
                    iFollowThem = s.iFollowThem,
                    theyFollowMe = s.theyFollowMe,
                    relationshipState = s.relationshipState
                )
            }

            _uiState.value = UserProfileUiState(
                profile = cached,
                bearerToken = token,
                isLoadingSkeleton = cached == null,
                isOfflineCache = cached != null
            )

            when (val res = repository.fetchProfile(userId, username, seedUser)) {
                is PublicProfileLoadOutcome.Success -> {
                    lastTargetUserId = res.profile.userId
                    lastTargetUsername = res.profile.username
                    _uiState.update {
                        it.copy(
                            profile = res.profile,
                            isLoadingSkeleton = false,
                            isNoInternetEmpty = false,
                            isUnavailable = false,
                            isOfflineCache = res.offlineCache,
                            errorBanner = null
                        )
                    }
                }
                PublicProfileLoadOutcome.NoInternetEmpty -> {
                    _uiState.update {
                        it.copy(
                            profile = null,
                            isLoadingSkeleton = false,
                            isNoInternetEmpty = true,
                            isUnavailable = false
                        )
                    }
                }
                is PublicProfileLoadOutcome.RestrictedOrBlocked -> {
                    _uiState.update {
                        it.copy(
                            profile = null,
                            isLoadingSkeleton = false,
                            isNoInternetEmpty = false,
                            isUnavailable = true
                        )
                    }
                }
                is PublicProfileLoadOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            profile = res.cached,
                            isLoadingSkeleton = false,
                            isNoInternetEmpty = res.cached == null,
                            errorBanner = res.message
                        )
                    }
                }
            }
        }
    }

    fun toggleFollow() {
        val current = _uiState.value.profile ?: return
        if (_uiState.value.isFollowMutating || current.isSelf) return
        viewModelScope.launch {
            _uiState.update { it.copy(isFollowMutating = true, errorBanner = null) }
            when (val res = repository.toggleFollow(current)) {
                is FollowToggleOutcome.Updated -> {
                    val refreshed = repository.getCachedProfile(current.userId) ?: current
                    _uiState.update {
                        it.copy(
                            profile = refreshed,
                            isFollowMutating = false,
                            errorBanner = null
                        )
                    }
                }
                is FollowToggleOutcome.RateLimitedOrRiskBlocked -> {
                    _uiState.update {
                        it.copy(isFollowMutating = false, errorBanner = res.message)
                    }
                }
                is FollowToggleOutcome.Error -> {
                    _uiState.update {
                        it.copy(isFollowMutating = false, errorBanner = res.message)
                    }
                }
            }
        }
    }

    fun buildDeepLinkUrl(username: String): String {
        return NativeCoreBridge.buildProfileDeepLink(BuildConfig.DEVHUB_API_BASE_URL, username)
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            _uiState.update { it.copy(toastBanner = message) }
            delay(2000L)
            _uiState.update { it.copy(toastBanner = null) }
        }
    }

    fun openFullAvatar(show: Boolean) {
        _uiState.update { it.copy(isFullAvatarVisible = show) }
    }

    fun openNicknameDialog() {
        val nick = _uiState.value.profile?.nickname.orEmpty()
        _uiState.update { it.copy(isNicknameDialogOpen = true, nicknameDraft = nick) }
    }

    fun onNicknameDraftChanged(raw: String) {
        _uiState.update { it.copy(nicknameDraft = raw.take(40)) }
    }

    fun dismissNicknameDialog() {
        _uiState.update { it.copy(isNicknameDialogOpen = false) }
    }

    fun saveNickname() {
        val current = _uiState.value.profile ?: return
        val draft = _uiState.value.nicknameDraft
        viewModelScope.launch {
            val updated = repository.updateNickname(current, draft)
            _uiState.update {
                it.copy(profile = updated, isNicknameDialogOpen = false)
            }
        }
    }

    fun openBlockConfirm(show: Boolean) {
        _uiState.update { it.copy(isBlockConfirmOpen = show) }
    }

    fun confirmBlockUser(onBlocked: () -> Unit) {
        val current = _uiState.value.profile ?: return
        viewModelScope.launch {
            repository.blockUser(current)
            _uiState.update { it.copy(isBlockConfirmOpen = false) }
            onBlocked()
        }
    }

    fun openReportFlow() {
        _uiState.update {
            it.copy(reportFlow = ReportFlowState(open = true, step = ReportStep.SelectReason))
        }
    }

    fun selectReportReason(reason: String) {
        _uiState.update {
            it.copy(reportFlow = it.reportFlow.copy(selectedReason = reason, errorMessage = null))
        }
    }

    fun advanceReportToDetails() {
        _uiState.update {
            it.copy(reportFlow = it.reportFlow.copy(step = ReportStep.AddDetails, errorMessage = null))
        }
    }

    fun backReportStep() {
        _uiState.update {
            val prev = when (it.reportFlow.step) {
                ReportStep.AddDetails -> ReportStep.SelectReason
                else -> return@update it
            }
            it.copy(reportFlow = it.reportFlow.copy(step = prev, errorMessage = null))
        }
    }

    fun onReportDetailsChanged(raw: String) {
        _uiState.update {
            it.copy(reportFlow = it.reportFlow.copy(details = raw.take(1000), errorMessage = null))
        }
    }

    fun submitReport() {
        val current = _uiState.value.profile ?: return
        val flow = _uiState.value.reportFlow
        if (flow.isSubmitting) return
        viewModelScope.launch {
            _uiState.update { it.copy(reportFlow = flow.copy(isSubmitting = true, errorMessage = null)) }
            when (val res = repository.submitUserReport(current.userId, flow.selectedReason, flow.details)) {
                is ReportSubmitOutcome.Submitted -> {
                    _uiState.update {
                        it.copy(
                            reportFlow = it.reportFlow.copy(
                                isSubmitting = false,
                                step = ReportStep.Submitted,
                                submittedRefId = res.referenceId,
                                syncedOnline = res.syncedOnline,
                                errorMessage = null
                            )
                        )
                    }
                }
                is ReportSubmitOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            reportFlow = it.reportFlow.copy(isSubmitting = false, errorMessage = res.message)
                        )
                    }
                }
            }
        }
    }

    fun closeReportFlow() {
        _uiState.update { it.copy(reportFlow = ReportFlowState()) }
    }

    fun openComingSoon(title: String?) {
        _uiState.update { it.copy(comingSoonModalTitle = title) }
    }

    fun openConnectionsList(type: ProfileConnectionType) {
        val current = _uiState.value.profile ?: return
        val allowedLocally = when (type) {
            ProfileConnectionType.Followers -> current.canSeeFollowers
            ProfileConnectionType.Following -> current.canSeeFollowing
            ProfileConnectionType.Subscribers -> current.canSeeSubscribers
        }
        if (!allowedLocally) {
            _uiState.update {
                it.copy(
                    connectionsModal = ConnectionsModalState(
                        open = true,
                        type = type,
                        isLoading = false,
                        allowed = false,
                        users = emptyList()
                    )
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                connectionsModal = ConnectionsModalState(
                    open = true,
                    type = type,
                    isLoading = true,
                    allowed = true
                )
            )
        }
        viewModelScope.launch {
            when (val res = repository.fetchConnections(current.userId, type.wire)) {
                is ConnectionsLoadOutcome.Loaded -> {
                    _uiState.update {
                        it.copy(
                            connectionsModal = it.connectionsModal.copy(
                                isLoading = false,
                                allowed = res.allowed,
                                users = res.users,
                                errorMessage = null
                            )
                        )
                    }
                }
                is ConnectionsLoadOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            connectionsModal = it.connectionsModal.copy(
                                isLoading = false,
                                allowed = res.cached?.allowed ?: true,
                                users = res.cached?.users ?: emptyList(),
                                errorMessage = if (res.cached == null) res.message else null
                            )
                        )
                    }
                }
            }
        }
    }

    fun closeConnectionsList() {
        _uiState.update { it.copy(connectionsModal = ConnectionsModalState()) }
    }

    fun clearErrorBanner() {
        _uiState.update { it.copy(errorBanner = null) }
    }

    fun resetOnLogout() {
        lastTargetUserId = null
        lastTargetUsername = null
        lastSeedUser = null
        _uiState.value = UserProfileUiState()
        viewModelScope.launch {
            repository.clearAll()
        }
    }
}
