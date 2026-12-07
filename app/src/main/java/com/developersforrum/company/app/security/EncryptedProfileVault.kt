package com.developersforrum.company.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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

private val Context.encryptedProfileDataStore by preferencesDataStore(name = "devhub_profile_vault")

data class UserProfileRecord(
    val displayName: String,
    val username: String,
    val countryIso: String,
    val gender: String,
    val dateOfBirth: String,
    val phoneE164: String,
    val phoneVerified: Boolean,
    val bio: String,
    val followersCount: Int,
    val followingCount: Int,
    val avatarPath: String,
    val avatarFingerprint: String,
    val backgroundPaths: List<String>,
    val backgroundFingerprints: List<String>
)

data class PendingSyncFlags(
    val pendingProfileUpdate: Boolean = false,
    val pendingAvatarUpload: Boolean = false,
    val pendingBackgroundsUpload: Boolean = false
)

/**
 * Hardware-backed Android Keystore AES-256-GCM encrypted persistence for owner profile details,
 * local sanitized media references, and durable offline sync queue flags.
 */
class EncryptedProfileVault(private val context: Context) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val AES_KEY_ALIAS = "devhub_profile_aes256_gcm_v1"
        private const val GCM_TAG_BITS = 128
        private const val IV_BYTES = 12

        private val KEY_PROFILE_CIPHER = stringPreferencesKey("prof_enc")
        private val KEY_SYNC_PROFILE = booleanPreferencesKey("sync_prof")
        private val KEY_SYNC_AVATAR = booleanPreferencesKey("sync_av")
        private val KEY_SYNC_BGS = booleanPreferencesKey("sync_bgs")
    }

    val profileFlow: Flow<UserProfileRecord?> =
        context.encryptedProfileDataStore.data.map { prefs ->
            val cipher = prefs[KEY_PROFILE_CIPHER] ?: return@map null
            deserializeProfile(decryptString(cipher) ?: return@map null)
        }

    val pendingSyncFlow: Flow<PendingSyncFlags> =
        context.encryptedProfileDataStore.data.map { prefs ->
            PendingSyncFlags(
                pendingProfileUpdate = prefs[KEY_SYNC_PROFILE] ?: false,
                pendingAvatarUpload = prefs[KEY_SYNC_AVATAR] ?: false,
                pendingBackgroundsUpload = prefs[KEY_SYNC_BGS] ?: false
            )
        }

    suspend fun loadProfile(): UserProfileRecord? {
        val prefs = context.encryptedProfileDataStore.data.first()
        val cipher = prefs[KEY_PROFILE_CIPHER] ?: return null
        val plain = decryptString(cipher) ?: return null
        return deserializeProfile(plain)
    }

    suspend fun saveProfile(record: UserProfileRecord) {
        val serialized = serializeProfile(record)
        val cipher = encryptString(serialized)
        context.encryptedProfileDataStore.edit { prefs ->
            prefs[KEY_PROFILE_CIPHER] = cipher
        }
    }

    suspend fun loadPendingSync(): PendingSyncFlags {
        val prefs = context.encryptedProfileDataStore.data.first()
        return PendingSyncFlags(
            pendingProfileUpdate = prefs[KEY_SYNC_PROFILE] ?: false,
            pendingAvatarUpload = prefs[KEY_SYNC_AVATAR] ?: false,
            pendingBackgroundsUpload = prefs[KEY_SYNC_BGS] ?: false
        )
    }

    suspend fun updatePendingSync(
        profile: Boolean? = null,
        avatar: Boolean? = null,
        backgrounds: Boolean? = null
    ) {
        context.encryptedProfileDataStore.edit { prefs ->
            if (profile != null) prefs[KEY_SYNC_PROFILE] = profile
            if (avatar != null) prefs[KEY_SYNC_AVATAR] = avatar
            if (backgrounds != null) prefs[KEY_SYNC_BGS] = backgrounds
        }
    }

    suspend fun clearAll() {
        context.encryptedProfileDataStore.edit { it.clear() }
    }

    private fun serializeProfile(r: UserProfileRecord): String {
        val bgPaths = r.backgroundPaths.joinToString("\u001E")
        val bgFps = r.backgroundFingerprints.joinToString("\u001E")
        return listOf(
            r.displayName,
            r.username,
            r.countryIso,
            r.gender,
            r.dateOfBirth,
            r.phoneE164,
            r.phoneVerified.toString(),
            r.bio,
            r.followersCount.toString(),
            r.followingCount.toString(),
            r.avatarPath,
            r.avatarFingerprint,
            bgPaths,
            bgFps
        ).joinToString("\u001F")
    }

    private fun deserializeProfile(plain: String): UserProfileRecord? {
        val p = plain.split('\u001F')
        if (p.size < 14) return null
        return UserProfileRecord(
            displayName = p[0],
            username = p[1],
            countryIso = p[2],
            gender = p[3],
            dateOfBirth = p[4],
            phoneE164 = p[5],
            phoneVerified = p[6].toBooleanStrictOrNull() ?: false,
            bio = p[7],
            followersCount = p[8].toIntOrNull() ?: 0,
            followingCount = p[9].toIntOrNull() ?: 0,
            avatarPath = p[10],
            avatarFingerprint = p[11],
            backgroundPaths = if (p[12].isEmpty()) emptyList() else p[12].split('\u001E'),
            backgroundFingerprints = if (p[13].isEmpty()) emptyList() else p[13].split('\u001E')
        )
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
