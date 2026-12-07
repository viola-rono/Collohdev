package com.developersforrum.company.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.developersforrum.company.app.core.NativeCoreBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class PreparedPostPhoto(
    val id: String,
    val localPath: String,
    val sha256Hex: String,
    val perceptualDhash: String,
    val byteSize: Long,
    val caption: String = ""
)

data class PreparedPostVideo(
    val id: String,
    val localPath: String,
    val ext: String,
    val sha256Hex: String,
    val byteSize: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val suggestedThumbnailPaths: List<String>,
    val selectedThumbnailIndex: Int = 0,
    val customThumbnailPath: String? = null,
    val caption: String = ""
)

sealed interface PostPhotoPrepareOutcome {
    data class Ready(val photo: PreparedPostPhoto) : PostPhotoPrepareOutcome
    data class Rejected(val reason: String) : PostPhotoPrepareOutcome
}

sealed interface PostVideoPrepareOutcome {
    data class Ready(val video: PreparedPostVideo) : PostVideoPrepareOutcome
    data class Rejected(val reason: String) : PostVideoPrepareOutcome
}

/**
 * Sanitizes up to 20 post photos (<= 10 MB each, magic-byte verified, WebP EXIF-stripped + dHash)
 * and video uploads (<= 200 MB, magic-byte verified, streaming SHA-256, frame thumbnails via MediaMetadataRetriever).
 */
object PostMediaHelper {

    const val MAX_PHOTO_BYTES: Long = 10L * 1024L * 1024L
    const val MAX_VIDEO_BYTES: Long = NativeCoreBridge.MAX_POST_VIDEO_BYTES
    const val MAX_PHOTOS_PER_POST: Int = NativeCoreBridge.MAX_POST_PHOTOS

    suspend fun preparePostPhoto(context: Context, uri: Uri): PostPhotoPrepareOutcome =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val declaredSize = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
                if (declaredSize > MAX_PHOTO_BYTES) {
                    return@withContext PostPhotoPrepareOutcome.Rejected("Photo exceeds 10 MB limit")
                }

