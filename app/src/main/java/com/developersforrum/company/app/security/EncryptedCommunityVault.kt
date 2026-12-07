package com.developersforrum.company.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.developersforrum.company.app.data.remote.NetworkClientFactory
import com.developersforrum.company.app.data.remote.dto.CommunityUserDto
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

private val Context.encryptedCommunityDataStore by preferencesDataStore(name = "devhub_community_vault")

@JsonClass(generateAdapter = true)
data class PendingFollowMutation(
    val targetUserId: String,
    val follow: Boolean,
    val createdAtMs: Long
)

@JsonClass(generateAdapter = true)
data class StoredFollowEvent(
    val timestampMs: Long,
    val targetUserId: String,
    val isFollow: Boolean
)

@JsonClass(generateAdapter = true)
data class StoredCommunityBundle(
    val users: List<CommunityUserDto> = emptyList(),
    val lastSyncedAtEpochSec: Long = 0L,
    val pendingMutations: List<PendingFollowMutation> = emptyList(),
    val recentFollowEvents: List<StoredFollowEvent> = emptyList()
)

/**
 * Keystore AES-256-GCM encrypted cache for registered community users, offline follow queues,
 * and sliding-window bot-risk event history.
 */
class EncryptedCommunityVault(private val context: Context) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val AES_KEY_ALIAS = "devhub_community_aes256_gcm_v1"
        private const val GCM_TAG_BITS = 128
        private const val IV_BYTES = 12

        private val KEY_BUNDLE_CIPHER = stringPreferencesKey("community_bundle_enc")
    }

    private val adapter = NetworkClientFactory.moshi.adapter(StoredCommunityBundle::class.java)

    val bundleFlow: Flow<StoredCommunityBundle> =
        context.encryptedCommunityDataStore.data.map { prefs ->
            val cipher = prefs[KEY_BUNDLE_CIPHER] ?: return@map StoredCommunityBundle()
            val plain = decryptString(cipher) ?: return@map StoredCommunityBundle()
            runCatching { adapter.fromJson(plain) }.getOrNull() ?: StoredCommunityBundle()
        }

    suspend fun loadBundle(): StoredCommunityBundle {
        val prefs = context.encryptedCommunityDataStore.data.first()
        val cipher = prefs[KEY_BUNDLE_CIPHER] ?: return StoredCommunityBundle()
        val plain = decryptString(cipher) ?: return StoredCommunityBundle()
        return runCatching { adapter.fromJson(plain) }.getOrNull() ?: StoredCommunityBundle()
    }

    suspend fun saveBundle(bundle: StoredCommunityBundle) {
        val json = adapter.toJson(bundle)
        val cipher = encryptString(json)
        context.encryptedCommunityDataStore.edit { prefs ->
            prefs[KEY_BUNDLE_CIPHER] = cipher
        }
    }

    suspend fun clearAll() {
        context.encryptedCommunityDataStore.edit { it.clear() }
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
