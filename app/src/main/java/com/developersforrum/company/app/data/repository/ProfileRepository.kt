package com.developersforrum.company.app.data.repository

import android.content.Context
import android.util.Base64
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.data.remote.DevHubAuthApi
import com.developersforrum.company.app.data.remote.dto.BackgroundBatchUploadPayload
import com.developersforrum.company.app.data.remote.dto.MediaUploadItemPayload
import com.developersforrum.company.app.data.remote.dto.ProfileUpdatePayload
import com.developersforrum.company.app.media.ProcessedMediaFile
import com.developersforrum.company.app.network.ConnectivityObserver
import com.developersforrum.company.app.security.DeviceIdentityProvider
import com.developersforrum.company.app.security.EncryptedProfileVault
import com.developersforrum.company.app.security.PendingSyncFlags
import com.developersforrum.company.app.security.StoredSession
import com.developersforrum.company.app.security.UserProfileRecord
import com.developersforrum.company.app.sync.ProfileSyncScheduler
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.security.SecureRandom
import java.util.Calendar

sealed interface ProfileActionOutcome {
    data class Success(val profile: UserProfileRecord, val syncedOnline: Boolean) : ProfileActionOutcome
    data class Error(val message: String) : ProfileActionOutcome
}

class ProfileRepository(
    private val context: Context,
    private val deviceIdentityProvider: DeviceIdentityProvider,
    private val profileVault: EncryptedProfileVault,
    private val connectivityObserver: ConnectivityObserver,
    private val authRepository: AuthenticationRepository,
    private val api: DevHubAuthApi?
) {

    fun observeProfile(): Flow<UserProfileRecord?> = profileVault.profileFlow
    fun observePendingSync(): Flow<PendingSyncFlags> = profileVault.pendingSyncFlow

    suspend fun ensureInitialProfile(session: StoredSession): UserProfileRecord =
        withContext(Dispatchers.IO) {
            val existing = profileVault.loadProfile()
            if (existing != null) {
                return@withContext existing
            }

            val detectedCountry = deviceIdentityProvider.detectSilentCountry().isoCode
            val randomSeed = SecureRandom().nextInt()
            val seedRecord = UserProfileRecord(
                displayName = NativeCoreBridge.defaultDisplayName(
                    authProvider = session.authProvider,
                    identifierHint = session.maskedIdentifier
                ),
                username = NativeCoreBridge.generateRandomUsername(randomSeed),
                countryIso = detectedCountry,
                gender = "prefer_not_to_say",
                dateOfBirth = "",
                phoneE164 = if (session.authProvider == "phone_otp") session.maskedIdentifier else "",
                phoneVerified = session.authProvider == "phone_otp",
                bio = "",
                followersCount = 0,
                followingCount = 0,
                avatarPath = "",
                avatarFingerprint = "",
                backgroundPaths = emptyList(),
                backgroundFingerprints = emptyList()
            )
            profileVault.saveProfile(seedRecord)
            seedRecord
        }

    suspend fun refreshProfileFromServer(): ProfileActionOutcome = withContext(Dispatchers.IO) {
        val current = profileVault.loadProfile()
        if (!connectivityObserver.isCurrentlyConnected() || api == null) {
            return@withContext if (current != null) {
                ProfileActionOutcome.Success(current, syncedOnline = false)
            } else {
                ProfileActionOutcome.Error("No internet")
            }
        }

        val session = when (val refresh = authRepository.refreshSessionIfNeeded()) {
            is AuthenticationRepository.RefreshOutcome.Active -> refresh.session
            AuthenticationRepository.RefreshOutcome.Revoked ->
                return@withContext ProfileActionOutcome.Error("Session expired")
        }

        // Flush pending offline changes before pulling server snapshot
        val pending = profileVault.loadPendingSync()
        if (pending.pendingProfileUpdate || pending.pendingAvatarUpload || pending.pendingBackgroundsUpload) {
            ProfileSyncScheduler.enqueueBackgroundSync(context)
        }

        return@withContext try {
            val resp = api.getMyProfile("Bearer ${session.accessToken}")
            if (resp.isSuccessful) {
                val dto = resp.body() ?: return@withContext current?.let {
                    ProfileActionOutcome.Success(it, syncedOnline = true)
                } ?: ProfileActionOutcome.Error(sanitizedFallback())
                val merged = UserProfileRecord(
                    displayName = dto.displayName,
                    username = dto.username,
                    countryIso = dto.countryIso,
                    gender = dto.gender,
                    dateOfBirth = dto.dateOfBirth,
                    phoneE164 = dto.phoneE164,
                    phoneVerified = dto.phoneVerified,
                    bio = dto.bio,
                    followersCount = dto.followersCount,
                    followingCount = dto.followingCount,
                    avatarPath = current?.avatarPath.orEmpty(),
                    avatarFingerprint = dto.avatar?.fingerprint ?: current?.avatarFingerprint.orEmpty(),
                    backgroundPaths = current?.backgroundPaths.orEmpty(),
                    backgroundFingerprints = dto.backgrounds.mapNotNull { it.fingerprint }.ifEmpty {
                        current?.backgroundFingerprints.orEmpty()
                    }
                )
                profileVault.saveProfile(merged)
                ProfileActionOutcome.Success(merged, syncedOnline = true)
            } else {
                ProfileActionOutcome.Error(sanitizedFallback())
            }
        } catch (_: Throwable) {
            if (current != null) {
                ProfileActionOutcome.Success(current, syncedOnline = false)
            } else {
                ProfileActionOutcome.Error("No internet")
            }
        }
    }

    suspend fun saveProfileEdits(
        displayName: String,
        username: String,
        countryIso: String,
        gender: String,
        dateOfBirth: String,
        phoneE164: String,
        phoneVerified: Boolean,
        bio: String
    ): ProfileActionOutcome = withContext(Dispatchers.IO) {
        val cleanName = NativeCoreBridge.sanitizeTextField(displayName, maxChars = 50, allowNewlines = false)
            .ifEmpty { "devuser" }
        val cleanUser = NativeCoreBridge.sanitizeUsername(username)
        if (cleanUser.length < 4) {
            return@withContext ProfileActionOutcome.Error("Username must be at least 4 characters")
        }
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        if (!NativeCoreBridge.isValidDateOfBirth(dateOfBirth, currentYear)) {
            return@withContext ProfileActionOutcome.Error("Enter a valid date of birth (YYYY-MM-DD)")
        }
        val cleanBio = NativeCoreBridge.sanitizeTextField(bio, maxChars = 160, allowNewlines = true)

        val current = profileVault.loadProfile()
        val updated = UserProfileRecord(
            displayName = cleanName,
            username = cleanUser,
            countryIso = countryIso.uppercase(),
            gender = gender,
            dateOfBirth = dateOfBirth,
            phoneE164 = phoneE164,
            phoneVerified = phoneVerified,
            bio = cleanBio,
            followersCount = current?.followersCount ?: 0,
            followingCount = current?.followingCount ?: 0,
            avatarPath = current?.avatarPath.orEmpty(),
            avatarFingerprint = current?.avatarFingerprint.orEmpty(),
            backgroundPaths = current?.backgroundPaths.orEmpty(),
            backgroundFingerprints = current?.backgroundFingerprints.orEmpty()
        )

        // Offline-first immediate encrypted save -> UI updates instantaneously without refresh
        profileVault.saveProfile(updated)
        profileVault.updatePendingSync(profile = true)

        if (api != null && connectivityObserver.isCurrentlyConnected()) {
            val active = authRepository.getActiveVerifiedSession()
            if (active != null) {
                try {
                    val resp = api.updateMyProfile(
                        bearerToken = "Bearer ${active.accessToken}",
                        payload = ProfileUpdatePayload(
                            displayName = cleanName,
                            username = cleanUser,
                            countryIso = updated.countryIso,
                            gender = updated.gender,
                            dateOfBirth = updated.dateOfBirth,
                            bio = cleanBio
                        )
                    )
                    if (resp.isSuccessful) {
                        profileVault.updatePendingSync(profile = false)
                        return@withContext ProfileActionOutcome.Success(updated, syncedOnline = true)
                    } else if (resp.code() == 409) {
                        profileVault.updatePendingSync(profile = false)
                        if (current != null) profileVault.saveProfile(current)
                        return@withContext ProfileActionOutcome.Error("Username is already taken")
                    }
                } catch (_: Throwable) {
                    // Fall through to durable WorkManager background retry
                }
            }
        }

        ProfileSyncScheduler.enqueueBackgroundSync(context)
        ProfileActionOutcome.Success(updated, syncedOnline = false)
    }

    suspend fun saveAndQueueAvatar(processed: ProcessedMediaFile): ProfileActionOutcome =
        withContext(Dispatchers.IO) {
            val current = profileVault.loadProfile() ?: return@withContext ProfileActionOutcome.Error(
                sanitizedFallback()
            )
            val updated = current.copy(
                avatarPath = processed.localPath,
                avatarFingerprint = processed.fingerprintSha256
            )
            profileVault.saveProfile(updated)
            profileVault.updatePendingSync(avatar = true)

            if (api != null && connectivityObserver.isCurrentlyConnected()) {
                val active = authRepository.getActiveVerifiedSession()
                if (active != null) {
                    try {
                        val b64 = Base64.encodeToString(File(processed.localPath).readBytes(), Base64.NO_WRAP)
                        val resp = api.uploadAvatar(
                            bearerToken = "Bearer ${active.accessToken}",
                            payload = MediaUploadItemPayload(ext = processed.ext, dataB64 = b64)
                        )
                        if (resp.isSuccessful) {
                            profileVault.updatePendingSync(avatar = false)
                            return@withContext ProfileActionOutcome.Success(updated, syncedOnline = true)
                        }
                    } catch (_: Throwable) {
                    }
                }
            }

            ProfileSyncScheduler.enqueueBackgroundSync(context)
            ProfileActionOutcome.Success(updated, syncedOnline = false)
        }

    suspend fun saveAndQueueBackgrounds(processedList: List<ProcessedMediaFile>): ProfileActionOutcome =
        withContext(Dispatchers.IO) {
            val capped = processedList.take(5)
            val current = profileVault.loadProfile() ?: return@withContext ProfileActionOutcome.Error(
                sanitizedFallback()
            )
            val updated = current.copy(
                backgroundPaths = capped.map { it.localPath },
                backgroundFingerprints = capped.map { it.fingerprintSha256 }
            )
            profileVault.saveProfile(updated)
            profileVault.updatePendingSync(backgrounds = true)

            if (api != null && connectivityObserver.isCurrentlyConnected()) {
                val active = authRepository.getActiveVerifiedSession()
                if (active != null) {
                    try {
                        val payloadItems = capped.map { item ->
                            MediaUploadItemPayload(
                                ext = item.ext,
                                dataB64 = Base64.encodeToString(File(item.localPath).readBytes(), Base64.NO_WRAP)
                            )
                        }
                        val resp = api.uploadBackgrounds(
                            bearerToken = "Bearer ${active.accessToken}",
                            payload = BackgroundBatchUploadPayload(items = payloadItems)
                        )
                        if (resp.isSuccessful) {
                            profileVault.updatePendingSync(backgrounds = false)
                            return@withContext ProfileActionOutcome.Success(updated, syncedOnline = true)
                        }
                    } catch (_: Throwable) {
                    }
                }
            }

            ProfileSyncScheduler.enqueueBackgroundSync(context)
            ProfileActionOutcome.Success(updated, syncedOnline = false)
        }

    suspend fun markPhoneVerified(phoneE164: String) = withContext(Dispatchers.IO) {
        val current = profileVault.loadProfile() ?: return@withContext
        val updated = current.copy(phoneE164 = phoneE164, phoneVerified = true)
        profileVault.saveProfile(updated)
    }

    private fun sanitizedFallback(): String {
        return if (BuildConfig.DEBUG) "Profile request failed" else "An error has occurred. Try again."
    }
}
