package com.developersforrum.company.app.data.repository

import android.content.Context
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.data.remote.DevHubAuthApi
import com.developersforrum.company.app.data.remote.dto.CreateTicketPayload
import com.developersforrum.company.app.data.remote.dto.UserSettingsDto
import com.developersforrum.company.app.network.ConnectivityObserver
import com.developersforrum.company.app.security.EncryptedSettingsVault
import com.developersforrum.company.app.security.StoredSafetyTicket
import com.developersforrum.company.app.security.StoredSettingsBundle
import com.developersforrum.company.app.security.toStored
import com.developersforrum.company.app.sync.ProfileSyncScheduler
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class StorageUsageBreakdown(
    val cacheBytes: Long = 0L,
    val mediaBytes: Long = 0L,
    val vaultDataBytes: Long = 0L
) {
    val totalUsedBytes: Long get() = cacheBytes + mediaBytes + vaultDataBytes
}

sealed interface TicketSubmissionOutcome {
    data class Recorded(val ticket: StoredSafetyTicket, val syncedOnline: Boolean) : TicketSubmissionOutcome
    data class Rejected(val reason: String) : TicketSubmissionOutcome
}

class SettingsRepository(
    private val context: Context,
    private val settingsVault: EncryptedSettingsVault,
    private val connectivityObserver: ConnectivityObserver,
    private val authRepository: AuthenticationRepository,
    private val api: DevHubAuthApi?
) {

    fun observeBundle(): Flow<StoredSettingsBundle> = settingsVault.bundleFlow
    fun observePendingSync(): Flow<Boolean> = settingsVault.pendingSettingsSyncFlow

    suspend fun refreshFromServer(): Boolean = withContext(Dispatchers.IO) {
        if (api == null || !connectivityObserver.isCurrentlyConnected()) return@withContext false
        val session = when (val refresh = authRepository.refreshSessionIfNeeded()) {
            is AuthenticationRepository.RefreshOutcome.Active -> refresh.session
            AuthenticationRepository.RefreshOutcome.Revoked -> return@withContext false
        }
        val bearer = "Bearer ${session.accessToken}"
        val current = settingsVault.loadBundle()
        val isDirty = settingsVault.isPendingSettingsSync()

        if (isDirty || current.pendingUnblockIds.isNotEmpty() || current.tickets.any { it.pendingUpload }) {
            ProfileSyncScheduler.enqueueBackgroundSync(context)
        }

        return@withContext try {
            val settingsResp = if (!isDirty) api.getMySettings(bearer) else null
            val blockedResp = api.getBlockedAccounts(bearer)
            val ticketsResp = api.getSafetyTickets(bearer)

            val nextSettings = if (settingsResp?.isSuccessful == true) {
                settingsResp.body() ?: current.settings
            } else {
                current.settings
            }
            val nextBlocked = if (blockedResp.isSuccessful) {
                val pending = current.pendingUnblockIds.toSet()
                (blockedResp.body()?.blocked ?: current.blockedAccounts)
                    .filterNot { it.blockedUserId in pending }
            } else {
                current.blockedAccounts
            }
            val nextTickets = if (ticketsResp.isSuccessful) {
                val remoteTickets = (ticketsResp.body()?.tickets ?: emptyList()).map { it.toStored() }
                val pendingLocal = current.tickets.filter { it.pendingUpload }
                pendingLocal + remoteTickets
            } else {
                current.tickets
            }

            settingsVault.saveBundle(
                current.copy(
                    settings = nextSettings,
                    blockedAccounts = nextBlocked,
                    tickets = nextTickets
                )
            )
            true
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun updateSettings(transform: (UserSettingsDto) -> UserSettingsDto): StoredSettingsBundle =
        withContext(Dispatchers.IO) {
            val current = settingsVault.loadBundle()
            val rawNext = transform(current.settings)
            val sanitized = sanitizeSettings(rawNext)
            val updatedBundle = current.copy(settings = sanitized)

            // Offline-first save immediately -> UI updates instantaneously
            settingsVault.saveBundle(updatedBundle, markSettingsDirty = true)

            if (api != null && connectivityObserver.isCurrentlyConnected()) {
                val active = authRepository.getActiveVerifiedSession()
                if (active != null) {
                    try {
                        val resp = api.updateMySettings("Bearer ${active.accessToken}", sanitized)
                        if (resp.isSuccessful) {
                            settingsVault.setPendingSettingsSync(false)
                            return@withContext updatedBundle
                        }
                    } catch (_: Throwable) {
                    }
                }
            }

            ProfileSyncScheduler.enqueueBackgroundSync(context)
            updatedBundle
        }

    suspend fun unblockUser(blockedUserId: String): StoredSettingsBundle = withContext(Dispatchers.IO) {
        val current = settingsVault.loadBundle()
        val updatedBlocked = current.blockedAccounts.filterNot { it.blockedUserId == blockedUserId }
        val nextPending = (current.pendingUnblockIds + blockedUserId).distinct()
        val optimistic = current.copy(
            blockedAccounts = updatedBlocked,
            pendingUnblockIds = nextPending
        )
        settingsVault.saveBundle(optimistic)

        if (api != null && connectivityObserver.isCurrentlyConnected()) {
            val active = authRepository.getActiveVerifiedSession()
            if (active != null) {
                try {
                    val resp = api.unblockAccount("Bearer ${active.accessToken}", blockedUserId)
                    if (resp.isSuccessful) {
                        val synced = optimistic.copy(pendingUnblockIds = nextPending.filterNot { it == blockedUserId })
                        settingsVault.saveBundle(synced)
                        return@withContext synced
                    }
                } catch (_: Throwable) {
                }
            }
        }

        ProfileSyncScheduler.enqueueBackgroundSync(context)
        optimistic
    }

    suspend fun submitSafetyTicket(
        category: String,
        subject: String,
        description: String
    ): TicketSubmissionOutcome = withContext(Dispatchers.IO) {
        val validated = NativeCoreBridge.validateAndSanitizeTicket(category, subject, description)
        if (!validated.valid) {
            return@withContext TicketSubmissionOutcome.Rejected(
                validated.error ?: "Enter a valid subject and description"
            )
        }

        val nowSec = System.currentTimeMillis() / 1000L
        val localTicket = StoredSafetyTicket(
            localId = UUID.randomUUID().toString(),
            remoteId = null,
            category = validated.category,
            subject = validated.subject,
            description = validated.description,
            status = "queued",
            createdAtEpochSec = nowSec,
            pendingUpload = true
        )

        val current = settingsVault.loadBundle()
        val optimisticBundle = current.copy(tickets = listOf(localTicket) + current.tickets)
        settingsVault.saveBundle(optimisticBundle)

        if (api != null && connectivityObserver.isCurrentlyConnected()) {
            val active = authRepository.getActiveVerifiedSession()
            if (active != null) {
                try {
                    val resp = api.createSafetyTicket(
                        bearerToken = "Bearer ${active.accessToken}",
                        payload = CreateTicketPayload(
                            category = validated.category,
                            subject = validated.subject,
                            description = validated.description
                        )
                    )
                    if (resp.isSuccessful) {
                        val dto = resp.body()
                        if (dto != null) {
                            val syncedTicket = dto.toStored()
                            val updatedList = optimisticBundle.tickets.map {
                                if (it.localId == localTicket.localId) syncedTicket else it
                            }
                            settingsVault.saveBundle(optimisticBundle.copy(tickets = updatedList))
                            return@withContext TicketSubmissionOutcome.Recorded(syncedTicket, syncedOnline = true)
                        }
                    }
                } catch (_: Throwable) {
                }
            }
        }

        ProfileSyncScheduler.enqueueBackgroundSync(context)
        TicketSubmissionOutcome.Recorded(localTicket, syncedOnline = false)
    }

    suspend fun measureStorageUsage(): StorageUsageBreakdown = withContext(Dispatchers.IO) {
        val cacheBytes = dirSize(context.cacheDir) + dirSize(context.codeCacheDir)
        val mediaDir = File(context.filesDir, "profile_media")
        val mediaBytes = dirSize(mediaDir)
        val datastoreDir = File(context.filesDir, "datastore")
        val vaultBytes = dirSize(datastoreDir)
        StorageUsageBreakdown(
            cacheBytes = cacheBytes,
            mediaBytes = mediaBytes,
            vaultDataBytes = vaultBytes
        )
    }

    suspend fun clearAppCache(): StorageUsageBreakdown = withContext(Dispatchers.IO) {
        deleteChildren(context.cacheDir)
        deleteChildren(context.codeCacheDir)
        measureStorageUsage()
    }

    fun buildProfileShareUrl(username: String): String {
        val cleanHandle = NativeCoreBridge.sanitizeUsername(username).ifEmpty { "devuser" }
        val configured = BuildConfig.DEVHUB_API_BASE_URL.trim().trimEnd('/')
        return if (configured.startsWith("https://")) {
            "$configured/u/$cleanHandle"
        } else {
            "https://devhub.developersforrum.com/u/$cleanHandle"
        }
    }

    private fun sanitizeSettings(dto: UserSettingsDto): UserSettingsDto = dto.copy(
        whoViewProfile = NativeCoreBridge.sanitizeAudience(dto.whoViewProfile, allowFriends = true),
        whoMessageRequest = NativeCoreBridge.sanitizeAudience(dto.whoMessageRequest, allowFriends = true),
        whoCopyMessages = NativeCoreBridge.sanitizeAudience(dto.whoCopyMessages, allowFriends = true),
        whoDownloadMedia = NativeCoreBridge.sanitizeAudience(dto.whoDownloadMedia, allowFriends = true),
        whoForwardMessages = NativeCoreBridge.sanitizeAudience(dto.whoForwardMessages, allowFriends = true),
        whoScreenshotChats = NativeCoreBridge.sanitizeAudience(dto.whoScreenshotChats, allowFriends = false),
        whoSeeFollowers = NativeCoreBridge.sanitizeAudience(dto.whoSeeFollowers, allowFriends = true),
        whoSeeSubscribers = NativeCoreBridge.sanitizeAudience(dto.whoSeeSubscribers, allowFriends = true),
        whoLastSeen = NativeCoreBridge.sanitizeAudience(dto.whoLastSeen, allowFriends = true),
        appearanceMode = NativeCoreBridge.sanitizeThemeMode(dto.appearanceMode),
        downloadMaxMb = NativeCoreBridge.sanitizeDownloadMaxMb(dto.downloadMaxMb),
        qrColorHex = NativeCoreBridge.sanitizeQrColorHex(dto.qrColorHex)
    )

    private fun dirSize(file: File?): Long {
        if (file == null || !file.exists()) return 0L
        if (file.isFile) return file.length()
        val children = file.listFiles() ?: return 0L
        var sum = 0L
        for (child in children) {
            sum += dirSize(child)
        }
        return sum
    }

    private fun deleteChildren(dir: File?) {
        if (dir == null || !dir.exists()) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            child.deleteRecursively()
        }
    }
}
