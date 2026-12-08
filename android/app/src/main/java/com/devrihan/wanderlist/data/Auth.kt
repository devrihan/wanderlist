package com.devrihan.wanderlist.data

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.devrihan.wanderlist.BuildConfig
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

object Auth {
    val status: Flow<SessionStatus> get() = Supa.client.auth.sessionStatus

    fun currentUser(): UserInfo? = Supa.client.auth.currentUserOrNull()

    /**
     * After the update from the web app: sign back in with the refresh token it left behind,
     * so nobody has to log in again. Runs once; quietly does nothing if it can't.
     */
    suspend fun restoreLegacySession() {
        val token = Prefs.getString("legacy-refresh-token") ?: return
        val auth = Supa.client.auth
        val status = auth.sessionStatus.first { it !is SessionStatus.Initializing }
        if (status is SessionStatus.NotAuthenticated) {
            runCatching {
                val session = auth.refreshSession(token)
                auth.importSession(session)
            }
        }
        Prefs.remove("legacy-refresh-token")
    }

    /** Google account picker (bottom sheet first, the full picker as a fallback), then Supabase. */
    suspend fun signInWithGoogle(activity: Activity) {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
        if (webClientId.isBlank()) throw IllegalStateException("Google sign-in is not configured")
        val cm = CredentialManager.create(activity)
        val bottom = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(true)
            .build()
        val result = try {
            cm.getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(bottom).build())
        } catch (e: GetCredentialCancellationException) {
            throw IllegalStateException("cancelled")
        } catch (e: GetCredentialException) {
            // Bottom sheet can fail on some devices/accounts — fall back to the standard picker.
            try {
                val full = GetSignInWithGoogleOption.Builder(webClientId).build()
                cm.getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(full).build())
            } catch (e2: GetCredentialCancellationException) {
                throw IllegalStateException("cancelled")
            } catch (e2: GetCredentialException) {
                throw IllegalStateException(e2.message ?: "Google sign-in failed")
            }
        }
        val cred = result.credential
        val idToken = if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            GoogleIdTokenCredential.createFrom(cred.data).idToken
        } else null
        if (idToken.isNullOrEmpty()) throw IllegalStateException("Google did not return a sign-in token")
        Supa.client.auth.signInWith(IDToken) {
            this.idToken = idToken
            provider = Google
        }
    }

    suspend fun signOut(context: Context) {
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
        runCatching { Supa.client.auth.signOut() }
    }
}
