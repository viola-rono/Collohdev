package com.developersforrum.company.app.ui.viewmodel

import android.app.Application
import android.graphics.BitmapFactory
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.developersforrum.company.app.data.remote.NetworkClientFactory
import com.developersforrum.company.app.data.remote.dto.BlockedAccountDto
import com.developersforrum.company.app.data.remote.dto.UserSettingsDto
import com.developersforrum.company.app.data.repository.AuthenticationRepository
import com.developersforrum.company.app.data.repository.SettingsRepository
import com.developersforrum.company.app.data.repository.StorageUsageBreakdown
import com.developersforrum.company.app.data.repository.TicketSubmissionOutcome
import com.developersforrum.company.app.media.QrCodeMatrixEncoder
import com.developersforrum.company.app.network.ConnectivityObserver
import com.developersforrum.company.app.security.DeviceIdentityProvider
import com.developersforrum.company.app.security.EncryptedSessionVault
import com.developersforrum.company.app.security.EncryptedSettingsVault
import com.developersforrum.company.app.security.StoredSafetyTicket
import com.developersforrum.company.app.security.UserProfileRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class SettingsRoute {
    Root,
    Notifications,
    PrivacySecurity,
    DataStorage,
    DownloadSettings,
    ShareProfileQr,
    BlockedAccounts,
    TermsConditions,
    Policies,
    SafetyCenter
}

