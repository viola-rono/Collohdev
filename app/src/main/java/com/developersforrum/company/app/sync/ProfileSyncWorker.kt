package com.developersforrum.company.app.sync

import android.content.Context
import android.util.Base64
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.developersforrum.company.app.data.remote.NetworkClientFactory
import com.developersforrum.company.app.data.remote.dto.BackgroundBatchUploadPayload
import com.developersforrum.company.app.data.remote.dto.CreateTicketPayload
import com.developersforrum.company.app.data.remote.dto.FollowTargetPayload
import com.developersforrum.company.app.data.remote.dto.MediaUploadItemPayload
import com.developersforrum.company.app.data.remote.dto.NicknamePayload
import com.developersforrum.company.app.data.remote.dto.ProfileUpdatePayload
import com.developersforrum.company.app.data.remote.dto.UserReportPayload
import com.developersforrum.company.app.data.repository.AuthenticationRepository
import com.developersforrum.company.app.network.ConnectivityObserver
import com.developersforrum.company.app.security.DeviceIdentityProvider
import com.developersforrum.company.app.security.EncryptedCommunityVault
import com.developersforrum.company.app.security.EncryptedProfileVault
import com.developersforrum.company.app.security.EncryptedSessionVault
import com.developersforrum.company.app.security.EncryptedSettingsVault
import com.developersforrum.company.app.security.EncryptedUserProfileVault
import com.developersforrum.company.app.security.PendingBlockMutation
import com.developersforrum.company.app.security.PendingFollowMutation
import com.developersforrum.company.app.security.PendingNicknameMutation
import com.developersforrum.company.app.security.PendingUserReport
import com.developersforrum.company.app.security.toStored
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

object ProfileSyncScheduler {

    private const val UNIQUE_SYNC_WORK = "devhub_profile_offline_sync"

    fun enqueueBackgroundSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<ProfileSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_SYNC_WORK,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}

/**
 * Durable WorkManager worker that runs even after the app is closed whenever internet returns,
 * refreshing the device-bound token if needed and syncing queued profile, media, settings, and tickets.
 */
class ProfileSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val deviceProvider = DeviceIdentityProvider(applicationContext)
        val sessionVault = EncryptedSessionVault(applicationContext, deviceProvider)
        val profileVault = EncryptedProfileVault(applicationContext)
        val settingsVault = EncryptedSettingsVault(applicationContext)
        val communityVault = EncryptedCommunityVault(applicationContext)
        val userProfileVault = EncryptedUserProfileVault(applicationContext)
        val postVault = com.developersforrum.company.app.security.EncryptedPostVault(applicationContext)
        val connectivity = ConnectivityObserver(applicationContext)
        val api = NetworkClientFactory.createAuthApi(deviceProvider)

        val pending = profileVault.loadPendingSync()
        val settingsDirty = settingsVault.isPendingSettingsSync()
        val settingsBundle = settingsVault.loadBundle()
        val communityBundle = communityVault.loadBundle()
        val userProfilesBundle = userProfileVault.loadBundle()
        val pendingPosts = postVault.loadPosts().filter { it.pendingSync }
        val hasPendingSettingsWork = settingsDirty ||
            settingsBundle.pendingUnblockIds.isNotEmpty() ||
            settingsBundle.tickets.any { it.pendingUpload }
        val hasPendingCommunityWork = communityBundle.pendingMutations.isNotEmpty()
        val hasPendingUserProfileWork = userProfilesBundle.pendingNicknames.isNotEmpty() ||
            userProfilesBundle.pendingBlocks.isNotEmpty() ||
            userProfilesBundle.pendingReports.isNotEmpty()
        val hasPendingPosts = pendingPosts.isNotEmpty()

        if (!pending.pendingProfileUpdate && !pending.pendingAvatarUpload &&
            !pending.pendingBackgroundsUpload && !hasPendingSettingsWork &&
            !hasPendingCommunityWork && !hasPendingUserProfileWork && !hasPendingPosts
        ) {
            return Result.success()
        }

        if (api == null) {
            return Result.success()
        }

        if (!connectivity.isCurrentlyConnected()) {
            return Result.retry()
        }

        val authRepo = AuthenticationRepository(deviceProvider, sessionVault, connectivity, api)
        val session = when (val refresh = authRepo.refreshSessionIfNeeded()) {
            is AuthenticationRepository.RefreshOutcome.Active -> refresh.session
            AuthenticationRepository.RefreshOutcome.Revoked -> return Result.failure()
        }

        val bearer = "Bearer ${session.accessToken}"
        val profile = profileVault.loadProfile()

        return try {
            if (profile != null && pending.pendingProfileUpdate) {
                val resp = api.updateMyProfile(
                    bearerToken = bearer,
                    payload = ProfileUpdatePayload(
                        displayName = profile.displayName,
                        username = profile.username,
                        countryIso = profile.countryIso,
                        gender = profile.gender,
                        dateOfBirth = profile.dateOfBirth,
                        bio = profile.bio
                    )
                )
                when {
                    resp.isSuccessful -> profileVault.updatePendingSync(profile = false)
                    resp.code() in 400..499 && resp.code() != 408 && resp.code() != 429 ->
                        return Result.failure()
                    else -> return Result.retry()
                }
            }

            if (profile != null && pending.pendingAvatarUpload && profile.avatarPath.isNotEmpty()) {
                val file = File(profile.avatarPath)
                if (file.exists()) {
                    val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                    val resp = api.uploadAvatar(
                        bearerToken = bearer,
                        payload = MediaUploadItemPayload(ext = ".webp", dataB64 = b64)
                    )
                    if (resp.isSuccessful) {
                        profileVault.updatePendingSync(avatar = false)
                    } else if (resp.code() >= 500 || resp.code() == 429) {
                        return Result.retry()
                    }
                } else {
                    profileVault.updatePendingSync(avatar = false)
                }
            }

            if (profile != null && pending.pendingBackgroundsUpload && profile.backgroundPaths.isNotEmpty()) {
                val items = profile.backgroundPaths.take(5).mapNotNull { path ->
                    val f = File(path)
                    if (f.exists()) {
                        MediaUploadItemPayload(
                            ext = ".webp",
                            dataB64 = Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
                        )
                    } else {
                        null
                    }
                }
                if (items.isNotEmpty()) {
                    val resp = api.uploadBackgrounds(
                        bearerToken = bearer,
                        payload = BackgroundBatchUploadPayload(items = items)
                    )
                    if (resp.isSuccessful) {
                        profileVault.updatePendingSync(backgrounds = false)
                    } else if (resp.code() >= 500 || resp.code() == 429) {
                        return Result.retry()
                    }
                } else {
                    profileVault.updatePendingSync(backgrounds = false)
                }
            }

            if (settingsDirty) {
                val resp = api.updateMySettings(bearer, settingsBundle.settings)
                if (resp.isSuccessful) {
                    settingsVault.setPendingSettingsSync(false)
                } else if (resp.code() >= 500 || resp.code() == 429) {
                    return Result.retry()
                }
            }

            var mutableBundle = settingsVault.loadBundle()
            if (mutableBundle.pendingUnblockIds.isNotEmpty()) {
                val remainingUnblocks = mutableListOf<String>()
                for (blockedId in mutableBundle.pendingUnblockIds) {
                    val resp = api.unblockAccount(bearer, blockedId)
                    if (!resp.isSuccessful && (resp.code() >= 500 || resp.code() == 429)) {
                        remainingUnblocks.add(blockedId)
                    }
                }
                mutableBundle = mutableBundle.copy(pendingUnblockIds = remainingUnblocks)
                settingsVault.saveBundle(mutableBundle)
                if (remainingUnblocks.isNotEmpty()) return Result.retry()
            }

            if (mutableBundle.tickets.any { it.pendingUpload }) {
                var retryNeeded = false
                val updatedTickets = mutableBundle.tickets.map { ticket ->
                    if (!ticket.pendingUpload) {
                        ticket
                    } else {
                        val resp = api.createSafetyTicket(
                            bearerToken = bearer,
                            payload = CreateTicketPayload(
                                category = ticket.category,
                                subject = ticket.subject,
                                description = ticket.description
                            )
                        )
                        val body = resp.body()
                        if (resp.isSuccessful && body != null) {
                            body.toStored()
                        } else {
                            if (resp.code() >= 500 || resp.code() == 429) retryNeeded = true
                            ticket
                        }
                    }
                }
                settingsVault.saveBundle(mutableBundle.copy(tickets = updatedTickets))
                if (retryNeeded) return Result.retry()
            }

            if (communityBundle.pendingMutations.isNotEmpty()) {
                val remainingFollows = mutableListOf<PendingFollowMutation>()
                for (mut in communityBundle.pendingMutations) {
                    val payload = FollowTargetPayload(targetUserId = mut.targetUserId)
                    val resp = if (mut.follow) api.followUser(bearer, payload) else api.unfollowUser(bearer, payload)
                    if (!resp.isSuccessful && resp.code() >= 500) {
                        remainingFollows.add(mut)
                    }
                }
                communityVault.saveBundle(communityBundle.copy(pendingMutations = remainingFollows))
                if (remainingFollows.isNotEmpty()) return Result.retry()
            }

            if (hasPendingUserProfileWork) {
                var upBundle = userProfileVault.loadBundle()
                val remNicks = mutableListOf<PendingNicknameMutation>()
                for (n in upBundle.pendingNicknames) {
                    val resp = api.updateUserNickname(bearer, n.targetUserId, NicknamePayload(n.nickname))
                    if (!resp.isSuccessful && resp.code() >= 500) remNicks.add(n)
                }

                val remBlocks = mutableListOf<PendingBlockMutation>()
                for (b in upBundle.pendingBlocks) {
                    val resp = api.blockUser(bearer, b.targetUserId)
                    if (!resp.isSuccessful && resp.code() >= 500) remBlocks.add(b)
                }

                val remReports = mutableListOf<PendingUserReport>()
                for (r in upBundle.pendingReports) {
                    val resp = api.reportUser(bearer, r.targetUserId, UserReportPayload(r.reason, r.details))
                    if (!resp.isSuccessful && (resp.code() >= 500 || resp.code() == 429)) remReports.add(r)
                }

                upBundle = userProfileVault.loadBundle().copy(
                    pendingNicknames = remNicks,
                    pendingBlocks = remBlocks,
                    pendingReports = remReports
                )
                userProfileVault.saveBundle(upBundle)
                if (remNicks.isNotEmpty() || remBlocks.isNotEmpty() || remReports.isNotEmpty()) {
                    return Result.retry()
                }
            }

            if (hasPendingPosts) {
                var retryPost = false
                val allPosts = postVault.loadPosts().toMutableList()
                for (i in allPosts.indices) {
                    val p = allPosts[i]
                    if (p.pendingSync) {
                        val synced = com.developersforrum.company.app.data.repository.PostRepository.tryUploadAndPublish(
                            api = api,
                            bearer = bearer,
                            record = p
                        )
                        if (synced != null) {
                            allPosts[i] = synced
                        } else {
                            retryPost = true
                        }
                    }
                }
                postVault.savePosts(allPosts)
                if (retryPost) return Result.retry()
            }

            Result.success()
        } catch (_: IOException) {
            Result.retry()
        } catch (_: Throwable) {
            Result.retry()
        }
    }
}
