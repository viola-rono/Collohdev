package com.developersforrum.company.app.ui.viewmodel

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.developersforrum.company.app.core.CountryItem
import com.developersforrum.company.app.data.remote.NetworkClientFactory
import com.developersforrum.company.app.data.repository.AuthVerificationOutcome
import com.developersforrum.company.app.data.repository.AuthenticationRepository
import com.developersforrum.company.app.data.repository.OtpDispatchOutcome
import com.developersforrum.company.app.network.ConnectivityObserver
import com.developersforrum.company.app.security.DeviceIdentityProvider
import com.developersforrum.company.app.security.EncryptedSessionVault
import com.developersforrum.company.app.security.GoogleCredentialGateway
import com.developersforrum.company.app.security.GoogleSignInResult
import com.developersforrum.company.app.security.StoredSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthStep {
    PhoneEntry,
    OtpVerification,
    Authenticated
}

data class AuthUiState(
    val step: AuthStep = AuthStep.PhoneEntry,
    val selectedCountry: CountryItem,
    val phoneInput: String = "",
    val formattedTargetPhone: String = "",
    val activeChallengeId: String = "",
    val otpDigits: String = "",
    val isSendingOtp: Boolean = false,
    val isVerifyingOtp: Boolean = false,
    val isGoogleSigningIn: Boolean = false,
    val resendSecondsRemaining: Int = 0,
    val hourCooldownRemainingSec: Long = 0L,
    val isOnline: Boolean = true,
    val errorMessage: String? = null,
    val isNoInternetError: Boolean = false,
    val activeSession: StoredSession? = null,
    val deviceIdShortHash: String = ""
)

class AuthenticationViewModel(application: Application) : AndroidViewModel(application) {

    private val deviceIdentityProvider = DeviceIdentityProvider(application)
    private val sessionVault = EncryptedSessionVault(application, deviceIdentityProvider)
    private val connectivityObserver = ConnectivityObserver(application)
    private val authApi = NetworkClientFactory.createAuthApi(deviceIdentityProvider)
    private val repository = AuthenticationRepository(
        deviceIdentityProvider = deviceIdentityProvider,
        sessionVault = sessionVault,
        connectivityObserver = connectivityObserver,
        api = authApi
    )
    private val googleGateway = GoogleCredentialGateway()

