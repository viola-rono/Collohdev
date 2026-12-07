package com.developersforrum.company.app.data.repository

import android.content.Context
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.data.remote.DevHubAuthApi
import com.developersforrum.company.app.data.remote.dto.CommunityUserDto
import com.developersforrum.company.app.data.remote.dto.FollowTargetPayload
import com.developersforrum.company.app.network.ConnectivityObserver
import com.developersforrum.company.app.security.EncryptedCommunityVault
import com.developersforrum.company.app.security.EncryptedSettingsVault
import com.developersforrum.company.app.security.PendingFollowMutation
import com.developersforrum.company.app.security.StoredCommunityBundle
import com.developersforrum.company.app.security.StoredFollowEvent
import com.developersforrum.company.app.sync.ProfileSyncScheduler
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

sealed interface CommunityFetchOutcome {
    data class Success(val users: List<CommunityUserDto>, val fromCache: Boolean) : CommunityFetchOutcome
    data class OfflineWithCache(val users: List<CommunityUserDto>) : CommunityFetchOutcome
    data object NoInternetEmpty : CommunityFetchOutcome
    data class Error(val message: String, val cachedUsers: List<CommunityUserDto>) : CommunityFetchOutcome
}

sealed interface FollowToggleOutcome {
    data class Updated(val users: List<CommunityUserDto>, val syncedOnline: Boolean) : FollowToggleOutcome
    data class RateLimitedOrRiskBlocked(val message: String) : FollowToggleOutcome
    data class Error(val message: String) : FollowToggleOutcome
}

