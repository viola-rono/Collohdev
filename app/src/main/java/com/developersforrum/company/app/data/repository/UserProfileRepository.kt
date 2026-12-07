package com.developersforrum.company.app.data.repository

import android.content.Context
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.data.remote.DevHubAuthApi
import com.developersforrum.company.app.data.remote.dto.BlockedAccountDto
import com.developersforrum.company.app.data.remote.dto.CommunityUserDto
import com.developersforrum.company.app.data.remote.dto.NicknamePayload
import com.developersforrum.company.app.data.remote.dto.PublicUserProfileDto
import com.developersforrum.company.app.data.remote.dto.UserReportPayload
import com.developersforrum.company.app.network.ConnectivityObserver
import com.developersforrum.company.app.security.CachedConnectionList
import com.developersforrum.company.app.security.EncryptedCommunityVault
import com.developersforrum.company.app.security.EncryptedSettingsVault
import com.developersforrum.company.app.security.EncryptedUserProfileVault
import com.developersforrum.company.app.security.PendingBlockMutation
import com.developersforrum.company.app.security.PendingNicknameMutation
import com.developersforrum.company.app.security.PendingUserReport
import com.developersforrum.company.app.sync.ProfileSyncScheduler
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.UUID

sealed interface PublicProfileLoadOutcome {
    data class Success(val profile: PublicUserProfileDto, val offlineCache: Boolean) : PublicProfileLoadOutcome
    data object NoInternetEmpty : PublicProfileLoadOutcome
    data class RestrictedOrBlocked(val reason: String) : PublicProfileLoadOutcome
    data class Error(val message: String, val cached: PublicUserProfileDto?) : PublicProfileLoadOutcome
}

sealed interface ConnectionsLoadOutcome {
    data class Loaded(val allowed: Boolean, val users: List<CommunityUserDto>, val offline: Boolean) : ConnectionsLoadOutcome
    data class Error(val message: String, val cached: CachedConnectionList?) : ConnectionsLoadOutcome
}

sealed interface ReportSubmitOutcome {
    data class Submitted(val referenceId: String, val syncedOnline: Boolean) : ReportSubmitOutcome
    data class Error(val message: String) : ReportSubmitOutcome
}

