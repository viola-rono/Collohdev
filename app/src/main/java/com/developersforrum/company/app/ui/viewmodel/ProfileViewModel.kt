package com.developersforrum.company.app.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.developersforrum.company.app.data.remote.NetworkClientFactory
import com.developersforrum.company.app.data.repository.AuthVerificationOutcome
import com.developersforrum.company.app.data.repository.AuthenticationRepository
import com.developersforrum.company.app.data.repository.OtpDispatchOutcome
import com.developersforrum.company.app.data.repository.ProfileActionOutcome
import com.developersforrum.company.app.data.repository.ProfileRepository
import com.developersforrum.company.app.media.CropViewportParams
import com.developersforrum.company.app.media.MediaCropKind
import com.developersforrum.company.app.media.MediaValidationResult
import com.developersforrum.company.app.media.ProcessedMediaFile
import com.developersforrum.company.app.media.ProfileMediaProcessor
import com.developersforrum.company.app.network.ConnectivityObserver
import com.developersforrum.company.app.security.DeviceIdentityProvider
import com.developersforrum.company.app.security.EncryptedProfileVault
import com.developersforrum.company.app.security.EncryptedSessionVault
import com.developersforrum.company.app.security.PendingSyncFlags
import com.developersforrum.company.app.security.StoredSession
import com.developersforrum.company.app.security.UserProfileRecord
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CropSessionState(
    val kind: MediaCropKind,
    val queue: List<Bitmap>,
    val currentIndex: Int = 0,
    val completedFiles: List<ProcessedMediaFile> = emptyList(),
    val isProcessing: Boolean = false
)

data class InlinePhoneVerifyState(
    val targetE164: String = "",
    val challengeId: String = "",
    val otpDigits: String = "",
    val isSending: Boolean = false,
    val isVerifying: Boolean = false,
    val awaitOtpEntry: Boolean = false,
    val resendSeconds: Int = 0,
    val errorMessage: String? = null
)

data class ProfileUiState(
    val profile: UserProfileRecord? = null,
    val pendingSync: PendingSyncFlags = PendingSyncFlags(),
    val isRefreshing: Boolean = false,
    val isSavingProfile: Boolean = false,
    val isEditSheetOpen: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val usernameCopiedVisible: Boolean = false,
    val errorMessage: String? = null,
    val cropSession: CropSessionState? = null,
    val phoneVerify: InlinePhoneVerifyState = InlinePhoneVerifyState()
)

class ProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val deviceIdentityProvider = DeviceIdentityProvider(application)
    private val sessionVault = EncryptedSessionVault(application, deviceIdentityProvider)
    private val profileVault = EncryptedProfileVault(application)
    private val connectivityObserver = ConnectivityObserver(application)
    private val authApi = NetworkClientFactory.createAuthApi(deviceIdentityProvider)
    private val authRepository = AuthenticationRepository(
        deviceIdentityProvider = deviceIdentityProvider,
        sessionVault = sessionVault,
        connectivityObserver = connectivityObserver,
        api = authApi
    )
    private val profileRepository = ProfileRepository(
        context = application,
        deviceIdentityProvider = deviceIdentityProvider,
        profileVault = profileVault,
        connectivityObserver = connectivityObserver,
        authRepository = authRepository,
        api = authApi
    )

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private var copiedJob: Job? = null
    private var phoneResendJob: Job? = null

    init {
        viewModelScope.launch {
            profileRepository.observeProfile().collect { record ->
                _uiState.update { it.copy(profile = record) }
            }
        }
        viewModelScope.launch {
            profileRepository.observePendingSync().collect { flags ->
                _uiState.update { it.copy(pendingSync = flags) }
            }
        }
    }

    fun ensureInitialized(session: StoredSession?) {
        if (session == null) return
        viewModelScope.launch {
            profileRepository.ensureInitialProfile(session)
            if (connectivityObserver.isCurrentlyConnected()) {
                profileRepository.refreshProfileFromServer()
            }
        }
    }

    fun refreshProfile() {
        if (_uiState.value.isRefreshing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            when (val outcome = profileRepository.refreshProfileFromServer()) {
                is ProfileActionOutcome.Success -> {
                    _uiState.update { it.copy(isRefreshing = false, profile = outcome.profile) }
                }
                is ProfileActionOutcome.Error -> {
                    _uiState.update { it.copy(isRefreshing = false, errorMessage = outcome.message) }
                }
            }
        }
    }

    fun onAvatarSelected(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            when (val res = ProfileMediaProcessor.loadAndValidateForCrop(getApplication(), uri)) {
                is MediaValidationResult.ValidPreview -> {
                    _uiState.update {
                        it.copy(
                            errorMessage = null,
                            cropSession = CropSessionState(
                                kind = MediaCropKind.AVATAR,
                                queue = listOf(res.bitmap)
                            )
                        )
                    }
                }
                is MediaValidationResult.Rejected -> {
                    _uiState.update { it.copy(errorMessage = res.reason) }
                }
            }
        }
    }

    fun onBackgroundsSelected(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val capped = uris.take(5)
            val validBitmaps = mutableListOf<Bitmap>()
            var lastError: String? = null
            for (uri in capped) {
                when (val res = ProfileMediaProcessor.loadAndValidateForCrop(getApplication(), uri)) {
                    is MediaValidationResult.ValidPreview -> validBitmaps.add(res.bitmap)
                    is MediaValidationResult.Rejected -> lastError = res.reason
                }
            }
            if (validBitmaps.isEmpty()) {
                _uiState.update {
                    it.copy(errorMessage = lastError ?: "Unable to process selected photo")
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    errorMessage = lastError,
                    cropSession = CropSessionState(
                        kind = MediaCropKind.BACKGROUND,
                        queue = validBitmaps,
                        currentIndex = 0
                    )
                )
            }
        }
    }

    fun applyCurrentCrop(cropParams: CropViewportParams) {
        val activeCrop = _uiState.value.cropSession ?: return
        if (activeCrop.isProcessing) return
        val currentBitmap = activeCrop.queue.getOrNull(activeCrop.currentIndex) ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(cropSession = activeCrop.copy(isProcessing = true)) }
            val processed = ProfileMediaProcessor.cropStripCompressAndStore(
                context = getApplication(),
                sourceBitmap = currentBitmap,
                crop = cropParams,
                kind = activeCrop.kind
            )
            currentBitmap.recycle()

            val updatedFiles = activeCrop.completedFiles + processed
            val nextIdx = activeCrop.currentIndex + 1

            if (nextIdx < activeCrop.queue.size) {
                _uiState.update {
                    it.copy(
                        cropSession = activeCrop.copy(
                            currentIndex = nextIdx,
                            completedFiles = updatedFiles,
                            isProcessing = false
                        )
                    )
                }
            } else {
                _uiState.update { it.copy(cropSession = null) }
                when (activeCrop.kind) {
                    MediaCropKind.AVATAR -> {
                        profileRepository.saveAndQueueAvatar(updatedFiles.first())
                    }
                    MediaCropKind.BACKGROUND -> {
                        profileRepository.saveAndQueueBackgrounds(updatedFiles)
                    }
                }
            }
        }
    }

    fun cancelCrop() {
        val active = _uiState.value.cropSession
        active?.queue?.forEach { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
        _uiState.update { it.copy(cropSession = null) }
    }

    fun openEditSheet() {
        _uiState.update {
            it.copy(
                isEditSheetOpen = true,
                errorMessage = null,
                phoneVerify = InlinePhoneVerifyState()
            )
        }
    }

    fun closeEditSheet() {
        phoneResendJob?.cancel()
        _uiState.update {
            it.copy(
                isEditSheetOpen = false,
                errorMessage = null,
                phoneVerify = InlinePhoneVerifyState()
            )
        }
    }

    fun saveProfileEdits(
        displayName: String,
        username: String,
        countryIso: String,
        gender: String,
        dateOfBirth: String,
        phoneE164: String,
        phoneVerified: Boolean,
        bio: String
    ) {
        if (_uiState.value.isSavingProfile) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingProfile = true, errorMessage = null) }
            when (
                val outcome = profileRepository.saveProfileEdits(
                    displayName = displayName,
                    username = username,
                    countryIso = countryIso,
                    gender = gender,
                    dateOfBirth = dateOfBirth,
                    phoneE164 = phoneE164,
                    phoneVerified = phoneVerified,
                    bio = bio
                )
            ) {
                is ProfileActionOutcome.Success -> {
                    _uiState.update {
                        it.copy(
                            isSavingProfile = false,
                            isEditSheetOpen = false,
                            profile = outcome.profile,
                            errorMessage = null
                        )
                    }
                }
                is ProfileActionOutcome.Error -> {
                    _uiState.update {
                        it.copy(isSavingProfile = false, errorMessage = outcome.message)
                    }
                }
            }
        }
    }

    fun startInlinePhoneVerification(countryIso: String, rawNationalPhone: String) {
        if (_uiState.value.phoneVerify.isSending) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    phoneVerify = it.phoneVerify.copy(
                        isSending = true,
                        errorMessage = null
                    )
                )
            }
            when (val res = authRepository.requestOtp(countryIso, rawNationalPhone)) {
                is OtpDispatchOutcome.Sent -> {
                    _uiState.update {
                        it.copy(
                            phoneVerify = it.phoneVerify.copy(
                                targetE164 = res.normalizedE164,
                                challengeId = res.challengeId,
                                otpDigits = "",
                                isSending = false,
                                awaitOtpEntry = true,
                                resendSeconds = res.resendWaitSec,
                                errorMessage = null
                            )
                        )
                    }
                    startPhoneResendCountdown(res.resendWaitSec)
                }
                is OtpDispatchOutcome.RateLimited -> {
                    val waitMsg = if (res.isOneHourCooldown) {
                        "Too many attempts. Try again in ${AuthenticationViewModel.formatHourWait(res.waitSeconds)}"
                    } else {
                        "Wait ${AuthenticationViewModel.formatMinuteSecond(res.waitSeconds.toInt())} before requesting another code"
                    }
                    _uiState.update {
                        it.copy(
                            phoneVerify = it.phoneVerify.copy(
                                isSending = false,
                                errorMessage = waitMsg
                            )
                        )
                    }
                }
                OtpDispatchOutcome.NoInternet -> {
                    _uiState.update {
                        it.copy(
                            phoneVerify = it.phoneVerify.copy(
                                isSending = false,
                                errorMessage = "No internet"
                            )
                        )
                    }
                }
                is OtpDispatchOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            phoneVerify = it.phoneVerify.copy(
                                isSending = false,
                                errorMessage = res.message
                            )
                        )
                    }
                }
            }
        }
    }

    fun onInlineOtpChanged(raw: String) {
        val clean = raw.filter { it.isDigit() }.take(6)
        _uiState.update {
            it.copy(
                phoneVerify = it.phoneVerify.copy(
                    otpDigits = clean,
                    errorMessage = null
                )
            )
        }
    }

    fun confirmInlinePhoneVerification(onVerifiedPhone: (String) -> Unit) {
        val pv = _uiState.value.phoneVerify
        if (pv.isVerifying) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(phoneVerify = it.phoneVerify.copy(isVerifying = true, errorMessage = null))
            }
            when (
                val outcome = authRepository.verifyOtp(
                    challengeId = pv.challengeId,
                    phoneE164 = pv.targetE164,
                    otpCode = pv.otpDigits
                )
            ) {
                is AuthVerificationOutcome.Verified -> {
                    phoneResendJob?.cancel()
                    profileRepository.markPhoneVerified(pv.targetE164)
                    _uiState.update {
                        it.copy(phoneVerify = InlinePhoneVerifyState())
                    }
                    onVerifiedPhone(pv.targetE164)
                }
                AuthVerificationOutcome.NoInternet -> {
                    _uiState.update {
                        it.copy(
                            phoneVerify = it.phoneVerify.copy(
                                isVerifying = false,
                                errorMessage = "No internet"
                            )
                        )
                    }
                }
                is AuthVerificationOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            phoneVerify = it.phoneVerify.copy(
                                isVerifying = false,
                                errorMessage = outcome.message
                            )
                        )
                    }
                }
            }
        }
    }

    private fun startPhoneResendCountdown(seconds: Int) {
        phoneResendJob?.cancel()
        if (seconds <= 0) return
        phoneResendJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining > 0) {
                delay(1000L)
                remaining -= 1
                _uiState.update {
                    it.copy(phoneVerify = it.phoneVerify.copy(resendSeconds = remaining))
                }
            }
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(isSettingsOpen = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(isSettingsOpen = false) }
    }

    fun notifyUsernameCopied() {
        copiedJob?.cancel()
        copiedJob = viewModelScope.launch {
            _uiState.update { it.copy(usernameCopiedVisible = true) }
            delay(1800L)
            _uiState.update { it.copy(usernameCopiedVisible = false) }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