class CommunityRepository(
    private val context: Context,
    private val communityVault: EncryptedCommunityVault,
    private val connectivityObserver: ConnectivityObserver,
    private val authRepository: AuthenticationRepository,
    private val api: DevHubAuthApi?
) {

    private val settingsVault = EncryptedSettingsVault(context)

    fun observeBundle(): Flow<StoredCommunityBundle> = communityVault.bundleFlow

    fun observePendingMutationsCount(): Flow<Int> =
        communityVault.bundleFlow.map { it.pendingMutations.size }

    suspend fun getCachedUsers(): List<CommunityUserDto> = withContext(Dispatchers.IO) {
        val blockedIds = settingsVault.loadBundle().blockedAccounts.map { it.blockedUserId }.toSet()
        communityVault.loadBundle().users.filterNot { blockedIds.contains(it.userId) }
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        communityVault.clearAll()
    }

    suspend fun currentBearerToken(): String? = withContext(Dispatchers.IO) {
        when (val res = authRepository.refreshSessionIfNeeded()) {
            is AuthenticationRepository.RefreshOutcome.Active -> res.session.accessToken
            AuthenticationRepository.RefreshOutcome.Revoked -> null
        }
    }

    suspend fun refreshUsers(): CommunityFetchOutcome = withContext(Dispatchers.IO) {
        val bundle = communityVault.loadBundle()
        val blockedIds = settingsVault.loadBundle().blockedAccounts.map { it.blockedUserId }.toSet()
        val cached = applyPendingMutations(bundle.users, bundle.pendingMutations)
            .filterNot { blockedIds.contains(it.userId) }

        if (!connectivityObserver.isCurrentlyConnected()) {
            return@withContext if (cached.isNotEmpty()) {
                CommunityFetchOutcome.OfflineWithCache(cached)
            } else {
                CommunityFetchOutcome.NoInternetEmpty
            }
        }

        val remoteApi = api
        if (remoteApi == null) {
            return@withContext if (!BuildConfig.DEBUG) {
                if (cached.isNotEmpty()) {
                    CommunityFetchOutcome.OfflineWithCache(cached)
                } else {
                    CommunityFetchOutcome.Error("An error has occurred. Try again later.", emptyList())
                }
            } else {
                CommunityFetchOutcome.Success(cached, fromCache = true)
            }
        }

        val session = when (val refresh = authRepository.refreshSessionIfNeeded()) {
            is AuthenticationRepository.RefreshOutcome.Active -> refresh.session
            AuthenticationRepository.RefreshOutcome.Revoked -> {
                return@withContext CommunityFetchOutcome.Error(sanitizedError(), cached)
            }
        }

        if (bundle.pendingMutations.isNotEmpty()) {
            ProfileSyncScheduler.enqueueBackgroundSync(context)
        }

        val maxAttempts = 2
        for (attempt in 0 until maxAttempts) {
            try {
                val resp = remoteApi.getCommunityUsers(bearerToken = "Bearer ${session.accessToken}")
                val body = resp.body()
                if (resp.isSuccessful && body != null) {
                    val fresh = applyPendingMutations(body.users, bundle.pendingMutations)
                        .filterNot { blockedIds.contains(it.userId) }
                    val updated = bundle.copy(
                        users = fresh,
                        lastSyncedAtEpochSec = System.currentTimeMillis() / 1000L
                    )
                    communityVault.saveBundle(updated)
                    return@withContext CommunityFetchOutcome.Success(fresh, fromCache = false)
                }
                return@withContext CommunityFetchOutcome.Error(sanitizedError(), cached)
            } catch (ex: IOException) {
                if (isUnreachable(ex) || !connectivityObserver.isCurrentlyConnected()) {
                    return@withContext if (cached.isNotEmpty()) {
                        CommunityFetchOutcome.OfflineWithCache(cached)
                    } else {
                        CommunityFetchOutcome.NoInternetEmpty
                    }
                }
                if (ex is SocketTimeoutException && attempt < maxAttempts - 1) {
                    delay(700L * (attempt + 1))
                    continue
                }
                return@withContext if (cached.isNotEmpty()) {
                    CommunityFetchOutcome.OfflineWithCache(cached)
                } else {
                    CommunityFetchOutcome.NoInternetEmpty
                }
            } catch (_: Throwable) {
                return@withContext CommunityFetchOutcome.Error(sanitizedError(), cached)
            }
        }

        return@withContext if (cached.isNotEmpty()) {
            CommunityFetchOutcome.OfflineWithCache(cached)
        } else {
            CommunityFetchOutcome.Error(sanitizedError(), emptyList())
        }
    }

    suspend fun toggleFollow(targetUser: CommunityUserDto): FollowToggleOutcome =
        withContext(Dispatchers.IO) {
            val nowMs = System.currentTimeMillis()
            val bundle = communityVault.loadBundle()
            val trimmedEvents = bundle.recentFollowEvents.filter { (nowMs - it.timestampMs) <= 300_000L }

            // Local C++ sliding-window rate limiter & bot-risk assessment
            val risk = NativeCoreBridge.evaluateFollowRisk(
                recentEvents = trimmedEvents.map {
                    NativeCoreBridge.LocalFollowEvent(
                        timestampMs = it.timestampMs,
                        targetUserId = it.targetUserId,
                        isFollow = it.isFollow
                    )
                },
                nowMs = nowMs,
                targetUserId = targetUser.userId
            )

            if (!risk.allowed) {
                val updatedEvents = (trimmedEvents + StoredFollowEvent(
                    timestampMs = nowMs,
                    targetUserId = targetUser.userId,
                    isFollow = !targetUser.iFollowThem
                )).takeLast(40)
                communityVault.saveBundle(bundle.copy(recentFollowEvents = updatedEvents))
                return@withContext FollowToggleOutcome.RateLimitedOrRiskBlocked(
                    "An error has occurred. Try again later."
                )
            }

            val nextFollow = !targetUser.iFollowThem
            val nextRel = NativeCoreBridge.CommunityRelationship
                .fromFlags(iFollowThem = nextFollow, theyFollowMe = targetUser.theyFollowMe)
                .wire

            val optimisticUsers = bundle.users.map { u ->
                if (u.userId == targetUser.userId) {
                    u.copy(iFollowThem = nextFollow, relationshipState = nextRel)
                } else {
                    u
                }
            }
            val newEvents = (trimmedEvents + StoredFollowEvent(
                timestampMs = nowMs,
                targetUserId = targetUser.userId,
                isFollow = nextFollow
            )).takeLast(40)

            // Save optimistic encrypted cache immediately for low-latency/offline UX
            val withoutTargetPending = bundle.pendingMutations.filterNot { it.targetUserId == targetUser.userId }
            val nextPending = withoutTargetPending + PendingFollowMutation(
                targetUserId = targetUser.userId,
                follow = nextFollow,
                createdAtMs = nowMs
            )
            communityVault.saveBundle(
                bundle.copy(
                    users = optimisticUsers,
                    pendingMutations = nextPending,
                    recentFollowEvents = newEvents
                )
            )

            val remoteApi = api
            if (remoteApi != null && connectivityObserver.isCurrentlyConnected()) {
                val session = authRepository.getActiveVerifiedSession()
                if (session != null) {
                    try {
                        val bearer = "Bearer ${session.accessToken}"
                        val payload = FollowTargetPayload(targetUserId = targetUser.userId)
                        val resp = if (nextFollow) {
                            remoteApi.followUser(bearer, payload)
                        } else {
                            remoteApi.unfollowUser(bearer, payload)
                        }
                        if (resp.isSuccessful) {
                            val mut = resp.body()
                            val confirmedUsers = if (mut != null) {
                                optimisticUsers.map { u ->
                                    if (u.userId == mut.targetUserId) {
                                        u.copy(
                                            iFollowThem = mut.iFollowThem,
                                            theyFollowMe = mut.theyFollowMe,
                                            relationshipState = mut.relationshipState
                                        )
                                    } else {
                                        u
                                    }
                                }
                            } else {
                                optimisticUsers
                            }
                            communityVault.saveBundle(
                                communityVault.loadBundle().copy(
                                    users = confirmedUsers,
                                    pendingMutations = withoutTargetPending
                                )
                            )
                            return@withContext FollowToggleOutcome.Updated(confirmedUsers, syncedOnline = true)
                        } else if (resp.code() == 429) {
                            // Server rate limit or bot risk triggered -> revert optimistic follow immediately
                            communityVault.saveBundle(
                                communityVault.loadBundle().copy(
                                    users = bundle.users,
                                    pendingMutations = withoutTargetPending
                                )
                            )
                            return@withContext FollowToggleOutcome.RateLimitedOrRiskBlocked(
                                "An error has occurred. Try again later."
                            )
                        } else if (resp.code() in 400..499) {
                            communityVault.saveBundle(
                                communityVault.loadBundle().copy(
                                    users = bundle.users,
                                    pendingMutations = withoutTargetPending
                                )
                            )
                            return@withContext FollowToggleOutcome.Error(sanitizedError())
                        }
                    } catch (_: IOException) {
                        // Fall through to WorkManager offline sync
                    }
                }
            }

            if (remoteApi != null) {
                ProfileSyncScheduler.enqueueBackgroundSync(context)
            }
            FollowToggleOutcome.Updated(optimisticUsers, syncedOnline = false)
        }

    private fun applyPendingMutations(
        users: List<CommunityUserDto>,
        pending: List<PendingFollowMutation>
    ): List<CommunityUserDto> {
        if (pending.isEmpty()) return users
        val byTarget = pending.associateBy { it.targetUserId }
        return users.map { u ->
            val mut = byTarget[u.userId] ?: return@map u
            val rel = NativeCoreBridge.CommunityRelationship
                .fromFlags(iFollowThem = mut.follow, theyFollowMe = u.theyFollowMe)
                .wire
            u.copy(iFollowThem = mut.follow, relationshipState = rel)
        }
    }

    private fun isUnreachable(ex: IOException): Boolean {
        return ex is UnknownHostException || ex is ConnectException || ex is NoRouteToHostException
    }

    private fun sanitizedError(): String = "An error has occurred. Try again later."
}
