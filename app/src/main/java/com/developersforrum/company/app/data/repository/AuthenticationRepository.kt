package com.developersforrum.company.app.data.repository

import android.util.Log
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.data.remote.DevHubAuthApi
import com.developersforrum.company.app.data.remote.NetworkClientFactory
import com.developersforrum.company.app.data.remote.dto.ApiErrorResponse
import com.developersforrum.company.app.data.remote.dto.GoogleVerifyPayload
import com.developersforrum.company.app.data.remote.dto.OtpRequestPayload
import com.developersforrum.company.app.data.remote.dto.OtpVerifyPayload
import com.developersforrum.company.app.data.remote.dto.RefreshPayload
import com.developersforrum.company.app.network.ConnectivityObserver
import com.developersforrum.company.app.security.DeviceIdentityProvider
import com.developersforrum.company.app.security.EncryptedSessionVault
import com.developersforrum.company.app.security.StoredCooldown
import com.developersforrum.company.app.security.StoredSession
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.UUID

sealed interface OtpDispatchOutcome {
    data class Sent(
        val challengeId: String,
        val normalizedE164: String,
        val resendWaitSec: Int,
        val hourCooldownUntilSec: Long
    ) : OtpDispatchOutcome

    data class RateLimited(
        val waitSeconds: Long,
        val isOneHourCooldown: Boolean
    ) : OtpDispatchOutcome

    data object NoInternet : OtpDispatchOutcome
    data class Error(val message: String) : OtpDispatchOutcome
}

sealed interface AuthVerificationOutcome {
    data class Verified(val session: StoredSession) : AuthVerificationOutcome
    data object NoInternet : AuthVerificationOutcome
    data class Error(val message: String) : AuthVerificationOutcome
}

