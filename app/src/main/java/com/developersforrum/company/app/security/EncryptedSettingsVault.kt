package com.developersforrum.company.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.developersforrum.company.app.data.remote.NetworkClientFactory
import com.developersforrum.company.app.data.remote.dto.BlockedAccountDto
import com.developersforrum.company.app.data.remote.dto.SafetyTicketDto
import com.developersforrum.company.app.data.remote.dto.UserSettingsDto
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

private val Context.encryptedSettingsDataStore by preferencesDataStore(name = "devhub_settings_vault")

@JsonClass(generateAdapter = true)
data class StoredSafetyTicket(
    val localId: String,
    val remoteId: String?,
    val category: String,
    val subject: String,
    val description: String,
    val status: String,
    val createdAtEpochSec: Long,
    val pendingUpload: Boolean
)

@JsonClass(generateAdapter = true)
data class StoredSettingsBundle(
    val settings: UserSettingsDto = UserSettingsDto(),
    val blockedAccounts: List<BlockedAccountDto> = emptyList(),
    val pendingUnblockIds: List<String> = emptyList(),
    val tickets: List<StoredSafetyTicket> = emptyList()
)

/**
 * Hardware-backed Android Keystore AES-256-GCM encrypted persistence for user settings, privacy rules,
 * download preferences, blocked accounts, and queued offline safety tickets.
 */
class EncryptedSettingsVault(private val context: Context) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val AES_KEY_ALIAS = "devhub_settings_aes256_gcm_v1"
        private const val GCM_TAG_BITS = 128
        private const val IV_BYTES = 12

        private val KEY_BUNDLE_CIPHER = stringPreferencesKey("settings_bundle_enc")
        private val KEY_PENDING_SETTINGS_SYNC = booleanPreferencesKey("pending_settings_sync")
    }

    private val adapter = NetworkClientFactory.moshi.adapter(StoredSettingsBundle::class.java)

    val bundleFlow: Flow<StoredSettingsBundle> =
        context.encryptedSettingsDataStore.data.map { prefs ->
            val cipher = prefs[KEY_BUNDLE_CIPHER] ?: return@map StoredSettingsBundle()
            val plain = decryptString(cipher) ?: return@map StoredSettingsBundle()
            runCatching { adapter.fromJson(plain) }.getOrNull() ?: StoredSettingsBundle()
        }

    val pendingSettingsSyncFlow: Flow<Boolean> =
        context.encryptedSettingsDataStore.data.map { prefs ->
            prefs[KEY_PENDING_SETTINGS_SYNC] ?: false
        }

    suspend fun loadBundle(): StoredSettingsBundle {
        val prefs = context.encryptedSettingsDataStore.data.first()
        val cipher = prefs[KEY_BUNDLE_CIPHER] ?: return StoredSettingsBundle()
        val plain = decryptString(cipher) ?: return StoredSettingsBundle()
        return runCatching { adapter.fromJson(plain) }.getOrNull() ?: StoredSettingsBundle()
    }

    suspend fun saveBundle(bundle: StoredSettingsBundle, markSettingsDirty: Boolean? = null) {
        val json = adapter.toJson(bundle)
        val cipher = encryptString(json)
        context.encryptedSettingsDataStore.edit { prefs ->
            prefs[KEY_BUNDLE_CIPHER] = cipher
            if (markSettingsDirty != null) {
                prefs[KEY_PENDING_SETTINGS_SYNC] = markSettingsDirty
            }
        }
    }

    suspend fun isPendingSettingsSync(): Boolean {
        return context.encryptedSettingsDataStore.data.first()[KEY_PENDING_SETTINGS_SYNC] ?: false
    }

    suspend fun setPendingSettingsSync(pending: Boolean) {
        context.encryptedSettingsDataStore.edit { prefs ->
            prefs[KEY_PENDING_SETTINGS_SYNC] = pending
        }
    }

    suspend fun clearAll() {
        context.encryptedSettingsDataStore.edit { it.clear() }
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

fun SafetyTicketDto.toStored(): StoredSafetyTicket = StoredSafetyTicket(
    localId = ticketId,
    remoteId = ticketId,
    category = category,
    subject = subject,
    description = description,
    status = status,
    createdAtEpochSec = createdAtEpochSec,
    pendingUpload = false
)
