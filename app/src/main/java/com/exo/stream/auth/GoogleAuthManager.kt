package com.exo.stream.auth

import android.content.Context
import android.webkit.CookieManager
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.exo.stream.data.AppPreferences
import com.exo.stream.data.GoogleAccountProfile
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

sealed class AuthResult {
    data class Success(val profile: GoogleAccountProfile) : AuthResult()
    data class UseWebViewFallback(val reason: String) : AuthResult()
    data class Error(val message: String) : AuthResult()
}

/**
 * Supports both:
 * 1) Native Google Sign-In via Android Credential Manager (when an OAuth 2.0 Web Client ID is set).
 * 2) Direct persistent WebView Google/YouTube Sign-In session (works out of the box with zero API keys).
 */
class GoogleAuthManager(
    private val context: Context,
    private val preferences: AppPreferences
) {
    private val credentialManager = CredentialManager.create(context)

    suspend fun signInWithCredentialManager(activityContext: Context): AuthResult {
        val clientId = preferences.webClientId.value.trim()
        if (clientId.isBlank()) {
            return AuthResult.UseWebViewFallback(
                "Opening Google Sign-In for YouTube directly (no Web Client ID configured)."
            )
        }
        return try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val response = credentialManager.getCredential(
                request = request,
                context = activityContext
            )
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val profile = GoogleAccountProfile(
                    email = googleCred.id,
                    displayName = googleCred.displayName ?: googleCred.id.substringBefore('@'),
                    photoUrl = googleCred.profilePictureUri?.toString(),
                    signedInViaWebView = false
                )
                preferences.saveGoogleAccount(profile)
                AuthResult.Success(profile)
            } else {
                AuthResult.Error("Unexpected credential type received.")
            }
        } catch (e: GetCredentialException) {
            AuthResult.UseWebViewFallback(e.message ?: "Switching to WebView Google Sign-In.")
        } catch (e: Exception) {
            AuthResult.Error(e.message ?: "Google Sign-In failed.")
        }
    }

    fun markWebViewGoogleSession(emailHint: String = "YouTube Account (Signed In)") {
        val profile = GoogleAccountProfile(
            email = emailHint,
            displayName = "Google / YouTube",
            photoUrl = null,
            signedInViaWebView = true
        )
        preferences.saveGoogleAccount(profile)
    }

    fun hasYouTubeAuthCookie(): Boolean {
        val cookies = runCatching {
            CookieManager.getInstance().getCookie("https://www.youtube.com").orEmpty() +
                ";" +
                CookieManager.getInstance().getCookie("https://accounts.google.com").orEmpty()
        }.getOrDefault("")
        return cookies.contains("SID=") ||
            cookies.contains("SAPISID=") ||
            cookies.contains("__Secure-3PSID=") ||
            cookies.contains("LOGIN_INFO=")
    }

    suspend fun signOut() {
        runCatching {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        }
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies(null)
            cookieManager.flush()
        }
        preferences.saveGoogleAccount(null)
    }
}