class AuthenticationRepository(
    private val deviceIdentityProvider: DeviceIdentityProvider,
    private val sessionVault: EncryptedSessionVault,
    private val connectivityObserver: ConnectivityObserver,
    private val api: DevHubAuthApi?
) {

    companion object {
        private const val RESEND_WINDOW_SEC = 60L
        private const val HOUR_COOLDOWN_SEC = 3600L
        private const val REFRESH_TTL_SEC = 2_592_000L
        private const val ACCESS_REFRESH_LEEWAY_SEC = 60L
        private const val MAX_SENDS_BEFORE_HOUR_COOLDOWN = 3
        private const val TAG = "DevHubAuthRepo"
    }

    sealed interface RefreshOutcome {
        data class Active(val session: StoredSession) : RefreshOutcome
        data object Revoked : RefreshOutcome
    }

    suspend fun getSavedCooldown(): StoredCooldown = withContext(Dispatchers.IO) {
        sessionVault.loadCooldown()
    }

    suspend fun getActiveVerifiedSession(): StoredSession? = withContext(Dispatchers.IO) {
        when (val outcome = refreshSessionIfNeeded()) {
            is RefreshOutcome.Active -> outcome.session
            RefreshOutcome.Revoked -> null
        }
    }

    suspend fun refreshSessionIfNeeded(): RefreshOutcome = withContext(Dispatchers.IO) {
        val saved = sessionVault.loadVerifiedSession() ?: return@withContext RefreshOutcome.Revoked
        val nowSec = System.currentTimeMillis() / 1000L

        // Refresh token lifetime expired -> require fresh sign-in
        if (saved.refreshExpiresAtEpochSec <= nowSec) {
            sessionVault.clearSession()
            return@withContext RefreshOutcome.Revoked
        }

        // Access token still fresh -> keep active immediately
        if (saved.expiresAtEpochSec > nowSec + ACCESS_REFRESH_LEEWAY_SEC) {
            return@withContext RefreshOutcome.Active(saved)
        }

        // Offline -> stay logged in seamlessly until internet returns
        if (!connectivityObserver.isCurrentlyConnected()) {
            return@withContext RefreshOutcome.Active(saved)
        }

        val remoteApi = api
        if (remoteApi == null) {
            if (!BuildConfig.DEBUG) {
                return@withContext RefreshOutcome.Active(saved)
            }
            val extended = saved.copy(expiresAtEpochSec = nowSec + 900L)
            sessionVault.saveSession(extended)
            return@withContext RefreshOutcome.Active(extended)
        }

        return@withContext try {
            val resp = remoteApi.refreshSession(RefreshPayload(saved.refreshToken))
            when {
                resp.isSuccessful -> {
                    val body = resp.body() ?: return@withContext RefreshOutcome.Active(saved)
                    val rotated = StoredSession(
                        accessToken = body.accessToken,
                        refreshToken = body.refreshToken,
                        role = body.role,
                        deviceIdHash = deviceIdentityProvider.getStableDeviceIdHash(),
                        expiresAtEpochSec = nowSec + body.expiresIn,
                        refreshExpiresAtEpochSec = nowSec + REFRESH_TTL_SEC,
                        authProvider = saved.authProvider,
                        maskedIdentifier = saved.maskedIdentifier
                    )
                    sessionVault.saveSession(rotated)
                    RefreshOutcome.Active(rotated)
                }
                resp.code() == 401 || resp.code() == 403 -> {
                    sessionVault.clearSession()
                    RefreshOutcome.Revoked
                }
                else -> RefreshOutcome.Active(saved)
            }
        } catch (_: Throwable) {
            // Transient network/server drop -> keep user logged in and retry when connection stabilizes
            RefreshOutcome.Active(saved)
        }
    }

    suspend fun requestOtp(countryIso: String, rawNationalNumber: String): OtpDispatchOutcome =
        withContext(Dispatchers.IO) {
            val normalizedE164 = NativeCoreBridge.normalizePhone(countryIso, rawNationalNumber)
                ?: return@withContext OtpDispatchOutcome.Error("Enter a valid phone number")

            val nowSec = System.currentTimeMillis() / 1000L
            val stored = sessionVault.loadCooldown()

            if (stored.hourCooldownUntilEpochSec > nowSec) {
                return@withContext OtpDispatchOutcome.RateLimited(
                    waitSeconds = stored.hourCooldownUntilEpochSec - nowSec,
                    isOneHourCooldown = true
                )
            }
            if (stored.resendUnlockEpochSec > nowSec) {
                return@withContext OtpDispatchOutcome.RateLimited(
                    waitSeconds = stored.resendUnlockEpochSec - nowSec,
                    isOneHourCooldown = false
                )
            }

            if (!connectivityObserver.isCurrentlyConnected()) {
                return@withContext OtpDispatchOutcome.NoInternet
            }

            val remoteApi = api
            if (remoteApi != null) {
                return@withContext executeWithLatencyRetries {
                    val resp = remoteApi.requestOtp(OtpRequestPayload(phoneE164 = normalizedE164))
                    when {
                        resp.isSuccessful -> {
                            val body = resp.body()
                                ?: return@executeWithLatencyRetries OtpDispatchOutcome.Error(sanitizedFallback())
                            val next = recordCooldownDispatch(stored, normalizedE164, nowSec, body.resendInSeconds.toLong())
                            sessionVault.saveCooldown(next)
                            OtpDispatchOutcome.Sent(
                                challengeId = body.challengeId,
                                normalizedE164 = normalizedE164,
                                resendWaitSec = body.resendInSeconds,
                                hourCooldownUntilSec = next.hourCooldownUntilEpochSec
                            )
                        }
                        resp.code() == 429 -> {
                            val err = parseApiError(resp.errorBody()?.string())
                            val wait = (err?.waitSeconds ?: 60L).coerceAtLeast(1L)
                            val isHour = err?.cooldownType == "cooldown_1h" || wait > RESEND_WINDOW_SEC
                            val updated = StoredCooldown(
                                requestsInWindow = if (isHour) MAX_SENDS_BEFORE_HOUR_COOLDOWN else stored.requestsInWindow,
                                resendUnlockEpochSec = if (isHour) nowSec else nowSec + wait,
                                hourCooldownUntilEpochSec = if (isHour) nowSec + wait else stored.hourCooldownUntilEpochSec,
                                activePhoneE164 = normalizedE164
                            )
                            sessionVault.saveCooldown(updated)
                            OtpDispatchOutcome.RateLimited(waitSeconds = wait, isOneHourCooldown = isHour)
                        }
                        else -> OtpDispatchOutcome.Error(sanitizedFallback())
                    }
                }
            }

            // Release builds strictly require configured HTTPS Erlang backend
            if (!BuildConfig.DEBUG) {
                return@withContext OtpDispatchOutcome.Error("An error has occurred. Try again.")
            }

            // Debug-only local cryptographic challenge using C++ rate-limiter rules when backend URL is unset
            val challengeId = UUID.randomUUID().toString()
            val otpCode = generateSixDigitOtp()
            val challengeHash = NativeCoreBridge.hmacSha256Hex(
                key = deviceIdentityProvider.getStableDeviceIdHash().toByteArray(StandardCharsets.UTF_8),
                message = "$challengeId:$otpCode".toByteArray(StandardCharsets.UTF_8)
            )
            sessionVault.saveLocalChallengeHash(challengeId, challengeHash, normalizedE164)
            Log.d(TAG, "Debug preview OTP challenge [$challengeId] code=$otpCode")

            val next = recordCooldownDispatch(stored, normalizedE164, nowSec, RESEND_WINDOW_SEC)
            sessionVault.saveCooldown(next)
            OtpDispatchOutcome.Sent(
                challengeId = challengeId,
                normalizedE164 = normalizedE164,
                resendWaitSec = RESEND_WINDOW_SEC.toInt(),
                hourCooldownUntilSec = next.hourCooldownUntilEpochSec
            )
        }

    suspend fun verifyOtp(
        challengeId: String,
        phoneE164: String,
        otpCode: String
    ): AuthVerificationOutcome = withContext(Dispatchers.IO) {
        if (!NativeCoreBridge.isValidOtpFormat(otpCode)) {
            return@withContext AuthVerificationOutcome.Error("Enter the 6-digit verification code")
        }

        if (!connectivityObserver.isCurrentlyConnected()) {
            return@withContext AuthVerificationOutcome.NoInternet
        }

        val deviceIdHash = deviceIdentityProvider.getStableDeviceIdHash()
        val nowSec = System.currentTimeMillis() / 1000L
        val remoteApi = api

        if (remoteApi != null) {
            return@withContext executeVerifyWithLatencyRetries {
                val resp = remoteApi.verifyOtp(
                    OtpVerifyPayload(
                        challengeId = challengeId,
                        phoneE164 = phoneE164,
                        otpCode = otpCode
                    )
                )
                if (resp.isSuccessful) {
                    val body = resp.body()
                        ?: return@executeVerifyWithLatencyRetries AuthVerificationOutcome.Error(sanitizedFallback())
                    val session = StoredSession(
                        accessToken = body.accessToken,
                        refreshToken = body.refreshToken,
                        role = body.role,
                        deviceIdHash = deviceIdHash,
                        expiresAtEpochSec = nowSec + body.expiresIn,
                        refreshExpiresAtEpochSec = nowSec + REFRESH_TTL_SEC,
                        authProvider = "phone_otp",
                        maskedIdentifier = maskPhone(phoneE164)
                    )
                    sessionVault.saveSession(session)
                    AuthVerificationOutcome.Verified(session)
                } else {
                    val msg = if (BuildConfig.DEBUG && resp.code() == 401) {
                        "Invalid or expired verification code"
                    } else {
                        sanitizedFallback()
                    }
                    AuthVerificationOutcome.Error(msg)
                }
            }
        }

        if (!BuildConfig.DEBUG) {
            return@withContext AuthVerificationOutcome.Error("An error has occurred. Try again.")
        }

        val savedChallenge = sessionVault.loadLocalChallengeHash()
            ?: return@withContext AuthVerificationOutcome.Error("Verification session expired")
        val (savedId, savedHash, savedPhone) = savedChallenge
        if (savedId != challengeId || savedPhone != phoneE164) {
            return@withContext AuthVerificationOutcome.Error("Verification session mismatch")
        }
        val candidateHash = NativeCoreBridge.hmacSha256Hex(
            key = deviceIdHash.toByteArray(StandardCharsets.UTF_8),
            message = "$challengeId:$otpCode".toByteArray(StandardCharsets.UTF_8)
        )
        if (!NativeCoreBridge.constantTimeEquals(candidateHash, savedHash)) {
            return@withContext AuthVerificationOutcome.Error("Invalid verification code")
        }

        sessionVault.clearLocalChallengeHash()
        val localToken = NativeCoreBridge.sha256Hex(
            "$deviceIdHash:$phoneE164:$nowSec:${UUID.randomUUID()}".toByteArray(StandardCharsets.UTF_8)
        )
        val session = StoredSession(
            accessToken = localToken,
            refreshToken = UUID.randomUUID().toString(),
            role = "member",
            deviceIdHash = deviceIdHash,
            expiresAtEpochSec = nowSec + 900L,
            refreshExpiresAtEpochSec = nowSec + REFRESH_TTL_SEC,
            authProvider = "phone_otp",
            maskedIdentifier = maskPhone(phoneE164)
        )
        sessionVault.saveSession(session)
        AuthVerificationOutcome.Verified(session)
    }

    suspend fun verifyGoogleIdToken(idToken: String, email: String): AuthVerificationOutcome =
        withContext(Dispatchers.IO) {
            if (!connectivityObserver.isCurrentlyConnected()) {
                return@withContext AuthVerificationOutcome.NoInternet
            }
            val remoteApi = api ?: return@withContext AuthVerificationOutcome.Error(
                if (BuildConfig.DEBUG) "Configure DEVHUB_API_BASE_URL to complete Google verification" else "An error has occurred. Try again."
            )
            val deviceIdHash = deviceIdentityProvider.getStableDeviceIdHash()
            val nowSec = System.currentTimeMillis() / 1000L

            executeVerifyWithLatencyRetries {
                val resp = remoteApi.verifyGoogle(GoogleVerifyPayload(idToken = idToken))
                if (resp.isSuccessful) {
                    val body = resp.body()
                        ?: return@executeVerifyWithLatencyRetries AuthVerificationOutcome.Error(sanitizedFallback())
                    val session = StoredSession(
                        accessToken = body.accessToken,
                        refreshToken = body.refreshToken,
                        role = body.role,
                        deviceIdHash = deviceIdHash,
                        expiresAtEpochSec = nowSec + body.expiresIn,
                        refreshExpiresAtEpochSec = nowSec + REFRESH_TTL_SEC,
                        authProvider = "google",
                        maskedIdentifier = maskEmail(email)
                    )
                    sessionVault.saveSession(session)
                    AuthVerificationOutcome.Verified(session)
                } else {
                    AuthVerificationOutcome.Error(sanitizedFallback())
                }
            }
        }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        val current = sessionVault.loadVerifiedSession()
        if (current != null && api != null && connectivityObserver.isCurrentlyConnected()) {
            runCatching { api.logout("Bearer ${current.accessToken}") }
        }
        sessionVault.clearSession()
    }

    private fun recordCooldownDispatch(
        prev: StoredCooldown,
        phoneE164: String,
        nowSec: Long,
        resendWindowSec: Long
    ): StoredCooldown {
        val resetCount = prev.hourCooldownUntilEpochSec != 0L && prev.hourCooldownUntilEpochSec <= nowSec
        val nextCount = if (resetCount) 1 else prev.requestsInWindow + 1
        val hourUntil = if (nextCount >= MAX_SENDS_BEFORE_HOUR_COOLDOWN) {
            nowSec + HOUR_COOLDOWN_SEC
        } else {
            0L
        }
        return StoredCooldown(
            requestsInWindow = nextCount,
            resendUnlockEpochSec = nowSec + resendWindowSec,
            hourCooldownUntilEpochSec = hourUntil,
            activePhoneE164 = phoneE164
        )
    }

    private suspend fun executeWithLatencyRetries(
        block: suspend () -> OtpDispatchOutcome
    ): OtpDispatchOutcome {
        val maxAttempts = 2
        for (attempt in 0 until maxAttempts) {
            try {
                return block()
            } catch (ex: IOException) {
                if (isUnreachableException(ex) || !connectivityObserver.isCurrentlyConnected()) {
                    return OtpDispatchOutcome.NoInternet
                }
                if (ex is SocketTimeoutException && attempt < maxAttempts - 1) {
                    delay(800L * (attempt + 1))
                    continue
                }
                return OtpDispatchOutcome.NoInternet
            } catch (_: Throwable) {
                return OtpDispatchOutcome.Error(sanitizedFallback())
            }
        }
        return OtpDispatchOutcome.Error(sanitizedFallback())
    }

    private suspend fun executeVerifyWithLatencyRetries(
        block: suspend () -> AuthVerificationOutcome
    ): AuthVerificationOutcome {
        val maxAttempts = 2
        for (attempt in 0 until maxAttempts) {
            try {
                return block()
            } catch (ex: IOException) {
                if (isUnreachableException(ex) || !connectivityObserver.isCurrentlyConnected()) {
                    return AuthVerificationOutcome.NoInternet
                }
                if (ex is SocketTimeoutException && attempt < maxAttempts - 1) {
                    delay(800L * (attempt + 1))
                    continue
                }
                return AuthVerificationOutcome.NoInternet
            } catch (_: Throwable) {
                return AuthVerificationOutcome.Error(sanitizedFallback())
            }
        }
        return AuthVerificationOutcome.Error(sanitizedFallback())
    }

    private fun isUnreachableException(ex: IOException): Boolean {
        return ex is UnknownHostException || ex is ConnectException || ex is NoRouteToHostException
    }

    private fun parseApiError(rawJson: String?): ApiErrorResponse? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            NetworkClientFactory.moshi.adapter(ApiErrorResponse::class.java).fromJson(rawJson)
        }.getOrNull()
    }

    private fun sanitizedFallback(): String = "An error has occurred. Try again."

    private fun generateSixDigitOtp(): String {
        val n = SecureRandom().nextInt(1_000_000)
        return "%06d".format(n)
    }

    private fun maskPhone(e164: String): String {
        if (e164.length <= 6) return e164
        return "${e164.take(4)} •••• ${e164.takeLast(3)}"
    }

    private fun maskEmail(email: String): String {
        val at = email.indexOf('@')
        if (at <= 1) return email
        return "${email.first()}•••${email.substring(at)}"
    }
}
