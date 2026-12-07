package com.developersforrum.company.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.developersforrum.company.app.data.remote.NetworkClientFactory
import com.developersforrum.company.app.data.remote.dto.FormattingRunDto
import com.squareup.moshi.JsonClass
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.encryptedPostDataStore by preferencesDataStore(name = "devhub_post_vault")

@JsonClass(generateAdapter = true)
data class StoredPostAttachment(
    val kind: String, // "image" or "video"
    val localPath: String,
    val sha256Hex: String,
    val perceptualDhash: String = "",
    val caption: String = "",
    val trimStartMs: Long? = null,
    val trimEndMs: Long? = null,
    val customThumbnailPath: String? = null,
    val remoteAssetId: String? = null,
    val reusedFromAssetId: String? = null,
    val processingStatus: String = "pending"
)

@JsonClass(generateAdapter = true)
data class StoredPostRecord(
    val localId: String,
    val remotePostId: String? = null,
    val text: String,
    val formattingRuns: List<FormattingRunDto> = emptyList(),
    val backgroundId: String = "",
    val fontId: String = "jakarta",
    val fontSizeSp: Int = 18,
    val audience: String = "public",
    val attachments: List<StoredPostAttachment> = emptyList(),
    val pendingSync: Boolean = true,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
data class StoredPostsBundle(
    val posts: List<StoredPostRecord> = emptyList()
)

/**
 * Hardware-backed Android Keystore AES-256-GCM vault storing published posts and
 * offline-first pending upload outbox entries so posts sync automatically when internet returns.
 */
class EncryptedPostVault(private val context: Context) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val AES_KEY_ALIAS = "devhub_posts_aes256_gcm_v1"
        private const val GCM_TAG_BITS = 128
        private const val IV_BYTES = 12

        private val KEY_POSTS_CIPHER = stringPreferencesKey("posts_bundle_enc")
    }

    private val adapter = NetworkClientFactory.moshi.adapter(StoredPostsBundle::class.java)

    val postsFlow: Flow<List<StoredPostRecord>> =
        context.encryptedPostDataStore.data.map { prefs ->
            val cipher = prefs[KEY_POSTS_CIPHER] ?: return@map emptyList()
            val plain = decryptString(cipher) ?: return@map emptyList()
            runCatching { adapter.fromJson(plain)?.posts ?: emptyList() }.getOrDefault(emptyList())
        }

    suspend fun loadPosts(): List<StoredPostRecord> {
        val prefs = context.encryptedPostDataStore.data.first()
        val cipher = prefs[KEY_POSTS_CIPHER] ?: return emptyList()
        val plain = decryptString(cipher) ?: return emptyList()
        return runCatching { adapter.fromJson(plain)?.posts ?: emptyList() }.getOrDefault(emptyList())
    }

    suspend fun upsertPost(record: StoredPostRecord) {
        val current = loadPosts().toMutableList()
        val idx = current.indexOfFirst { it.localId == record.localId }
        if (idx >= 0) {
            current[idx] = record
        } else {
            current.add(0, record)
        }
        savePosts(current)
    }

    suspend fun savePosts(posts: List<StoredPostRecord>) {
        val json = adapter.toJson(StoredPostsBundle(posts = posts))
        val cipher = encryptString(json)
        context.encryptedPostDataStore.edit { prefs ->
            prefs[KEY_POSTS_CIPHER] = cipher
        }
    }

    suspend fun clearAll() {
        context.encryptedPostDataStore.edit { it.clear() }
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(AES_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val spec = KeyGenParameterSpec.Builder(
            AES_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        kg.init(spec)
        return kg.generateKey()
    }

    private fun encryptString(plaintext: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val plainBytes = plaintext.toByteArray(StandardCharsets.UTF_8)
        val encrypted = cipher.doFinal(plainBytes)
        Arrays.fill(plainBytes, 0.toByte())
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptString(cipherB64: String): String? {
        return try {
            val combined = Base64.decode(cipherB64, Base64.NO_WRAP)
            if (combined.size <= IV_BYTES) return null
            val iv = combined.copyOfRange(0, IV_BYTES)
            val encrypted = combined.copyOfRange(IV_BYTES, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(encrypted)
            val out = String(plainBytes, StandardCharsets.UTF_8)
            Arrays.fill(plainBytes, 0.toByte())
            out
        } catch (_: Throwable) {
            null
        }
    }
}