    private val _uiState = MutableStateFlow(
        AuthUiState(
            selectedCountry = deviceIdentityProvider.detectSilentCountry(),
            isOnline = connectivityObserver.isCurrentlyConnected(),
            deviceIdShortHash = deviceIdentityProvider.getStableDeviceIdHash().take(12)
        )
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null

    init {
        observeNetwork()
        restoreInitialState()
    }

    private fun observeNetwork() {
        viewModelScope.launch {
            var wasOnline = _uiState.value.isOnline
            connectivityObserver.observeConnectivity().collect { connected ->
                _uiState.update { state ->
                    state.copy(
                        isOnline = connected,
                        errorMessage = if (connected && state.isNoInternetError) null else state.errorMessage,
                        isNoInternetError = if (connected) false else state.isNoInternetError
                    )
                }
                if (connected && !wasOnline && _uiState.value.step == AuthStep.Authenticated) {
                    refreshSessionWhenOnline()
                }
                wasOnline = connected
            }
        }
    }

    private suspend fun refreshSessionWhenOnline() {
        when (val outcome = repository.refreshSessionIfNeeded()) {
            is AuthenticationRepository.RefreshOutcome.Active -> {
                _uiState.update { it.copy(activeSession = outcome.session) }
            }
            AuthenticationRepository.RefreshOutcome.Revoked -> {
                _uiState.update {
                    it.copy(
                        step = AuthStep.PhoneEntry,
                        activeSession = null,
                        otpDigits = "",
                        activeChallengeId = ""
                    )
                }
            }
        }
    }

    private fun restoreInitialState() {
        viewModelScope.launch {
            val verifiedSession = repository.getActiveVerifiedSession()
            if (verifiedSession != null) {
                _uiState.update {
                    it.copy(
                        step = AuthStep.Authenticated,
                        activeSession = verifiedSession
                    )
                }
                return@launch
            }
            val cooldown = repository.getSavedCooldown()
            val nowSec = System.currentTimeMillis() / 1000L
            val resendLeft = (cooldown.resendUnlockEpochSec - nowSec).coerceAtLeast(0L).toInt()
            val hourLeft = (cooldown.hourCooldownUntilEpochSec - nowSec).coerceAtLeast(0L)
            if (resendLeft > 0 || hourLeft > 0L) {
                startCooldownTicker(resendLeft, hourLeft)
            }
        }
    }

    fun selectCountry(country: CountryItem) {
        _uiState.update {
            it.copy(selectedCountry = country, errorMessage = null, isNoInternetError = false)
        }
    }

    fun onPhoneChanged(raw: String) {
        val filtered = raw.filter { it.isDigit() || it == ' ' || it == '-' }.take(18)
        _uiState.update {
            it.copy(phoneInput = filtered, errorMessage = null, isNoInternetError = false)
        }
    }

    fun onOtpChanged(raw: String) {
        val digits = raw.filter { it.isDigit() }.take(6)
        _uiState.update {
            it.copy(otpDigits = digits, errorMessage = null, isNoInternetError = false)
        }
    }

    fun sendOtp() {
        val current = _uiState.value
        if (current.isSendingOtp || current.isVerifyingOtp) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(isSendingOtp = true, errorMessage = null, isNoInternetError = false)
            }
            when (val result = repository.requestOtp(current.selectedCountry.isoCode, current.phoneInput)) {
                is OtpDispatchOutcome.Sent -> {
                    val nowSec = System.currentTimeMillis() / 1000L
                    val hourLeft = (result.hourCooldownUntilSec - nowSec).coerceAtLeast(0L)
                    _uiState.update {
                        it.copy(
                            step = AuthStep.OtpVerification,
                            isSendingOtp = false,
                            activeChallengeId = result.challengeId,
                            formattedTargetPhone = formatDisplayPhone(
                                dialCode = current.selectedCountry.dialCode,
                                normalizedE164 = result.normalizedE164
                            ),
                            otpDigits = "",
                            errorMessage = null,
                            isNoInternetError = false
                        )
                    }
                    startCooldownTicker(result.resendWaitSec, hourLeft)
                }
                is OtpDispatchOutcome.RateLimited -> {
                    val resendLeft = if (!result.isOneHourCooldown) result.waitSeconds.toInt() else 0
                    val hourLeft = if (result.isOneHourCooldown) result.waitSeconds else 0L
                    startCooldownTicker(resendLeft, hourLeft)
                    _uiState.update {
                        it.copy(
                            isSendingOtp = false,
                            errorMessage = if (result.isOneHourCooldown) {
                                "Too many attempts. Try again in ${formatHourWait(hourLeft)}"
                            } else {
                                "Wait ${formatMinuteSecond(resendLeft)} before requesting another code"
                            }
                        )
                    }
                }
                OtpDispatchOutcome.NoInternet -> {
                    _uiState.update {
                        it.copy(
                            isSendingOtp = false,
                            isNoInternetError = true,
                            errorMessage = "No internet"
                        )
                    }
                }
                is OtpDispatchOutcome.Error -> {
                    _uiState.update {
                        it.copy(isSendingOtp = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    fun resendOtp() {
        val current = _uiState.value
        if (current.resendSecondsRemaining > 0 || current.hourCooldownRemainingSec > 0L) return
        sendOtp()
    }

    fun verifyOtp() {
        val current = _uiState.value
        if (current.isVerifyingOtp || current.isSendingOtp) return

        val rawE164 = current.formattedTargetPhone.replace(" ", "")
        viewModelScope.launch {
            _uiState.update {
                it.copy(isVerifyingOtp = true, errorMessage = null, isNoInternetError = false)
            }
            when (
                val outcome = repository.verifyOtp(
                    challengeId = current.activeChallengeId,
                    phoneE164 = rawE164,
                    otpCode = current.otpDigits
                )
            ) {
                is AuthVerificationOutcome.Verified -> {
                    timerJob?.cancel()
                    _uiState.update {
                        it.copy(
                            step = AuthStep.Authenticated,
                            isVerifyingOtp = false,
                            activeSession = outcome.session,
                            otpDigits = "",
                            errorMessage = null
                        )
                    }
                }
                AuthVerificationOutcome.NoInternet -> {
                    _uiState.update {
                        it.copy(
                            isVerifyingOtp = false,
                            isNoInternetError = true,
                            errorMessage = "No internet"
                        )
                    }
                }
                is AuthVerificationOutcome.Error -> {
                    _uiState.update {
                        it.copy(isVerifyingOtp = false, errorMessage = outcome.message)
                    }
                }
            }
        }
    }

    fun continueWithGoogle(activity: Activity) {
        val current = _uiState.value
        if (current.isGoogleSigningIn || current.isSendingOtp) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(isGoogleSigningIn = true, errorMessage = null, isNoInternetError = false)
            }
            when (val signIn = googleGateway.requestGoogleIdToken(activity)) {
                is GoogleSignInResult.Success -> {
                    when (val outcome = repository.verifyGoogleIdToken(signIn.idToken, signIn.email)) {
                        is AuthVerificationOutcome.Verified -> {
                            timerJob?.cancel()
                            _uiState.update {
                                it.copy(
                                    step = AuthStep.Authenticated,
                                    isGoogleSigningIn = false,
                                    activeSession = outcome.session,
                                    errorMessage = null
                                )
                            }
                        }
                        AuthVerificationOutcome.NoInternet -> {
                            _uiState.update {
                                it.copy(
                                    isGoogleSigningIn = false,
                                    isNoInternetError = true,
                                    errorMessage = "No internet"
                                )
                            }
                        }
                        is AuthVerificationOutcome.Error -> {
                            _uiState.update {
                                it.copy(isGoogleSigningIn = false, errorMessage = outcome.message)
                            }
                        }
                    }
                }
                GoogleSignInResult.Cancelled -> {
                    _uiState.update { it.copy(isGoogleSigningIn = false) }
                }
                is GoogleSignInResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            isGoogleSigningIn = false,
                            isNoInternetError = signIn.isNetworkError,
                            errorMessage = if (signIn.isNetworkError) "No internet" else signIn.reason
                        )
                    }
                }
            }
        }
    }

