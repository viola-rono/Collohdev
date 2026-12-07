package com.developersforrum.company.app.data.remote

import com.developersforrum.company.app.data.remote.dto.AuthSessionResponse
import com.developersforrum.company.app.data.remote.dto.GoogleVerifyPayload
import com.developersforrum.company.app.data.remote.dto.OtpRequestPayload
import com.developersforrum.company.app.data.remote.dto.OtpRequestResponse
import com.developersforrum.company.app.data.remote.dto.OtpVerifyPayload
import com.developersforrum.company.app.data.remote.dto.RefreshPayload
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

interface DevHubAuthApi {

    @POST("/v1/auth/otp/request")
    suspend fun requestOtp(
        @Body payload: OtpRequestPayload
    ): Response<OtpRequestResponse>

    @POST("/v1/auth/otp/verify")
    suspend fun verifyOtp(
        @Body payload: OtpVerifyPayload
    ): Response<AuthSessionResponse>

    @POST("/v1/auth/google/verify")
    suspend fun verifyGoogle(
        @Body payload: GoogleVerifyPayload
    ): Response<AuthSessionResponse>

    @POST("/v1/auth/token/refresh")
    suspend fun refreshSession(
        @Body payload: RefreshPayload
    ): Response<AuthSessionResponse>

    @POST("/v1/auth/logout")
    suspend fun logout(
        @Header("Authorization") bearerToken: String
    ): Response<Unit>

    @retrofit2.http.GET("/v1/profile/me")
    suspend fun getMyProfile(
        @Header("Authorization") bearerToken: String
    ): Response<com.developersforrum.company.app.data.remote.dto.ProfileRemoteDto>

    @retrofit2.http.PUT("/v1/profile/me")
    suspend fun updateMyProfile(
        @Header("Authorization") bearerToken: String,
        @Body payload: com.developersforrum.company.app.data.remote.dto.ProfileUpdatePayload
    ): Response<com.developersforrum.company.app.data.remote.dto.ProfileRemoteDto>

    @POST("/v1/profile/media/avatar")
    suspend fun uploadAvatar(
        @Header("Authorization") bearerToken: String,
        @Body payload: com.developersforrum.company.app.data.remote.dto.MediaUploadItemPayload
    ): Response<com.developersforrum.company.app.data.remote.dto.MediaMetaDto>

    @POST("/v1/profile/media/backgrounds")
    suspend fun uploadBackgrounds(
        @Header("Authorization") bearerToken: String,
        @Body payload: com.developersforrum.company.app.data.remote.dto.BackgroundBatchUploadPayload
    ): Response<com.developersforrum.company.app.data.remote.dto.BackgroundBatchUploadResponse>

    @retrofit2.http.GET("/v1/settings/me")
    suspend fun getMySettings(
        @Header("Authorization") bearerToken: String
    ): Response<com.developersforrum.company.app.data.remote.dto.UserSettingsDto>

    @retrofit2.http.PUT("/v1/settings/me")
    suspend fun updateMySettings(
        @Header("Authorization") bearerToken: String,
        @Body payload: com.developersforrum.company.app.data.remote.dto.UserSettingsDto
    ): Response<com.developersforrum.company.app.data.remote.dto.UserSettingsDto>

    @retrofit2.http.GET("/v1/settings/blocked")
    suspend fun getBlockedAccounts(
        @Header("Authorization") bearerToken: String
    ): Response<com.developersforrum.company.app.data.remote.dto.BlockedAccountsResponse>

    @retrofit2.http.DELETE("/v1/settings/blocked/{blockedId}")
    suspend fun unblockAccount(
        @Header("Authorization") bearerToken: String,
        @retrofit2.http.Path("blockedId") blockedId: String
    ): Response<Unit>

    @retrofit2.http.GET("/v1/safety/tickets")
    suspend fun getSafetyTickets(
        @Header("Authorization") bearerToken: String
    ): Response<com.developersforrum.company.app.data.remote.dto.TicketsListResponse>

    @POST("/v1/safety/tickets")
    suspend fun createSafetyTicket(
        @Header("Authorization") bearerToken: String,
        @Body payload: com.developersforrum.company.app.data.remote.dto.CreateTicketPayload
    ): Response<com.developersforrum.company.app.data.remote.dto.SafetyTicketDto>

    @retrofit2.http.GET("/v1/community/users")
    suspend fun getCommunityUsers(
        @Header("Authorization") bearerToken: String,
        @retrofit2.http.Query("tab") tab: String = "all",
        @retrofit2.http.Query("q") query: String = "",
        @retrofit2.http.Query("sort") sort: String = "default"
    ): Response<com.developersforrum.company.app.data.remote.dto.CommunityUsersResponse>

