package com.developersforrum.company.app.security

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.SecureRandom
import java.util.Base64

sealed interface GoogleSignInResult {
    data class Success(val idToken: String, val email: String) : GoogleSignInResult
    data object Cancelled : GoogleSignInResult
    data class Failed(val reason: String, val isNetworkError: Boolean = false) : GoogleSignInResult
}

/**
 * Integrates Jetpack Credential Manager for real Google Sign-In verification.
 */
class GoogleCredentialGateway {

    suspend fun requestGoogleIdToken(activity: Activity): GoogleSignInResult {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (webClientId.isEmpty() || webClientId == "UNCONFIGURED") {
            return GoogleSignInResult.Failed(
                reason = if (BuildConfig.DEBUG) {
                    "Google Web Client ID not configured in Secrets"
                } else {
                    "An error has occurred. Try again."
                }
            )
        }

        val credentialManager = CredentialManager.create(activity)
        val nonceBytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(nonceBytes)

        val googleOption = GetSignInWithGoogleOption.Builder(webClientId)
            .setNonce(nonce)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        return try {
            val response = credentialManager.getCredential(activity, request)
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                GoogleSignInResult.Success(
                    idToken = googleCred.idToken,
                    email = googleCred.id
                )
            } else {
                GoogleSignInResult.Failed("Unsupported credential type")
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInResult.Cancelled
        } catch (_: NoCredentialException) {
            GoogleSignInResult.Failed("No Google account available on device")
        } catch (ex: GetCredentialException) {
            val msg = ex.message.orEmpty()
            val networkIssue = msg.contains("network", ignoreCase = true)
            GoogleSignInResult.Failed(
                reason = if (BuildConfig.DEBUG) msg.ifEmpty { "Google sign-in failed" } else "An error has occurred. Try again.",
                isNetworkError = networkIssue
            )
        } catch (_: Throwable) {
            GoogleSignInResult.Failed("An error has occurred. Try again.")
        }
    }
}
