package com.developersforrum.company.app.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class OtpRequestPayload(
    @Json(name = "phone_e164") val phoneE164: String,
    @Json(name = "platform") val platform: String = "android"
)

@JsonClass(generateAdapter = true)
data class OtpRequestResponse(
    @Json(name = "challenge_id") val challengeId: String,
    @Json(name = "resend_in_seconds") val resendInSeconds: Int
)

@JsonClass(generateAdapter = true)
data class OtpVerifyPayload(
    @Json(name = "challenge_id") val challengeId: String,
    @Json(name = "phone_e164") val phoneE164: String,
    @Json(name = "otp_code") val otpCode: String
)

@JsonClass(generateAdapter = true)
data class GoogleVerifyPayload(
    @Json(name = "id_token") val idToken: String,
    @Json(name = "platform") val platform: String = "android"
)

@JsonClass(generateAdapter = true)
data class RefreshPayload(
    @Json(name = "refresh_token") val refreshToken: String
)

@JsonClass(generateAdapter = true)
data class AuthSessionResponse(
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "refresh_token") val refreshToken: String,
    @Json(name = "expires_in") val expiresIn: Long,
    @Json(name = "role") val role: String,
    @Json(name = "device_bound") val deviceBound: Boolean
)

@JsonClass(generateAdapter = true)
data class ApiErrorResponse(
    @Json(name = "error") val error: String?,
    @Json(name = "wait_seconds") val waitSeconds: Long? = null,
    @Json(name = "cooldown_type") val cooldownType: String? = null
)

@JsonClass(generateAdapter = true)
data class MediaMetaDto(
    @Json(name = "slot") val slot: Int? = null,
    @Json(name = "filename") val filename: String,
    @Json(name = "fingerprint") val fingerprint: String? = null,
    @Json(name = "fingerprint_sha256") val fingerprintSha256: String? = null
)

