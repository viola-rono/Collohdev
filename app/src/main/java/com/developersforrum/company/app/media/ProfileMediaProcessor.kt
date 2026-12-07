package com.developersforrum.company.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.developersforrum.company.app.core.NativeCoreBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class MediaCropKind(val aspectRatio: Float, val targetWidth: Int, val targetHeight: Int) {
    AVATAR(aspectRatio = 1f, targetWidth = 512, targetHeight = 512),
    BACKGROUND(aspectRatio = 16f / 9f, targetWidth = 1280, targetHeight = 720)
}

data class CropViewportParams(
    val zoom: Float = 1f,
    val panXFraction: Float = 0f,
    val panYFraction: Float = 0f
)

data class ProcessedMediaFile(
    val localPath: String,
    val fingerprintSha256: String,
    val ext: String
)

sealed interface MediaValidationResult {
    data class ValidPreview(val bitmap: Bitmap, val rawBytes: ByteArray) : MediaValidationResult
    data class Rejected(val reason: String) : MediaValidationResult
}

/**
 * Validates raw photo uploads (<= 10MB, magic-byte inspection), decodes safely, applies crop
 * viewport, strips all EXIF/metadata via clean pixel re-encoding, compresses to WebP, renames
 * to a random UUID file, and computes a SHA-256 media fingerprint.
 */
object ProfileMediaProcessor {

    const val MAX_PHOTO_BYTES: Long = 10L * 1024L * 1024L

    suspend fun loadAndValidateForCrop(context: Context, uri: Uri): MediaValidationResult =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val declaredSize = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
                if (declaredSize > MAX_PHOTO_BYTES) {
                    return@withContext MediaValidationResult.Rejected("Photo exceeds 10 MB limit")
                }

                val rawBytes = resolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_PHOTO_BYTES) {
                            return@withContext MediaValidationResult.Rejected("Photo exceeds 10 MB limit")
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                } ?: return@withContext MediaValidationResult.Rejected("Unable to read image")

                if (!NativeCoreBridge.isSupportedImageMagic(rawBytes, rawBytes.size.toLong())) {
                    return@withContext MediaValidationResult.Rejected("Unsupported or invalid image file")
                }

                val decoded = decodeOrientedBitmap(rawBytes, maxEdge = 1600)
                    ?: return@withContext MediaValidationResult.Rejected("Corrupted image data")

                MediaValidationResult.ValidPreview(bitmap = decoded, rawBytes = rawBytes)
            } catch (_: Throwable) {
                MediaValidationResult.Rejected("Unable to process selected photo")
            }
        }

    suspend fun cropStripCompressAndStore(
        context: Context,
        sourceBitmap: Bitmap,
        crop: CropViewportParams,
        kind: MediaCropKind
    ): ProcessedMediaFile = withContext(Dispatchers.IO) {
        val cropped = renderCroppedBitmap(sourceBitmap, crop, kind)

        val compressFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }

        // Re-encoding bitmap pixels completely strips all EXIF, GPS, XMP, and IPTC metadata
        val outBytes = ByteArrayOutputStream().use { stream ->
            cropped.compress(compressFormat, 84, stream)
            stream.toByteArray()
        }
        if (cropped !== sourceBitmap) {
            cropped.recycle()
        }

        val fingerprint = NativeCoreBridge.sha256Hex(outBytes)
        val mediaDir = File(context.filesDir, "profile_media").apply { mkdirs() }
        val randomName = "${UUID.randomUUID()}.webp"
        val targetFile = File(mediaDir, randomName)
        FileOutputStream(targetFile).use { fos ->
            fos.write(outBytes)
            fos.flush()
        }

        ProcessedMediaFile(
            localPath = targetFile.absolutePath,
            fingerprintSha256 = fingerprint,
            ext = ".webp"
        )
    }

    private fun decodeOrientedBitmap(rawBytes: ByteArray, maxEdge: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var sample = 1
        val largest = max(boundsOpts.outWidth, boundsOpts.outHeight)
        while (largest / sample > maxEdge) {
            sample *= 2
        }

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

    private fun renderCroppedBitmap(
        src: Bitmap,
        crop: CropViewportParams,
        kind: MediaCropKind
    ): Bitmap {
        val srcW = src.width.toFloat()
        val srcH = src.height.toFloat()
        val targetAspect = kind.aspectRatio
        val srcAspect = srcW / srcH

        val baseCropW: Float
        val baseCropH: Float
        if (srcAspect > targetAspect) {
            baseCropH = srcH
            baseCropW = baseCropH * targetAspect
        } else {
            baseCropW = srcW
            baseCropH = baseCropW / targetAspect
        }

        val safeZoom = crop.zoom.coerceIn(1f, 4f)
        val cropW = (baseCropW / safeZoom).coerceIn(16f, srcW)
        val cropH = (baseCropH / safeZoom).coerceIn(16f, srcH)

        val maxOffsetX = max(0f, (srcW - cropW) / 2f)
        val maxOffsetY = max(0f, (srcH - cropH) / 2f)

        val centerX = (srcW / 2f) - (crop.panXFraction.coerceIn(-1f, 1f) * maxOffsetX)
        val centerY = (srcH / 2f) - (crop.panYFraction.coerceIn(-1f, 1f) * maxOffsetY)

        val left = (centerX - cropW / 2f).coerceIn(0f, srcW - cropW)
        val top = (centerY - cropH / 2f).coerceIn(0f, srcH - cropH)

        val output = Bitmap.createBitmap(kind.targetWidth, kind.targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val srcRect = android.graphics.Rect(
            left.roundToInt(),
            top.roundToInt(),
            min(src.width, (left + cropW).roundToInt()),
            min(src.height, (top + cropH).roundToInt())
        )
        val dstRect = RectF(0f, 0f, kind.targetWidth.toFloat(), kind.targetHeight.toFloat())
        canvas.drawBitmap(src, srcRect, dstRect, null)
        return output
    }
}
