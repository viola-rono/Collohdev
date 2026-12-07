package com.developersforrum.company.app.security

import android.annotation.SuppressLint
import android.content.Context
import android.media.MediaDrm
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager
import com.developersforrum.company.app.core.CountryCatalog
import com.developersforrum.company.app.core.CountryItem
import com.developersforrum.company.app.core.NativeCoreBridge
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Derives a stable, privacy-preserving cryptographic device identifier (SHA-256) that survives
 * app reinstalls via hardware-backed Widevine MediaDrm device ID + Android ID + Keystore key binding.
 * Also gathers zero-permission device signals (SIM/carrier ISO, MCC, timezone, locale) for silent
 * country selection.
 */
class DeviceIdentityProvider(private val context: Context) {

    companion object {
        private val WIDEVINE_UUID = UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val DEVICE_ATTEST_ALIAS = "devhub_device_binding_key_v1"
    }

    @Volatile
    private var cachedDeviceIdHash: String? = null

    @SuppressLint("HardwareIds")
    fun getStableDeviceIdHash(): String {
        cachedDeviceIdHash?.let { return it }
        synchronized(this) {
            cachedDeviceIdHash?.let { return it }

            val widevineHex = readWidevineDeviceIdHex()
            val androidId = runCatching {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
            }.getOrDefault("")
            val attestationTag = ensureDeviceBindingKeyTag()
            val hardwareBasis = if (widevineHex.isNotEmpty()) {
                "$widevineHex:${Build.BRAND}:${Build.MODEL}"
            } else {
                "$androidId:${Build.BOARD}:${Build.BRAND}:${Build.DEVICE}:${Build.HARDWARE}"
            }

            val digest = NativeCoreBridge.computeDeviceBindingDigest(
                stableId = hardwareBasis,
                packageName = context.packageName,
                attestationId = attestationTag
            )
            cachedDeviceIdHash = digest
            return digest
        }
    }

    fun detectSilentCountry(): CountryItem {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val simIso = runCatching { tm?.simCountryIso.orEmpty() }.getOrDefault("")
        val networkIso = runCatching { tm?.networkCountryIso.orEmpty() }.getOrDefault("")
        val operator = runCatching { tm?.networkOperator.orEmpty() }.getOrDefault("")
        val mcc = if (operator.length >= 3) operator.substring(0, 3) else ""
        val tzId = TimeZone.getDefault().id
        val localeIso = Locale.getDefault().country

        val resolvedIso = NativeCoreBridge.inferCountryIso(
            networkIso = networkIso,
            simIso = simIso,
            localeIso = localeIso,
            timezoneId = tzId,
            mcc = mcc
        )
        return CountryCatalog.findByIso(resolvedIso) ?: CountryCatalog.all().first()
    }

    private fun readWidevineDeviceIdHex(): String {
        var drm: MediaDrm? = null
        return try {
            drm = MediaDrm(WIDEVINE_UUID)
            val bytes = drm.getPropertyByteArray(MediaDrm.PROPERTY_DEVICE_UNIQUE_ID)
            NativeCoreBridge.sha256Hex(bytes)
        } catch (_: Throwable) {
            ""
        } finally {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    drm?.close()
                } else {
                    @Suppress("DEPRECATION")
                    drm?.release()
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun ensureDeviceBindingKeyTag(): String {
        return try {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (!ks.containsAlias(DEVICE_ATTEST_ALIAS)) {
                val spec = android.security.keystore.KeyGenParameterSpec.Builder(
                    DEVICE_ATTEST_ALIAS,
                    android.security.keystore.KeyProperties.PURPOSE_SIGN
                )
                    .setDigests(android.security.keystore.KeyProperties.DIGEST_SHA256)
                    .build()
                val kpg = KeyPairGenerator.getInstance(
                    android.security.keystore.KeyProperties.KEY_ALGORITHM_EC,
                    KEYSTORE_PROVIDER
                )
                kpg.initialize(spec)
                kpg.generateKeyPair()
            }
            val pubBytes = ks.getCertificate(DEVICE_ATTEST_ALIAS)?.publicKey?.encoded
            if (pubBytes != null) NativeCoreBridge.sha256Hex(pubBytes) else "ks-fallback"
        } catch (_: Throwable) {
            "ks-unavailable"
        }
    }
}