class UserProfileRepository(
    private val context: Context,
    private val userProfileVault: EncryptedUserProfileVault,
    private val communityVault: EncryptedCommunityVault,
    private val settingsVault: EncryptedSettingsVault,
    private val connectivityObserver: ConnectivityObserver,
    private val authRepository: AuthenticationRepository,
    private val communityRepository: CommunityRepository,
    private val api: DevHubAuthApi?
) {

    suspend fun getCachedProfile(userId: String): PublicUserProfileDto? = withContext(Dispatchers.IO) {
        val blockedIds = settingsVault.loadBundle().blockedAccounts.map { it.blockedUserId }.toSet()
        if (userId in blockedIds) return@withContext null

        val bundle = userProfileVault.loadBundle()
        val stored = bundle.profiles[userId] ?: return@withContext null
        val nick = bundle.nicknames[userId]
        val pendingMut = communityVault.loadBundle().pendingMutations.firstOrNull { it.targetUserId == userId }
        val effectiveFollow = pendingMut?.follow ?: stored.iFollowThem
        val rel = NativeCoreBridge.CommunityRelationship.fromFlags(effectiveFollow, stored.theyFollowMe).wire
        stored.copy(
            nickname = nick ?: stored.nickname,
            iFollowThem = effectiveFollow,
            relationshipState = rel
        )
    }

    suspend fun getCachedProfileByUsername(username: String): PublicUserProfileDto? = withContext(Dispatchers.IO) {
        val clean = NativeCoreBridge.sanitizeUsername(username)
        val bundle = userProfileVault.loadBundle()
        val match = bundle.profiles.values.firstOrNull { it.username.equals(clean, ignoreCase = true) }
            ?: return@withContext null
        getCachedProfile(match.userId)
    }

    suspend fun fetchProfile(
        userId: String?,
        username: String?,
        seedUser: CommunityUserDto?
    ): PublicProfileLoadOutcome = withContext(Dispatchers.IO) {
        val blockedIds = settingsVault.loadBundle().blockedAccounts.map { it.blockedUserId }.toSet()
        if (userId != null && userId in blockedIds) {
            return@withContext PublicProfileLoadOutcome.RestrictedOrBlocked("Profile unavailable")
        }

        val bundle = userProfileVault.loadBundle()
        val cached = when {
            userId != null -> getCachedProfile(userId)
            !username.isNullOrBlank() -> getCachedProfileByUsername(username)
            else -> null
        } ?: seedUser?.let { seed ->
            val nick = bundle.nicknames[seed.userId]
            PublicUserProfileDto(
                userId = seed.userId,
                displayName = seed.displayName,
                nickname = nick,
                username = seed.username,
                avatarUrl = seed.avatarUrl,
                iFollowThem = seed.iFollowThem,
                theyFollowMe = seed.theyFollowMe,
                relationshipState = seed.relationshipState
            )
        }

        if (!connectivityObserver.isCurrentlyConnected()) {
            return@withContext if (cached != null) {
                PublicProfileLoadOutcome.Success(cached, offlineCache = true)
            } else {
                PublicProfileLoadOutcome.NoInternetEmpty
            }
        }

        val remoteApi = api
        if (remoteApi == null) {
            return@withContext if (cached != null) {
                PublicProfileLoadOutcome.Success(cached, offlineCache = true)
            } else if (!BuildConfig.DEBUG) {
                PublicProfileLoadOutcome.Error("An error has occurred. Try again later.", null)
            } else {
                PublicProfileLoadOutcome.NoInternetEmpty
            }
        }

        val session = when (val refresh = authRepository.refreshSessionIfNeeded()) {
            is AuthenticationRepository.RefreshOutcome.Active -> refresh.session
            AuthenticationRepository.RefreshOutcome.Revoked -> {
                return@withContext PublicProfileLoadOutcome.Error("An error has occurred. Try again later.", cached)
            }
        }

        return@withContext try {
            val resp = when {
                !userId.isNullOrBlank() -> remoteApi.getPublicUserProfile("Bearer ${session.accessToken}", userId)
                !username.isNullOrBlank() -> remoteApi.getPublicUserProfileByUsername(
                    "Bearer ${session.accessToken}",
                    NativeCoreBridge.sanitizeUsername(username)
                )
                else -> return@withContext PublicProfileLoadOutcome.Error("An error has occurred. Try again later.", cached)
            }
            val body = resp.body()
            when {
                resp.isSuccessful && body != null -> {
                    val freshBundle = userProfileVault.loadBundle()
                    val pendingNick = freshBundle.pendingNicknames.firstOrNull { it.targetUserId == body.userId }
                    val pendingFollow = communityVault.loadBundle().pendingMutations.firstOrNull { it.targetUserId == body.userId }
                    val resolvedNick = pendingNick?.nickname?.ifBlank { null } ?: body.nickname
                    val resolvedFollow = pendingFollow?.follow ?: body.iFollowThem
                    val resolvedRel = NativeCoreBridge.CommunityRelationship.fromFlags(resolvedFollow, body.theyFollowMe).wire
                    val merged = body.copy(
                        nickname = resolvedNick,
                        iFollowThem = resolvedFollow,
                        relationshipState = resolvedRel
                    )
                    val nextNicknames = freshBundle.nicknames.toMutableMap()
                    if (resolvedNick.isNullOrBlank()) nextNicknames.remove(body.userId)
                    else nextNicknames[body.userId] = resolvedNick

                    userProfileVault.saveBundle(
                        freshBundle.copy(
                            profiles = freshBundle.profiles + (body.userId to merged),
                            nicknames = nextNicknames
                        )
                    )
                    PublicProfileLoadOutcome.Success(merged, offlineCache = false)
                }
                resp.code() == 403 || resp.code() == 404 -> {
                    PublicProfileLoadOutcome.RestrictedOrBlocked("Profile unavailable")
                }
                else -> {
                    PublicProfileLoadOutcome.Error("An error has occurred. Try again later.", cached)
                }
            }
        } catch (ex: IOException) {
            if (isUnreachable(ex) || !connectivityObserver.isCurrentlyConnected()) {
                if (cached != null) PublicProfileLoadOutcome.Success(cached, offlineCache = true)
                else PublicProfileLoadOutcome.NoInternetEmpty
            } else {
                PublicProfileLoadOutcome.Error("An error has occurred. Try again later.", cached)
            }
        } catch (_: Throwable) {
            PublicProfileLoadOutcome.Error("An error has occurred. Try again later.", cached)
        }
    }

    suspend fun toggleFollow(profile: PublicUserProfileDto): FollowToggleOutcome = withContext(Dispatchers.IO) {
        val dto = CommunityUserDto(
            userId = profile.userId,
            displayName = profile.displayName,
            username = profile.username,
            avatarUrl = profile.avatarUrl,
            iFollowThem = profile.iFollowThem,
            theyFollowMe = profile.theyFollowMe,
            relationshipState = profile.relationshipState
        )
        val outcome = communityRepository.toggleFollow(dto)
        if (outcome is FollowToggleOutcome.Updated) {
            val freshBundle = userProfileVault.loadBundle()
            val updatedUser = outcome.users.firstOrNull { it.userId == profile.userId }
            val nextFollow = updatedUser?.iFollowThem ?: !profile.iFollowThem
            val delta = if (nextFollow == profile.iFollowThem) 0 else if (nextFollow) 1 else -1
            val updatedProfile = profile.copy(
                iFollowThem = nextFollow,
                relationshipState = updatedUser?.relationshipState
                    ?: NativeCoreBridge.CommunityRelationship.fromFlags(nextFollow, profile.theyFollowMe).wire,
                followersCount = (profile.followersCount + delta).coerceAtLeast(0)
            )
            userProfileVault.saveBundle(
                freshBundle.copy(profiles = freshBundle.profiles + (profile.userId to updatedProfile))
            )
        }
        outcome
    }

    suspend fun updateNickname(profile: PublicUserProfileDto, rawNickname: String): PublicUserProfileDto =
        withContext(Dispatchers.IO) {
            val clean = NativeCoreBridge.sanitizeNickname(rawNickname)
            val bundle = userProfileVault.loadBundle()
            val nextNicknames = bundle.nicknames.toMutableMap()
            if (clean.isEmpty()) nextNicknames.remove(profile.userId)
            else nextNicknames[profile.userId] = clean

            // Real displayName is NEVER modified
            val updatedProfile = profile.copy(nickname = clean.ifEmpty { null })
            val nextPending = bundle.pendingNicknames.filterNot { it.targetUserId == profile.userId } +
                PendingNicknameMutation(profile.userId, clean, System.currentTimeMillis())

            userProfileVault.saveBundle(
                bundle.copy(
                    profiles = bundle.profiles + (profile.userId to updatedProfile),
                    nicknames = nextNicknames,
                    pendingNicknames = nextPending
                )
            )

            val remoteApi = api
            if (remoteApi != null && connectivityObserver.isCurrentlyConnected()) {
                val active = authRepository.getActiveVerifiedSession()
                if (active != null) {
                    try {
                        val resp = remoteApi.updateUserNickname(
                            bearerToken = "Bearer ${active.accessToken}",
                            userId = profile.userId,
                            payload = NicknamePayload(nickname = clean)
                        )
                        if (resp.isSuccessful) {
                            val syncedBundle = userProfileVault.loadBundle()
                            userProfileVault.saveBundle(
                                syncedBundle.copy(
                                    pendingNicknames = syncedBundle.pendingNicknames.filterNot { it.targetUserId == profile.userId }
                                )
                            )
                            return@withContext updatedProfile
                        }
                    } catch (_: Throwable) {
                    }
                }
            }

            if (remoteApi != null) {
                ProfileSyncScheduler.enqueueBackgroundSync(context)
            }
            updatedProfile
        }

    suspend fun fetchConnections(
        targetUserId: String,
        type: String
    ): ConnectionsLoadOutcome = withContext(Dispatchers.IO) {
        val cacheKey = "${targetUserId}_$type"
        val blockedIds = settingsVault.loadBundle().blockedAccounts.map { it.blockedUserId }.toSet()
        val cachedRaw = userProfileVault.loadBundle().connectionsCache[cacheKey]
        val cached = cachedRaw?.copy(users = cachedRaw.users.filterNot { it.userId in blockedIds })

        if (!connectivityObserver.isCurrentlyConnected() || api == null) {
            return@withContext if (cached != null) {
                ConnectionsLoadOutcome.Loaded(cached.allowed, cached.users, offline = true)
            } else {
                ConnectionsLoadOutcome.Error("No internet", null)
            }
        }

        val session = authRepository.getActiveVerifiedSession()
            ?: return@withContext ConnectionsLoadOutcome.Error("An error has occurred. Try again later.", cached)

        return@withContext try {
            val resp = api.getUserConnections("Bearer ${session.accessToken}", targetUserId, type)
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                val filteredUsers = body.users.filterNot { it.userId in blockedIds }
                val storedList = CachedConnectionList(allowed = body.allowed, users = filteredUsers)
                val freshBundle = userProfileVault.loadBundle()
                userProfileVault.saveBundle(
                    freshBundle.copy(connectionsCache = freshBundle.connectionsCache + (cacheKey to storedList))
                )
                ConnectionsLoadOutcome.Loaded(body.allowed, filteredUsers, offline = false)
            } else {
                ConnectionsLoadOutcome.Error("An error has occurred. Try again later.", cached)
            }
        } catch (_: Throwable) {
            if (cached != null) {
                ConnectionsLoadOutcome.Loaded(cached.allowed, cached.users, offline = true)
            } else {
                ConnectionsLoadOutcome.Error("An error has occurred. Try again later.", null)
            }
        }
    }

    suspend fun blockUser(profile: PublicUserProfileDto): Boolean = withContext(Dispatchers.IO) {
        val nowSec = System.currentTimeMillis() / 1000L
        val blockedEntry = BlockedAccountDto(
            blockedUserId = profile.userId,
            username = profile.username,
            displayName = profile.displayName,
            blockedAtEpochSec = nowSec
        )

        // 1. Add to EncryptedSettingsVault immediately so Settings -> Blocked Accounts updates instantaneously
        val settingsBundle = settingsVault.loadBundle()
        val updatedBlockedList = (listOf(blockedEntry) +
            settingsBundle.blockedAccounts.filterNot { it.blockedUserId == profile.userId })
        settingsVault.saveBundle(
            settingsBundle.copy(
                blockedAccounts = updatedBlockedList,
                pendingUnblockIds = settingsBundle.pendingUnblockIds.filterNot { it == profile.userId }
            )
        )

        // 2. Remove from EncryptedCommunityVault & pending follow mutations immediately
        val commBundle = communityVault.loadBundle()
        communityVault.saveBundle(
            commBundle.copy(
                users = commBundle.users.filterNot { it.userId == profile.userId },
                pendingMutations = commBundle.pendingMutations.filterNot { it.targetUserId == profile.userId }
            )
        )

        // 3. Remove cached profile/connections for blocked user & queue block request offline
        val profileBundle = userProfileVault.loadBundle()
        val nextProfiles = profileBundle.profiles - profile.userId
        val nextPendingBlocks = profileBundle.pendingBlocks.filterNot { it.targetUserId == profile.userId } +
            PendingBlockMutation(profile.userId, profile.username, profile.displayName, System.currentTimeMillis())
        userProfileVault.saveBundle(
            profileBundle.copy(profiles = nextProfiles, pendingBlocks = nextPendingBlocks)
        )

        val remoteApi = api
        if (remoteApi != null && connectivityObserver.isCurrentlyConnected()) {
            val active = authRepository.getActiveVerifiedSession()
            if (active != null) {
                try {
                    val resp = remoteApi.blockUser("Bearer ${active.accessToken}", profile.userId)
                    if (resp.isSuccessful) {
                        val synced = userProfileVault.loadBundle()
                        userProfileVault.saveBundle(
                            synced.copy(pendingBlocks = synced.pendingBlocks.filterNot { it.targetUserId == profile.userId })
                        )
                        return@withContext true
                    }
                } catch (_: Throwable) {
                }
            }
        }

        if (remoteApi != null) {
            ProfileSyncScheduler.enqueueBackgroundSync(context)
        }
        true
    }

    suspend fun submitUserReport(
        targetUserId: String,
        reason: String,
        details: String
    ): ReportSubmitOutcome = withContext(Dispatchers.IO) {
        val checked = NativeCoreBridge.validateAndSanitizeUserReport(reason, details)
        if (!checked.valid) {
            return@withContext ReportSubmitOutcome.Error("Please provide a reason and details")
        }

        val localId = UUID.randomUUID().toString()
        val bundle = userProfileVault.loadBundle()
        val pendingItem = PendingUserReport(
            localId = localId,
            targetUserId = targetUserId,
            reason = checked.reason,
            details = checked.details,
            createdAtMs = System.currentTimeMillis()
        )
        userProfileVault.saveBundle(bundle.copy(pendingReports = bundle.pendingReports + pendingItem))

        val remoteApi = api
        if (remoteApi != null && connectivityObserver.isCurrentlyConnected()) {
            val active = authRepository.getActiveVerifiedSession()
            if (active != null) {
                try {
                    val resp = remoteApi.reportUser(
                        bearerToken = "Bearer ${active.accessToken}",
                        userId = targetUserId,
                        payload = UserReportPayload(reason = checked.reason, details = checked.details)
                    )
                    val body = resp.body()
                    if (resp.isSuccessful && body != null) {
                        val synced = userProfileVault.loadBundle()
                        userProfileVault.saveBundle(
                            synced.copy(pendingReports = synced.pendingReports.filterNot { it.localId == localId })
                        )
                        return@withContext ReportSubmitOutcome.Submitted(body.reportId, syncedOnline = true)
                    } else if (resp.code() == 429) {
                        val synced = userProfileVault.loadBundle()
                        userProfileVault.saveBundle(
                            synced.copy(pendingReports = synced.pendingReports.filterNot { it.localId == localId })
                        )
                        return@withContext ReportSubmitOutcome.Error("An error has occurred. Try again later.")
                    }
                } catch (_: Throwable) {
                }
            }
        }

        if (remoteApi != null) {
            ProfileSyncScheduler.enqueueBackgroundSync(context)
        }
        ReportSubmitOutcome.Submitted(referenceId = localId.take(8).uppercase(), syncedOnline = false)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        userProfileVault.clearAll()
    }

    private fun isUnreachable(ex: IOException): Boolean {
        return ex is UnknownHostException || ex is ConnectException || ex is NoRouteToHostException
    }
}
