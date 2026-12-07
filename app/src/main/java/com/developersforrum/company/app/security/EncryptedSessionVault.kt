package com.developersforrum.company.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.developersforrum.company.app.core.NativeCoreBridge
import kotlinx.coroutines.flow.first
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.encryptedAuthDataStore by preferencesDataStore(name = "devhub_encrypted_vault")

data class StoredSession(
    val accessToken: String,
    val refreshToken: String,
    val role: String,
    val deviceIdHash: String,
    val expiresAtEpochSec: Long,
    val refreshExpiresAtEpochSec: Long,
    val authProvider: String,
    val maskedIdentifier: String
)

data class StoredCooldown(
    val requestsInWindow: Int,
    val resendUnlockEpochSec: Long,
    val hourCooldownUntilEpochSec: Long,
    val activePhoneE164: String
)

/**
 * Hardware-backed Android Keystore AES-256-GCM encrypted session and rate-limit persistence.
 * Ensures sensitive tokens and phone metadata are encrypted at rest and bound to the current device.
 */
class EncryptedSessionVault(
    private val context: Context,
    private val deviceIdentityProvider: DeviceIdentityProvider
) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val AES_KEY_ALIAS = "devhub_vault_aes256_gcm_v1"
        private const val GCM_TAG_BITS = 128
        private const val IV_BYTES = 12
        private const val DEFAULT_REFRESH_TTL_SEC = 2_592_000L

        private val KEY_SESSION_CIPHER = stringPreferencesKey("s_enc")
        private val KEY_COOLDOWN_COUNT = longPreferencesKey("rl_cnt")
        private val KEY_RESEND_UNLOCK = longPreferencesKey("rl_res")
        private val KEY_HOUR_COOLDOWN = longPreferencesKey("rl_hr")
        private val KEY_ACTIVE_PHONE_CIPHER = stringPreferencesKey("rl_ph")
        private val KEY_DEBUG_CHALLENGE_CIPHER = stringPreferencesKey("dbg_ch")
    }

    suspend fun saveSession(session: StoredSession) {
        val currentDevice = deviceIdentityProvider.getStableDeviceIdHash()
        require(NativeCoreBridge.constantTimeEquals(session.deviceIdHash, currentDevice)) {
            "Token device binding mismatch"
        }
        val payload = listOf(
            session.accessToken,
            session.refreshToken,
            session.role,
            session.deviceIdHash,
            session.expiresAtEpochSec.toString(),
            session.authProvider,
            session.maskedIdentifier,
            session.refreshExpiresAtEpochSec.toString()
        ).joinToString("\u001F")
        val cipherB64 = encryptString(payload)
        context.encryptedAuthDataStore.edit { prefs ->
            prefs[KEY_SESSION_CIPHER] = cipherB64
        }
    }

    suspend fun loadVerifiedSession(): StoredSession? {
        val prefs = context.encryptedAuthDataStore.data.first()
        val cipherB64 = prefs[KEY_SESSION_CIPHER] ?: return null
        val plain = decryptString(cipherB64) ?: return null
        val parts = plain.split('\u001F')
        if (parts.size < 7) {
            clearSession()
            return null
        }
        val currentDevice = deviceIdentityProvider.getStableDeviceIdHash()
        val storedDevice = parts[3]
        if (!NativeCoreBridge.constantTimeEquals(storedDevice, currentDevice)) {
            clearSession()
            return null
        }
        val accessExp = parts[4].toLongOrNull() ?: 0L
        val refreshExp = parts.getOrNull(7)?.toLongOrNull() ?: (accessExp + DEFAULT_REFRESH_TTL_SEC)
        return StoredSession(
            accessToken = parts[0],
            refreshToken = parts[1],
            role = parts[2],
            deviceIdHash = storedDevice,
            expiresAtEpochSec = accessExp,
            refreshExpiresAtEpochSec = refreshExp,
            authProvider = parts[5],
            maskedIdentifier = parts[6]
        )
    }

    suspend fun clearSession() {
        context.encryptedAuthDataStore.edit { prefs ->
            prefs.remove(KEY_SESSION_CIPHER)
        }
    }

    suspend fun saveCooldown(cooldown: StoredCooldown) {
        val phoneEnc = if (cooldown.activePhoneE164.isNotEmpty()) encryptString(cooldown.activePhoneE164) else ""
        context.encryptedAuthDataStore.edit { prefs ->
            prefs[KEY_COOLDOWN_COUNT] = cooldown.requestsInWindow.toLong()
            prefs[KEY_RESEND_UNLOCK] = cooldown.resendUnlockEpochSec
            prefs[KEY_HOUR_COOLDOWN] = cooldown.hourCooldownUntilEpochSec
            prefs[KEY_ACTIVE_PHONE_CIPHER] = phoneEnc
        }
    }

    suspend fun loadCooldown(): StoredCooldown {
        val prefs = context.encryptedAuthDataStore.data.first()
        val phoneEnc = prefs[KEY_ACTIVE_PHONE_CIPHER].orEmpty()
        val phonePlain = if (phoneEnc.isNotEmpty()) decryptString(phoneEnc).orEmpty() else ""
        return StoredCooldown(
            requestsInWindow = (prefs[KEY_COOLDOWN_COUNT] ?: 0L).toInt(),
            resendUnlockEpochSec = prefs[KEY_RESEND_UNLOCK] ?: 0L,
            hourCooldownUntilEpochSec = prefs[KEY_HOUR_COOLDOWN] ?: 0L,
            activePhoneE164 = phonePlain
        )
    }

    suspend fun saveLocalChallengeHash(challengeId: String, otpHash: String, phoneE164: String) {
        val encoded = encryptString("$challengeId\u001F$otpHash\u001F$phoneE164")
        context.encryptedAuthDataStore.edit { prefs ->
            prefs[KEY_DEBUG_CHALLENGE_CIPHER] = encoded
        }
    }

    suspend fun loadLocalChallengeHash(): Triple<String, String, String>? {
        val prefs = context.encryptedAuthDataStore.data.first()
        val enc = prefs[KEY_DEBUG_CHALLENGE_CIPHER] ?: return null
        val plain = decryptString(enc) ?: return null
        val parts = plain.split('\u001F')
        if (parts.size != 3) return null
        return Triple(parts[0], parts[1], parts[2])
    }

    suspend fun clearLocalChallengeHash() {
        context.encryptedAuthDataStore.edit { prefs ->
            prefs.remove(KEY_DEBUG_CHALLENGE_CIPHER)
        }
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