    @POST("/v1/community/follow")
    suspend fun followUser(
        @Header("Authorization") bearerToken: String,
        @Body payload: com.developersforrum.company.app.data.remote.dto.FollowTargetPayload
    ): Response<com.developersforrum.company.app.data.remote.dto.FollowMutationResponse>

    @POST("/v1/community/unfollow")
    suspend fun unfollowUser(
        @Header("Authorization") bearerToken: String,
        @Body payload: com.developersforrum.company.app.data.remote.dto.FollowTargetPayload
    ): Response<com.developersforrum.company.app.data.remote.dto.FollowMutationResponse>

    @retrofit2.http.GET("/v1/users/{userId}/profile")
    suspend fun getPublicUserProfile(
        @Header("Authorization") bearerToken: String,
        @retrofit2.http.Path("userId") userId: String
    ): Response<com.developersforrum.company.app.data.remote.dto.PublicUserProfileDto>

    @retrofit2.http.GET("/v1/users/by-username/{username}/profile")
    suspend fun getPublicUserProfileByUsername(
        @Header("Authorization") bearerToken: String,
        @retrofit2.http.Path("username") username: String
    ): Response<com.developersforrum.company.app.data.remote.dto.PublicUserProfileDto>

    @retrofit2.http.GET("/v1/users/{userId}/connections")
    suspend fun getUserConnections(
        @Header("Authorization") bearerToken: String,
        @retrofit2.http.Path("userId") userId: String,
        @retrofit2.http.Query("type") type: String
    ): Response<com.developersforrum.company.app.data.remote.dto.UserConnectionsResponse>

    @retrofit2.http.PUT("/v1/users/{userId}/nickname")
    suspend fun updateUserNickname(
        @Header("Authorization") bearerToken: String,
        @retrofit2.http.Path("userId") userId: String,
        @Body payload: com.developersforrum.company.app.data.remote.dto.NicknamePayload
    ): Response<com.developersforrum.company.app.data.remote.dto.NicknameResponse>

    @POST("/v1/users/{userId}/block")
    suspend fun blockUser(
        @Header("Authorization") bearerToken: String,
        @retrofit2.http.Path("userId") userId: String
    ): Response<com.developersforrum.company.app.data.remote.dto.BlockedAccountDto>

    @POST("/v1/users/{userId}/report")
    suspend fun reportUser(
        @Header("Authorization") bearerToken: String,
        @retrofit2.http.Path("userId") userId: String,
        @Body payload: com.developersforrum.company.app.data.remote.dto.UserReportPayload
    ): Response<com.developersforrum.company.app.data.remote.dto.UserReportResponse>

    @retrofit2.http.Multipart
    @POST("/v1/posts/media/image")
    suspend fun uploadPostImage(
        @Header("Authorization") bearerToken: String,
        @retrofit2.http.Part file: okhttp3.MultipartBody.Part,
        @retrofit2.http.Part("ext") ext: okhttp3.RequestBody,
        @retrofit2.http.Part("filename") filename: okhttp3.RequestBody
    ): Response<com.developersforrum.company.app.data.remote.dto.PostMediaUploadResponse>

    @retrofit2.http.Multipart
    @POST("/v1/posts/media/video")
    suspend fun uploadPostVideo(
        @Header("Authorization") bearerToken: String,
        @retrofit2.http.Part file: okhttp3.MultipartBody.Part,
        @retrofit2.http.Part("ext") ext: okhttp3.RequestBody,
        @retrofit2.http.Part("filename") filename: okhttp3.RequestBody,
        @retrofit2.http.Part("trim_start_ms") trimStartMs: okhttp3.RequestBody,
        @retrofit2.http.Part("trim_end_ms") trimEndMs: okhttp3.RequestBody
    ): Response<com.developersforrum.company.app.data.remote.dto.PostMediaUploadResponse>

    @retrofit2.http.GET("/v1/posts/media/{assetId}/status")
    suspend fun getMediaAssetStatus(
        @Header("Authorization") bearerToken: String,
        @retrofit2.http.Path("assetId") assetId: String
    ): Response<com.developersforrum.company.app.data.remote.dto.MediaAssetStatusResponse>

    @POST("/v1/posts")
    suspend fun publishPost(
        @Header("Authorization") bearerToken: String,
        @Body payload: com.developersforrum.company.app.data.remote.dto.CreatePostPayload
    ): Response<com.developersforrum.company.app.data.remote.dto.CreatePostResponse>

    @retrofit2.http.GET("/v1/posts")
    suspend fun getPostsFeed(
        @Header("Authorization") bearerToken: String
    ): Response<com.developersforrum.company.app.data.remote.dto.PostsListResponse>
}