    fun changePhoneNumber() {
        _uiState.update {
            it.copy(
                step = AuthStep.PhoneEntry,
                otpDigits = "",
                errorMessage = null,
                isNoInternetError = false
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.signOut()
            _uiState.update {
                it.copy(
                    step = AuthStep.PhoneEntry,
                    activeSession = null,
                    otpDigits = "",
                    activeChallengeId = "",
                    errorMessage = null
                )
            }
        }
    }

    private fun startCooldownTicker(resendSec: Int, hourSec: Long) {
        timerJob?.cancel()
        _uiState.update {
            it.copy(
                resendSecondsRemaining = resendSec.coerceAtLeast(0),
                hourCooldownRemainingSec = hourSec.coerceAtLeast(0L)
            )
        }
        if (resendSec <= 0 && hourSec <= 0L) return

        timerJob = viewModelScope.launch {
            var r = resendSec.coerceAtLeast(0)
            var h = hourSec.coerceAtLeast(0L)
            while (r > 0 || h > 0L) {
                delay(1000L)
                if (r > 0) r -= 1
                if (h > 0L) h -= 1L
                _uiState.update {
                    it.copy(
                        resendSecondsRemaining = r,
                        hourCooldownRemainingSec = h
                    )
                }
            }
        }
    }

    private fun formatDisplayPhone(dialCode: String, normalizedE164: String): String {
        val national = normalizedE164.removePrefix("+$dialCode")
        if (national.length >= 6) {
            val split = national.take(3) + " " + national.drop(3)
            return "+$dialCode $split"
        }
        return "+$dialCode $national"
    }

    companion object {
        fun formatMinuteSecond(totalSec: Int): String {
            val s = totalSec.coerceAtLeast(0)
            val m = s / 60
            val rem = s % 60
            return "%02d:%02d".format(m, rem)
        }

        fun formatHourWait(totalSec: Long): String {
            val s = totalSec.coerceAtLeast(0L)
            val hrs = s / 3600L
            val mins = (s % 3600L) / 60L
            val secs = s % 60L
            return if (hrs > 0L) {
                "%02d:%02d:%02d".format(hrs, mins, secs)
            } else {
                "%02d:%02d".format(mins, secs)
            }
        }
    }
}
