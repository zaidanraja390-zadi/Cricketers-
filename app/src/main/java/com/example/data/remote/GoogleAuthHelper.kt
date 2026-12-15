package com.example.data.remote

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

object GoogleAuthHelper {
    private const val TAG = "GoogleAuthHelper"

    suspend fun attemptAutoSignIn(
        context: Context,
        onError: (String) -> Unit
    ): Boolean {
        if (Firebase.auth.currentUser != null) return true
        val activity = context.findActivity() ?: return false
        val webClientId = context.getString(R.string.default_web_client_id).trim()
        if (webClientId.isBlank() || webClientId.contains("REPLACE_ME", ignoreCase = true)) {
            return false
        }

        return try {
            val credentialManager = CredentialManager.create(context)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(activity, request)
            handleGoogleCredentialResult(result.credential)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.d(TAG, "Auto sign-in cancelled by user", e)
            false
        } catch (e: NoCredentialException) {
            Log.d(TAG, "No previously authorized Google credential found for silent sign-in", e)
            false
        } catch (e: GetCredentialException) {
            Log.d(TAG, "Silent Google sign-in skipped: ${e.message}", e)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected auto sign-in error", e)
            onError(e.localizedMessage ?: "Automatic sign-in failed.")
            false
        }
    }

    suspend fun signInWithGoogleButton(context: Context): Result<FirebaseUser> {
        val activity = context.findActivity()
            ?: return Result.failure(IllegalStateException("Unable to locate active screen for Google Sign-In."))
        val webClientId = context.getString(R.string.default_web_client_id).trim()
        if (webClientId.isBlank()) {
            return Result.failure(IllegalStateException("Google Sign-In client ID is not configured."))
        }

        return try {
            val credentialManager = CredentialManager.create(context)
            val googleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleOption)
                .build()

            val result = credentialManager.getCredential(activity, request)
            val user = handleGoogleCredentialResult(result.credential)
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.d(TAG, "User dismissed Google Sign-In sheet", e)
            Result.failure(UserCancelledSignInException())
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Google Credential Manager error", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Google Sign-In failed. Check emulator Google account & Play Services."))
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Google Sign-In failed."))
        }
    }

    private suspend fun handleGoogleCredentialResult(credential: androidx.credentials.Credential): FirebaseUser {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
            val authResult = Firebase.auth.signInWithCredential(firebaseCredential).await()
            return authResult.user
                ?: throw IllegalStateException("Firebase authentication did not return a user.")
        }
        throw IllegalStateException("Unexpected credential type received from Google Sign-In.")
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                Firebase.auth.signOut()
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Sign-out cleanup warning", e)
            }
        }
    }
}

class UserCancelledSignInException : CancellationException("Sign-in cancelled by user")
