package com.developersforrum.company.app.data.repository

import android.content.Context
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.data.remote.DevHubAuthApi
import com.developersforrum.company.app.data.remote.dto.CreatePostPayload
import com.developersforrum.company.app.data.remote.dto.FormattingRunDto
import com.developersforrum.company.app.data.remote.dto.PostAttachmentPayload
import com.developersforrum.company.app.media.PreparedPostPhoto
import com.developersforrum.company.app.media.PreparedPostVideo
import com.developersforrum.company.app.network.ConnectivityObserver
import com.developersforrum.company.app.security.EncryptedPostVault
import com.developersforrum.company.app.security.EncryptedSessionVault
import com.developersforrum.company.app.security.StoredPostAttachment
import com.developersforrum.company.app.security.StoredPostRecord
import com.developersforrum.company.app.sync.ProfileSyncScheduler
import kotlinx.coroutines.flow.Flow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.UUID

sealed interface PostPublishOutcome {
    data class PublishedOnline(val record: StoredPostRecord) : PostPublishOutcome
    data class QueuedOffline(val record: StoredPostRecord) : PostPublishOutcome
    data class ValidationError(val message: String) : PostPublishOutcome
}

class PostRepository(
    private val context: Context,
    private val sessionVault: EncryptedSessionVault,
    private val postVault: EncryptedPostVault,
    private val connectivity: ConnectivityObserver,
    private val api: DevHubAuthApi?
) {

    val cachedPostsFlow: Flow<List<StoredPostRecord>> = postVault.postsFlow

    suspend fun createAndPublishPost(
        rawText: String,
        formattingRuns: List<FormattingRunDto>,
        backgroundId: String,
        fontId: String,
        fontSizeSp: Int,
        audience: String,
        photos: List<PreparedPostPhoto>,
        video: PreparedPostVideo?
    ): PostPublishOutcome {
        val cleanText = NativeCoreBridge.sanitizePostText(rawText)
        val effectiveBg = if (NativeCoreBridge.shouldAutoRemoveBackground(cleanText.length, backgroundId)) {
            ""
        } else {
            NativeCoreBridge.sanitizeBackgroundId(backgroundId)
        }
        val cleanFont = NativeCoreBridge.sanitizeFontId(fontId)
        val cleanSize = NativeCoreBridge.sanitizeFontSizeSp(fontSizeSp)
        val cleanAudience = NativeCoreBridge.sanitizePostAudience(audience)

        if (cleanText.isEmpty() && photos.isEmpty() && video == null) {
            return PostPublishOutcome.ValidationError("Write something or attach a photo or video")
        }

        val initialAttachments = buildList {
            photos.take(NativeCoreBridge.MAX_POST_PHOTOS).forEach { p ->
                add(
                    StoredPostAttachment(
                        kind = "image",
                        localPath = p.localPath,
                        sha256Hex = p.sha256Hex,
                        perceptualDhash = p.perceptualDhash,
                        caption = NativeCoreBridge.sanitizePhotoCaption(p.caption)
                    )
                )
            }
            if (video != null) {
                val thumbPath = video.customThumbnailPath
                    ?: video.suggestedThumbnailPaths.getOrNull(video.selectedThumbnailIndex)
                add(
                    StoredPostAttachment(
                        kind = "video",
                        localPath = video.localPath,
                        sha256Hex = video.sha256Hex,
                        caption = NativeCoreBridge.sanitizePhotoCaption(video.caption),
                        trimStartMs = video.trimStartMs,
                        trimEndMs = video.trimEndMs,
                        customThumbnailPath = thumbPath
                    )
                )
            }
        }

        val localRecord = StoredPostRecord(
            localId = UUID.randomUUID().toString(),
            text = cleanText,
            formattingRuns = formattingRuns,
            backgroundId = effectiveBg,
            fontId = cleanFont,
            fontSizeSp = cleanSize,
            audience = cleanAudience,
            attachments = initialAttachments,
            pendingSync = true
        )

        postVault.upsertPost(localRecord)

        val session = sessionVault.loadVerifiedSession()
        if (api == null || session == null || !connectivity.isCurrentlyConnected()) {
            ProfileSyncScheduler.enqueueBackgroundSync(context)
            return PostPublishOutcome.QueuedOffline(localRecord)
        }

        val bearer = "Bearer ${session.accessToken}"
        val synced = tryUploadAndPublish(api, bearer, localRecord)
        return if (synced != null) {
            postVault.upsertPost(synced)
            PostPublishOutcome.PublishedOnline(synced)
        } else {
            ProfileSyncScheduler.enqueueBackgroundSync(context)
            PostPublishOutcome.QueuedOffline(localRecord)
        }
    }

    companion object {
        suspend fun tryUploadAndPublish(
            api: DevHubAuthApi,
            bearer: String,
            record: StoredPostRecord
        ): StoredPostRecord? {
            return try {
                val uploadedAttachments = mutableListOf<StoredPostAttachment>()
                val attachmentPayloads = mutableListOf<PostAttachmentPayload>()

                for (att in record.attachments) {
                    var assetId = att.remoteAssetId
                    var reusedId = att.reusedFromAssetId
                    var customThumbAssetId: String? = null

                    if (att.kind == "image") {
                        if (assetId == null) {
                            val file = File(att.localPath)
                            if (!file.exists()) return null
                            val reqBody = file.asRequestBody("image/webp".toMediaType())
                            val part = MultipartBody.Part.createFormData("file", file.name, reqBody)
                            val extPart = ".webp".toRequestBody("text/plain".toMediaType())
                            val namePart = file.name.toRequestBody("text/plain".toMediaType())
                            val resp = api.uploadPostImage(bearer, part, extPart, namePart)
                            val body = resp.body()
                            if (!resp.isSuccessful || body == null) return null
                            assetId = body.assetId
                            reusedId = body.reusedFromAssetId
                        }
                    } else if (att.kind == "video") {
                        if (!att.customThumbnailPath.isNullOrEmpty()) {
                            val thumbFile = File(att.customThumbnailPath)
                            if (thumbFile.exists()) {
                                val tBody = thumbFile.asRequestBody("image/webp".toMediaType())
                                val tPart = MultipartBody.Part.createFormData("file", thumbFile.name, tBody)
                                val tExt = ".webp".toRequestBody("text/plain".toMediaType())
                                val tName = thumbFile.name.toRequestBody("text/plain".toMediaType())
                                val tResp = api.uploadPostImage(bearer, tPart, tExt, tName)
                                if (tResp.isSuccessful) {
                                    customThumbAssetId = tResp.body()?.assetId
                                }
                            }
                        }
                        if (assetId == null) {
                            val file = File(att.localPath)
                            if (!file.exists()) return null
                            val ext = if (file.name.contains('.')) ".${file.name.substringAfterLast('.')}" else ".mp4"
                            val reqBody = file.asRequestBody("application/octet-stream".toMediaType())
                            val part = MultipartBody.Part.createFormData("file", file.name, reqBody)
                            val extPart = ext.toRequestBody("text/plain".toMediaType())
                            val namePart = file.name.toRequestBody("text/plain".toMediaType())
                            val startPart = (att.trimStartMs ?: 0L).toString().toRequestBody("text/plain".toMediaType())
                            val endPart = (att.trimEndMs ?: 0L).toString().toRequestBody("text/plain".toMediaType())
                            val resp = api.uploadPostVideo(bearer, part, extPart, namePart, startPart, endPart)
                            val body = resp.body()
                            if (!resp.isSuccessful || body == null) return null
                            assetId = body.assetId
                            reusedId = body.reusedFromAssetId
                        }
                    }

                    if (assetId != null) {
                        uploadedAttachments.add(
                            att.copy(
                                remoteAssetId = assetId,
                                reusedFromAssetId = reusedId,
                                processingStatus = if (att.kind == "video") "queued" else "ready"
                            )
                        )
                        attachmentPayloads.add(
                            PostAttachmentPayload(
                                assetId = assetId,
                                caption = att.caption,
                                trimStartMs = att.trimStartMs,
                                trimEndMs = att.trimEndMs,
                                customThumbnailAssetId = customThumbAssetId
                            )
                        )
                    }
                }

                val createResp = api.publishPost(
                    bearerToken = bearer,
                    payload = CreatePostPayload(
                        text = record.text,
                        formattingRuns = record.formattingRuns,
                        backgroundId = record.backgroundId,
                        fontId = record.fontId,
                        fontSizeSp = record.fontSizeSp,
                        audience = record.audience,
                        attachments = attachmentPayloads
                    )
                )
                val created = createResp.body()
                if (!createResp.isSuccessful || created == null) return null

                record.copy(
                    remotePostId = created.postId,
                    text = created.text,
                    backgroundId = created.backgroundId,
                    attachments = uploadedAttachments,
                    pendingSync = false
                )
            } catch (_: Throwable) {
                null
            }
        }
    }
}
