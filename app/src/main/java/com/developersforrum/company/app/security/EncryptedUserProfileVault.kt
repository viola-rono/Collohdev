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
import com.developersforrum.company.app.data.remote.dto.PublicUserProfileDto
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

private val Context.encryptedUserProfilesDataStore by preferencesDataStore(name = "devhub_user_profiles_vault")

@JsonClass(generateAdapter = true)
data class CachedConnectionList(
    val allowed: Boolean = true,
    val users: List<CommunityUserDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class PendingNicknameMutation(
    val targetUserId: String,
    val nickname: String,
    val updatedAtMs: Long
)

@JsonClass(generateAdapter = true)
data class PendingBlockMutation(
    val targetUserId: String,
    val username: String,
    val displayName: String,
    val createdAtMs: Long
)

@JsonClass(generateAdapter = true)
data class PendingUserReport(
    val localId: String,
    val targetUserId: String,
    val reason: String,
    val details: String,
    val createdAtMs: Long
)

@JsonClass(generateAdapter = true)
data class StoredUserProfilesBundle(
    val profiles: Map<String, PublicUserProfileDto> = emptyMap(),
    val nicknames: Map<String, String> = emptyMap(),
    val connectionsCache: Map<String, CachedConnectionList> = emptyMap(),
    val pendingNicknames: List<PendingNicknameMutation> = emptyList(),
    val pendingBlocks: List<PendingBlockMutation> = emptyList(),
    val pendingReports: List<PendingUserReport> = emptyList()
)

/**
 * Keystore AES-256-GCM encrypted cache for visited user profiles, private nicknames,
 * connection lists (followers/following/subscribers), and offline block/report/nickname queues.
 */
class EncryptedUserProfileVault(private val context: Context) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val AES_KEY_ALIAS = "devhub_user_profiles_aes256_gcm_v1"
        private const val GCM_TAG_BITS = 128
        private const val IV_BYTES = 12

        private val KEY_BUNDLE_CIPHER = stringPreferencesKey("user_profiles_bundle_enc")
    }

    private val adapter = NetworkClientFactory.moshi.adapter(StoredUserProfilesBundle::class.java)

    val bundleFlow: Flow<StoredUserProfilesBundle> =
        context.encryptedUserProfilesDataStore.data.map { prefs ->
            val cipher = prefs[KEY_BUNDLE_CIPHER] ?: return@map StoredUserProfilesBundle()
            val plain = decryptString(cipher) ?: return@map StoredUserProfilesBundle()
            runCatching { adapter.fromJson(plain) }.getOrNull() ?: StoredUserProfilesBundle()
        }

    suspend fun loadBundle(): StoredUserProfilesBundle {
        val prefs = context.encryptedUserProfilesDataStore.data.first()
        val cipher = prefs[KEY_BUNDLE_CIPHER] ?: return StoredUserProfilesBundle()
        val plain = decryptString(cipher) ?: return StoredUserProfilesBundle()
        return runCatching { adapter.fromJson(plain) }.getOrNull() ?: StoredUserProfilesBundle()
    }

    suspend fun saveBundle(bundle: StoredUserProfilesBundle) {
        // Bound local cache size to 50 profiles to keep vault compact
        val boundedProfiles = if (bundle.profiles.size > 50) {
            bundle.profiles.entries.toList().takeLast(50).associate { it.key to it.value }
        } else {
            bundle.profiles
        }
        val json = adapter.toJson(bundle.copy(profiles = boundedProfiles))
        val cipher = encryptString(json)
        context.encryptedUserProfilesDataStore.edit { prefs ->
            prefs[KEY_BUNDLE_CIPHER] = cipher
        }
    }

    suspend fun clearAll() {
        context.encryptedUserProfilesDataStore.edit { it.clear() }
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
