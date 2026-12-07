package com.developersforrum.company.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.security.DeviceIdentityProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Authenticated, disk-cached community avatar loader validating magic bytes and size caps
 * without external image library dependencies. Disk cache lives under cacheDir/community_avatars
 * so Data & Storage -> Clear Cache cleanly purges it.
 */
object CommunityAvatarLoader {

    private val memoryCache = LruCache<String, Bitmap>(64)

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun loadAvatar(
        context: Context,
        userId: String,
        avatarPathOrUrl: String?,
        bearerToken: String?,
        deviceIdentityProvider: DeviceIdentityProvider
    ): Bitmap? = loadCachedBitmap(
        context = context,
        folderName = "community_avatars",
        cacheKey = "${userId}_avatar_$avatarPathOrUrl",
        pathOrUrl = avatarPathOrUrl,
        bearerToken = bearerToken,
        deviceIdentityProvider = deviceIdentityProvider
    )

    suspend fun loadBackground(
        context: Context,
        userId: String,
        backgroundPathOrUrl: String?,
        bearerToken: String?,
        deviceIdentityProvider: DeviceIdentityProvider
    ): Bitmap? = loadCachedBitmap(
        context = context,
        folderName = "profile_bg_cache",
        cacheKey = "${userId}_bg_$backgroundPathOrUrl",
        pathOrUrl = backgroundPathOrUrl,
        bearerToken = bearerToken,
        deviceIdentityProvider = deviceIdentityProvider
    )

    private suspend fun loadCachedBitmap(
        context: Context,
        folderName: String,
        cacheKey: String,
        pathOrUrl: String?,
        bearerToken: String?,
        deviceIdentityProvider: DeviceIdentityProvider
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (pathOrUrl.isNullOrBlank()) return@withContext null

        memoryCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        val cacheDir = File(context.cacheDir, folderName).apply { mkdirs() }
        val safeFilename = NativeCoreBridge.sha256Hex(cacheKey.toByteArray()).take(32) + ".img"
        val cacheFile = File(cacheDir, safeFilename)

        if (cacheFile.exists() && cacheFile.length() > 0L) {
            val decoded = BitmapFactory.decodeFile(cacheFile.absolutePath)
            if (decoded != null) {
                memoryCache.put(cacheKey, decoded)
                return@withContext decoded
            }
        }

        val resolvedUrl = resolveTargetUrl(pathOrUrl) ?: return@withContext null
        val reqBuilder = Request.Builder()
            .url(resolvedUrl)
            .header("X-Device-Id", deviceIdentityProvider.getStableDeviceIdHash())
        if (!bearerToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $bearerToken")
        }

        return@withContext try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                if (!NativeCoreBridge.isSupportedImageMagic(bytes, bytes.size.toLong())) {
                    return@use null
                }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
                cacheFile.writeBytes(bytes)
                memoryCache.put(cacheKey, bmp)
                bmp
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun resolveTargetUrl(pathOrUrl: String): String? {
        val parsed = pathOrUrl.toHttpUrlOrNull()
        if (parsed != null && parsed.isHttps) return pathOrUrl
        if (!pathOrUrl.startsWith("/")) return null
        val base = BuildConfig.DEVHUB_API_BASE_URL.trim().trimEnd('/')
        if (base.isEmpty() || base == "UNCONFIGURED") return null
        val full = "$base$pathOrUrl"
        val checked = full.toHttpUrlOrNull() ?: return null
        return if (checked.isHttps) full else null
    }
}