@JsonClass(generateAdapter = true)
data class ProfileRemoteDto(
    @Json(name = "display_name") val displayName: String,
    @Json(name = "username") val username: String,
    @Json(name = "country_iso") val countryIso: String,
    @Json(name = "gender") val gender: String,
    @Json(name = "date_of_birth") val dateOfBirth: String,
    @Json(name = "phone_e164") val phoneE164: String,
    @Json(name = "phone_verified") val phoneVerified: Boolean,
    @Json(name = "bio") val bio: String,
    @Json(name = "followers_count") val followersCount: Int,
    @Json(name = "following_count") val followingCount: Int,
    @Json(name = "avatar") val avatar: MediaMetaDto? = null,
    @Json(name = "backgrounds") val backgrounds: List<MediaMetaDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ProfileUpdatePayload(
    @Json(name = "display_name") val displayName: String,
    @Json(name = "username") val username: String,
    @Json(name = "country_iso") val countryIso: String,
    @Json(name = "gender") val gender: String,
    @Json(name = "date_of_birth") val dateOfBirth: String,
    @Json(name = "bio") val bio: String
)

@JsonClass(generateAdapter = true)
data class MediaUploadItemPayload(
    @Json(name = "ext") val ext: String,
    @Json(name = "data_b64") val dataB64: String
)

@JsonClass(generateAdapter = true)
data class BackgroundBatchUploadPayload(
    @Json(name = "items") val items: List<MediaUploadItemPayload>
)

@JsonClass(generateAdapter = true)
data class BackgroundBatchUploadResponse(
    @Json(name = "backgrounds") val backgrounds: List<MediaMetaDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class UserSettingsDto(
    @Json(name = "push_notifications") val pushNotifications: Boolean = true,
    @Json(name = "email_notifications") val emailNotifications: Boolean = true,
    @Json(name = "sms_notifications") val smsNotifications: Boolean = false,
    @Json(name = "who_view_profile") val whoViewProfile: String = "anyone",
    @Json(name = "who_message_request") val whoMessageRequest: String = "anyone",
    @Json(name = "who_copy_messages") val whoCopyMessages: String = "friends",
    @Json(name = "who_download_media") val whoDownloadMedia: String = "friends",
    @Json(name = "who_forward_messages") val whoForwardMessages: String = "friends",
    @Json(name = "who_screenshot_chats") val whoScreenshotChats: String = "anyone",
    @Json(name = "who_see_followers") val whoSeeFollowers: String = "anyone",
    @Json(name = "who_see_subscribers") val whoSeeSubscribers: String = "anyone",
    @Json(name = "who_last_seen") val whoLastSeen: String = "friends",
    @Json(name = "online_indicators") val onlineIndicators: Boolean = true,
    @Json(name = "typing_indicators") val typingIndicators: Boolean = true,
    @Json(name = "read_receipts") val readReceipts: Boolean = true,
    @Json(name = "delivery_status") val deliveryStatus: Boolean = true,
    @Json(name = "appearance_mode") val appearanceMode: String = "auto",
    @Json(name = "auto_play_media") val autoPlayMedia: Boolean = true,
    @Json(name = "download_network") val downloadNetwork: String = "wifi_only",
    @Json(name = "download_quality") val downloadQuality: String = "high",
    @Json(name = "download_max_mb") val downloadMaxMb: Int = 25,
    @Json(name = "auto_download_photos") val autoDownloadPhotos: Boolean = true,
    @Json(name = "auto_download_videos") val autoDownloadVideos: Boolean = false,
    @Json(name = "qr_color_hex") val qrColorHex: String = "#D11922"
)

@JsonClass(generateAdapter = true)
data class BlockedAccountDto(
    @Json(name = "blocked_user_id") val blockedUserId: String,
    @Json(name = "username") val username: String,
    @Json(name = "display_name") val displayName: String,
    @Json(name = "blocked_at") val blockedAtEpochSec: Long
)

@JsonClass(generateAdapter = true)
data class BlockedAccountsResponse(
    @Json(name = "blocked") val blocked: List<BlockedAccountDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CreateTicketPayload(
    @Json(name = "category") val category: String,
    @Json(name = "subject") val subject: String,
    @Json(name = "description") val description: String
)

@JsonClass(generateAdapter = true)
data class SafetyTicketDto(
    @Json(name = "ticket_id") val ticketId: String,
    @Json(name = "category") val category: String,
    @Json(name = "subject") val subject: String,
    @Json(name = "description") val description: String,
    @Json(name = "status") val status: String,
    @Json(name = "created_at") val createdAtEpochSec: Long
)

@JsonClass(generateAdapter = true)
data class TicketsListResponse(
    @Json(name = "tickets") val tickets: List<SafetyTicketDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CommunityUserDto(
    @Json(name = "user_id") val userId: String,
    @Json(name = "display_name") val displayName: String,
    @Json(name = "username") val username: String,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "i_follow_them") val iFollowThem: Boolean = false,
    @Json(name = "they_follow_me") val theyFollowMe: Boolean = false,
    @Json(name = "relationship_state") val relationshipState: String = "none",
    @Json(name = "joined_at") val joinedAtEpochSec: Long = 0L
)

@JsonClass(generateAdapter = true)
data class CommunityUsersResponse(
    @Json(name = "users") val users: List<CommunityUserDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class FollowTargetPayload(
    @Json(name = "target_user_id") val targetUserId: String
)

@JsonClass(generateAdapter = true)
data class FollowMutationResponse(
    @Json(name = "target_user_id") val targetUserId: String,
    @Json(name = "i_follow_them") val iFollowThem: Boolean,
    @Json(name = "they_follow_me") val theyFollowMe: Boolean,
    @Json(name = "relationship_state") val relationshipState: String
)

@JsonClass(generateAdapter = true)
data class PublicUserProfileDto(
    @Json(name = "user_id") val userId: String,
    @Json(name = "display_name") val displayName: String,
    @Json(name = "nickname") val nickname: String? = null,
    @Json(name = "username") val username: String,
    @Json(name = "country_iso") val countryIso: String = "US",
    @Json(name = "bio") val bio: String = "",
    @Json(name = "followers_count") val followersCount: Int = 0,
    @Json(name = "following_count") val followingCount: Int = 0,
    @Json(name = "subscribers_count") val subscribersCount: Int = 0,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "background_urls") val backgroundUrls: List<String> = emptyList(),
    @Json(name = "i_follow_them") val iFollowThem: Boolean = false,
    @Json(name = "they_follow_me") val theyFollowMe: Boolean = false,
    @Json(name = "relationship_state") val relationshipState: String = "none",
    @Json(name = "can_see_followers") val canSeeFollowers: Boolean = true,
    @Json(name = "can_see_following") val canSeeFollowing: Boolean = true,
    @Json(name = "can_see_subscribers") val canSeeSubscribers: Boolean = true,
    @Json(name = "is_self") val isSelf: Boolean = false
)

@JsonClass(generateAdapter = true)
data class UserConnectionsResponse(
    @Json(name = "allowed") val allowed: Boolean = true,
    @Json(name = "users") val users: List<CommunityUserDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class NicknamePayload(
    @Json(name = "nickname") val nickname: String
)

@JsonClass(generateAdapter = true)
data class NicknameResponse(
    @Json(name = "target_user_id") val targetUserId: String,
    @Json(name = "nickname") val nickname: String? = null
)

@JsonClass(generateAdapter = true)
data class UserReportPayload(
    @Json(name = "reason") val reason: String,
    @Json(name = "details") val details: String
)

@JsonClass(generateAdapter = true)
data class UserReportResponse(
    @Json(name = "report_id") val reportId: String,
    @Json(name = "target_user_id") val targetUserId: String,
    @Json(name = "reason") val reason: String,
    @Json(name = "status") val status: String,
    @Json(name = "created_at") val createdAtEpochSec: Long
)

@JsonClass(generateAdapter = true)
data class FormattingRunDto(
    @Json(name = "start") val start: Int,
    @Json(name = "end") val end: Int,
    @Json(name = "bold") val bold: Boolean = false,
    @Json(name = "italic") val italic: Boolean = false,
    @Json(name = "underline") val underline: Boolean = false,
    @Json(name = "color_hex") val colorHex: String? = null
)

@JsonClass(generateAdapter = true)
data class PostAttachmentPayload(
    @Json(name = "asset_id") val assetId: String,
    @Json(name = "caption") val caption: String = "",
    @Json(name = "trim_start_ms") val trimStartMs: Long? = null,
    @Json(name = "trim_end_ms") val trimEndMs: Long? = null,
    @Json(name = "custom_thumbnail_asset_id") val customThumbnailAssetId: String? = null
)

@JsonClass(generateAdapter = true)
data class CreatePostPayload(
    @Json(name = "text") val text: String,
    @Json(name = "formatting_runs") val formattingRuns: List<FormattingRunDto> = emptyList(),
    @Json(name = "background_id") val backgroundId: String = "",
    @Json(name = "font_id") val fontId: String = "jakarta",
    @Json(name = "font_size_sp") val fontSizeSp: Int = 18,
    @Json(name = "audience") val audience: String = "public",
    @Json(name = "attachments") val attachments: List<PostAttachmentPayload> = emptyList()
)

@JsonClass(generateAdapter = true)
data class PostMediaUploadResponse(
    @Json(name = "asset_id") val assetId: String,
    @Json(name = "job_id") val jobId: String? = null,
    @Json(name = "filename") val filename: String? = null,
    @Json(name = "sha256_hex") val sha256Hex: String = "",
    @Json(name = "perceptual_dhash") val perceptualDhash: String? = null,
    @Json(name = "reused_from_asset_id") val reusedFromAssetId: String? = null,
    @Json(name = "processing_status") val processingStatus: String = "ready"
)

@JsonClass(generateAdapter = true)
data class MediaVideoVariantDto(
    @Json(name = "quality") val quality: String,
    @Json(name = "width") val width: Int,
    @Json(name = "height") val height: Int,
    @Json(name = "filename") val filename: String,
    @Json(name = "hls") val hls: String? = null,
    @Json(name = "dash") val dash: String? = null
)

@JsonClass(generateAdapter = true)
data class MediaCaptionDto(
    @Json(name = "caption_id") val captionId: String,
    @Json(name = "language") val language: String,
    @Json(name = "source_type") val sourceType: String,
    @Json(name = "format") val format: String,
    @Json(name = "filename") val filename: String,
    @Json(name = "reused_from_caption_id") val reusedFromCaptionId: String? = null
)

@JsonClass(generateAdapter = true)
data class MediaAssetStatusResponse(
    @Json(name = "asset_id") val assetId: String,
    @Json(name = "asset_kind") val assetKind: String,
    @Json(name = "filename") val filename: String,
    @Json(name = "sha256_hex") val sha256Hex: String,
    @Json(name = "perceptual_dhash") val perceptualDhash: String? = null,
    @Json(name = "audio_fingerprint") val audioFingerprint: String? = null,
    @Json(name = "video_sequence_sha256") val videoSequenceSha256: String? = null,
    @Json(name = "processing_status") val processingStatus: String,
    @Json(name = "reused_from_asset_id") val reusedFromAssetId: String? = null,
    @Json(name = "variants") val variants: List<MediaVideoVariantDto> = emptyList(),
    @Json(name = "captions") val captions: List<MediaCaptionDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CreatePostResponse(
    @Json(name = "post_id") val postId: String,
    @Json(name = "text") val text: String,
    @Json(name = "background_id") val backgroundId: String,
    @Json(name = "background_auto_removed") val backgroundAutoRemoved: Boolean = false,
    @Json(name = "font_id") val fontId: String,
    @Json(name = "font_size_sp") val fontSizeSp: Int,
    @Json(name = "audience") val audience: String,
    @Json(name = "media_count") val mediaCount: Int,
    @Json(name = "created_at") val createdAt: String
)

@JsonClass(generateAdapter = true)
data class PostFeedItemDto(
    @Json(name = "post_id") val postId: String,
    @Json(name = "author_user_id") val authorUserId: String,
    @Json(name = "text") val text: String,
    @Json(name = "background_id") val backgroundId: String,
    @Json(name = "font_id") val fontId: String,
    @Json(name = "font_size_sp") val fontSizeSp: Int,
    @Json(name = "audience") val audience: String,
    @Json(name = "media_count") val mediaCount: Int,
    @Json(name = "created_at") val createdAt: String
)

@JsonClass(generateAdapter = true)
data class PostsListResponse(
    @Json(name = "posts") val posts: List<PostFeedItemDto> = emptyList()
)