data class SettingsUiState(
    val activeRoute: SettingsRoute = SettingsRoute.Root,
    val settings: UserSettingsDto = UserSettingsDto(),
    val blockedAccounts: List<BlockedAccountDto> = emptyList(),
    val tickets: List<StoredSafetyTicket> = emptyList(),
    val storageUsage: StorageUsageBreakdown = StorageUsageBreakdown(),
    val isClearingCache: Boolean = false,
    val cacheClearedBanner: Boolean = false,
    val isSubmittingTicket: Boolean = false,
    val ticketFeedback: String? = null,
    val ticketError: String? = null,
    val qrSavedPath: String? = null,
    val qrSaving: Boolean = false,
    val linkCopiedVisible: Boolean = false,
    val pendingSync: Boolean = false
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val deviceIdentityProvider = DeviceIdentityProvider(application)
    private val sessionVault = EncryptedSessionVault(application, deviceIdentityProvider)
    private val settingsVault = EncryptedSettingsVault(application)
    private val connectivityObserver = ConnectivityObserver(application)
    private val api = NetworkClientFactory.createAuthApi(deviceIdentityProvider)
    private val authRepository = AuthenticationRepository(
        deviceIdentityProvider = deviceIdentityProvider,
        sessionVault = sessionVault,
        connectivityObserver = connectivityObserver,
        api = api
    )
    private val repository = SettingsRepository(
        context = application,
        settingsVault = settingsVault,
        connectivityObserver = connectivityObserver,
        authRepository = authRepository,
        api = api
    )

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var copiedJob: Job? = null

    init {
        viewModelScope.launch {
            repository.observeBundle().collect { bundle ->
                _uiState.update {
                    it.copy(
                        settings = bundle.settings,
                        blockedAccounts = bundle.blockedAccounts,
                        tickets = bundle.tickets
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.observePendingSync().collect { pending ->
                _uiState.update { it.copy(pendingSync = pending) }
            }
        }
    }

    fun syncWhenAuthenticated() {
        viewModelScope.launch {
            repository.refreshFromServer()
            val usage = repository.measureStorageUsage()
            _uiState.update { it.copy(storageUsage = usage) }
        }
    }

    fun navigateTo(route: SettingsRoute) {
        _uiState.update {
            it.copy(
                activeRoute = route,
                qrSavedPath = null,
                ticketFeedback = null,
                ticketError = null,
                cacheClearedBanner = false
            )
        }
        if (route == SettingsRoute.DataStorage) {
            refreshStorageStats()
        }
    }

    fun navigateBack(): Boolean {
        return if (_uiState.value.activeRoute != SettingsRoute.Root) {
            _uiState.update {
                it.copy(
                    activeRoute = SettingsRoute.Root,
                    qrSavedPath = null,
                    ticketFeedback = null,
                    ticketError = null
                )
            }
            true
        } else {
            false
        }
    }

    fun resetToRoot() {
        _uiState.update { it.copy(activeRoute = SettingsRoute.Root) }
    }

    fun updateSettings(transform: (UserSettingsDto) -> UserSettingsDto) {
        viewModelScope.launch {
            repository.updateSettings(transform)
        }
    }

    fun cycleQuickTheme(currentlyDarkSystem: Boolean) {
        val currentMode = _uiState.value.settings.appearanceMode
        val next = when (currentMode) {
            "dark" -> "light"
            "light" -> "dark"
            else -> if (currentlyDarkSystem) "light" else "dark"
        }
        updateSettings { it.copy(appearanceMode = next) }
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            val usage = repository.measureStorageUsage()
            _uiState.update { it.copy(storageUsage = usage) }
        }
    }

    fun clearCache() {
        if (_uiState.value.isClearingCache) return
        viewModelScope.launch {
            _uiState.update { it.copy(isClearingCache = true, cacheClearedBanner = false) }
            val updated = repository.clearAppCache()
            _uiState.update {
                it.copy(
                    storageUsage = updated,
                    isClearingCache = false,
                    cacheClearedBanner = true
                )
            }
        }
    }

    fun buildShareUrl(username: String): String = repository.buildProfileShareUrl(username)

    fun setQrColor(hex: String) {
        updateSettings { it.copy(qrColorHex = hex) }
    }

    fun resetQrColor() {
        updateSettings { it.copy(qrColorHex = "#D11922") }
    }

    fun notifyLinkCopied() {
        copiedJob?.cancel()
        copiedJob = viewModelScope.launch {
            _uiState.update { it.copy(linkCopiedVisible = true) }
            delay(1800L)
            _uiState.update { it.copy(linkCopiedVisible = false) }
        }
    }

    fun downloadQrCard(profile: UserProfileRecord, moduleColorInt: Int) {
        if (_uiState.value.qrSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(qrSaving = true, qrSavedPath = null) }
            val url = repository.buildProfileShareUrl(profile.username)
            val matrix = withContext(Dispatchers.Default) {
                QrCodeMatrixEncoder.encode(url)
            }
            val avatarBmp = withContext(Dispatchers.IO) {
                if (profile.avatarPath.isNotBlank() && File(profile.avatarPath).exists()) {
                    BitmapFactory.decodeFile(profile.avatarPath)
                } else {
                    null
                }
            }
            val initial = profile.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "D"
            val savedPath = QrCodeMatrixEncoder.saveQrCardToPictures(
                context = getApplication(),
                matrix = matrix,
                moduleColorInt = moduleColorInt,
                avatarBitmap = avatarBmp,
                initialChar = initial,
                username = profile.username
            )
            avatarBmp?.recycle()
            _uiState.update { it.copy(qrSaving = false, qrSavedPath = savedPath) }
        }
    }

    fun unblockAccount(blockedUserId: String) {
        viewModelScope.launch {
            repository.unblockUser(blockedUserId)
        }
    }

    fun submitTicket(category: String, subject: String, description: String, onSuccess: () -> Unit) {
        if (_uiState.value.isSubmittingTicket) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isSubmittingTicket = true, ticketError = null, ticketFeedback = null)
            }
            when (val res = repository.submitSafetyTicket(category, subject, description)) {
                is TicketSubmissionOutcome.Recorded -> {
                    _uiState.update {
                        it.copy(
                            isSubmittingTicket = false,
                            ticketFeedback = if (res.syncedOnline) {
                                "Ticket submitted"
                            } else {
                                "Queued offline — syncs automatically online"
                            }
                        )
                    }
                    onSuccess()
                }
                is TicketSubmissionOutcome.Rejected -> {
                    _uiState.update {
                        it.copy(isSubmittingTicket = false, ticketError = res.reason)
                    }
                }
            }
        }
    }
}