                val rawBytes = resolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16384)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_PHOTO_BYTES) {
                            return@withContext PostPhotoPrepareOutcome.Rejected("Photo exceeds 10 MB limit")
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                } ?: return@withContext PostPhotoPrepareOutcome.Rejected("Unable to read selected photo")

                if (!NativeCoreBridge.isSupportedImageMagic(rawBytes, rawBytes.size.toLong())) {
                    return@withContext PostPhotoPrepareOutcome.Rejected("Unsupported or malicious image format")
                }

                val bitmap = decodeOrientedBitmap(rawBytes, maxEdge = 1600)
                    ?: return@withContext PostPhotoPrepareOutcome.Rejected("Corrupted image data")

                val dHash = computeDHashFromBitmap(bitmap)
                val webpBytes = compressWebp(bitmap, quality = 84)
                bitmap.recycle()

                val sha256 = NativeCoreBridge.sha256Hex(webpBytes)
                val mediaDir = File(context.filesDir, "post_media").apply { mkdirs() }
                val id = UUID.randomUUID().toString()
                val outFile = File(mediaDir, "$id.webp")
                FileOutputStream(outFile).use { fos ->
                    fos.write(webpBytes)
                    fos.flush()
                }

                PostPhotoPrepareOutcome.Ready(
                    PreparedPostPhoto(
                        id = id,
                        localPath = outFile.absolutePath,
                        sha256Hex = sha256,
                        perceptualDhash = dHash,
                        byteSize = webpBytes.size.toLong()
                    )
                )
            } catch (_: Throwable) {
                PostPhotoPrepareOutcome.Rejected("Unable to prepare photo")
            }
        }

    suspend fun preparePostVideo(context: Context, uri: Uri): PostVideoPrepareOutcome =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val declaredSize = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
                if (declaredSize > MAX_VIDEO_BYTES) {
                    return@withContext PostVideoPrepareOutcome.Rejected("Video exceeds 200 MB limit")
                }

                val mediaDir = File(context.filesDir, "post_media").apply { mkdirs() }
                val id = UUID.randomUUID().toString()
                val tempFile = File(mediaDir, "$id.tmp")
                val digest = MessageDigest.getInstance("SHA-256")
                var totalBytes = 0L
                val header = ByteArray(64)
                var headerLen = 0

                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { fos ->
                        val buf = ByteArray(65536)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            if (headerLen < header.size) {
                                val toCopy = minOf(header.size - headerLen, read)
                                System.arraycopy(buf, 0, header, headerLen, toCopy)
                                headerLen += toCopy
                            }
                            totalBytes += read
                            if (totalBytes > MAX_VIDEO_BYTES) {
                                fos.close()
                                tempFile.delete()
                                return@withContext PostVideoPrepareOutcome.Rejected("Video exceeds 200 MB limit")
                            }
                            digest.update(buf, 0, read)
                            fos.write(buf, 0, read)
                        }
                        fos.flush()
                    }
                } ?: return@withContext PostVideoPrepareOutcome.Rejected("Unable to read selected video")

                val headerSlice = if (headerLen < header.size) header.copyOf(headerLen) else header
                if (!NativeCoreBridge.isSupportedVideoMagic(headerSlice, totalBytes)) {
                    tempFile.delete()
                    return@withContext PostVideoPrepareOutcome.Rejected("Unsupported or malicious video format")
                }

                val ext = detectVideoExt(headerSlice, resolver.getType(uri))
                val finalFile = File(mediaDir, "$id$ext")
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }

                val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
                val retriever = MediaMetadataRetriever()
                var durationMs = 0L
                var width = 0
                var height = 0
                val thumbPaths = mutableListOf<String>()

                try {
                    retriever.setDataSource(finalFile.absolutePath)
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()?.coerceAtLeast(1000L) ?: 1000L
                    width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        ?.toIntOrNull() ?: 0
                    height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        ?.toIntOrNull() ?: 0

                    val fractions = listOf(0.05f, 0.30f, 0.60f, 0.85f)
                    fractions.forEachIndexed { idx, frac ->
                        val us = (durationMs * 1000L * frac).toLong()
                        val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(
                                us,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                480,
                                270
                            )
                        } else {
                            retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }
                        if (frame != null) {
                            val thumbFile = File(mediaDir, "${id}_thumb_$idx.webp")
                            FileOutputStream(thumbFile).use { fos ->
                                fos.write(compressWebp(frame, 80))
                            }
                            frame.recycle()
                            thumbPaths.add(thumbFile.absolutePath)
                        }
                    }
                } catch (_: Throwable) {
                    // Fallback gracefully if device codec doesn't expose frame preview
                } finally {
                    runCatching { retriever.release() }
                }

                PostVideoPrepareOutcome.Ready(
                    PreparedPostVideo(
                        id = id,
                        localPath = finalFile.absolutePath,
                        ext = ext,
                        sha256Hex = sha256,
                        byteSize = totalBytes,
                        durationMs = durationMs,
                        width = width,
                        height = height,
                        trimStartMs = 0L,
                        trimEndMs = durationMs,
                        suggestedThumbnailPaths = thumbPaths
                    )
                )
            } catch (_: Throwable) {
                PostVideoPrepareOutcome.Rejected("Unable to process selected video")
            }
        }

    private fun detectVideoExt(header: ByteArray, mimeHint: String?): String {
        if (header.size >= 12 &&
            header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
        ) {
            return if (mimeHint?.contains("quicktime") == true) ".mov" else ".mp4"
        }
        if (header.size >= 4 &&
            header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()
        ) {
            return if (mimeHint?.contains("matroska") == true) ".mkv" else ".webm"
        }
        return ".mp4"
    }

    private fun compressWebp(bitmap: Bitmap, quality: Int): ByteArray {
        val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        return ByteArrayOutputStream().use { stream ->
            bitmap.compress(fmt, quality, stream)
            stream.toByteArray()
        }
    }

    private fun computeDHashFromBitmap(bitmap: Bitmap): String {
        val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        val luma = ByteArray(72)
        for (y in 0 until 8) {
            for (x in 0 until 9) {
                val px = scaled.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                val yVal = ((299 * r + 587 * g + 114 * b) / 1000).coerceIn(0, 255)
                luma[y * 9 + x] = yVal.toByte()
            }
        }
        if (scaled !== bitmap) scaled.recycle()
        return NativeCoreBridge.computeDHash64HexFromLuma9x8(luma)
    }

    private fun decodeOrientedBitmap(rawBytes: ByteArray, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        val largest = max(bounds.outWidth, bounds.outHeight)
        while (largest / sample > maxEdge) sample *= 2

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val base = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null

        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(rawBytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return base
        }

        val rotated = Bitmap.createBitmap(base, 0, 0, base.width, base.height, matrix, true)
        if (rotated !== base) base.recycle()
        return rotated
    }
}
