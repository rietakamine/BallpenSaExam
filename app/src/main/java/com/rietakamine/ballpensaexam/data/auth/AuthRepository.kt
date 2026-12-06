package com.rietakamine.ballpensaexam.data.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.rietakamine.ballpensaexam.R
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class AuthUser(
    val uid: String,
    val email: String?,
    val displayName: String?,
    /** Signed in with Google, so Google Sheets can be used. Email/password accounts have no Google access. */
    val isGoogle: Boolean,
)

sealed interface AuthOutcome {
    data object Ok : AuthOutcome
    /** The person closed the Google account picker. Not an error. */
    data object Cancelled : AuthOutcome
    data class Failed(val message: String) : AuthOutcome
}

/** Firebase Authentication: Google or email + password. Everything here is optional; the app works signed out. */
class AuthRepository(private val context: Context) {
    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

    val user: Flow<AuthUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.toAuthUser()) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun current(): AuthUser? = auth.currentUser?.toAuthUser()

    private fun FirebaseUser.toAuthUser() = AuthUser(
        uid = uid,
        email = email,
        displayName = displayName,
        isGoogle = providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID },
    )

    suspend fun signInWithEmail(email: String, password: String): AuthOutcome {
        validate(email, password)?.let { return AuthOutcome.Failed(it) }
        return try {
            auth.signInWithEmailAndPassword(email.trim(), password).await()
            AuthOutcome.Ok
        } catch (e: Exception) {
            AuthOutcome.Failed(explain(e))
        }
    }

    suspend fun createWithEmail(email: String, password: String): AuthOutcome {
        validate(email, password)?.let { return AuthOutcome.Failed(it) }
        return try {
            auth.createUserWithEmailAndPassword(email.trim(), password).await()
            AuthOutcome.Ok
        } catch (e: Exception) {
            AuthOutcome.Failed(explain(e))
        }
    }

    suspend fun sendPasswordReset(email: String): AuthOutcome {
        if (email.isBlank() || "@" !in email) return AuthOutcome.Failed("Enter your email address first.")
        return try {
            auth.sendPasswordResetEmail(email.trim()).await()
            AuthOutcome.Ok
        } catch (e: Exception) {
            AuthOutcome.Failed(explain(e))
        }
    }

    /** [activityContext] must be an Activity (Credential Manager shows its account sheet over it). */
    suspend fun signInWithGoogle(activityContext: Context): AuthOutcome {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (id == 0) return AuthOutcome.Failed("Google sign-in isn't set up yet. Follow SETUP_CLOUD_SYNC.md, step 1.")
        val webClientId = context.getString(id)
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
            .build()
        return try {
            val credential = CredentialManager.create(activityContext).getCredential(activityContext, request).credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                auth.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await()
                AuthOutcome.Ok
            } else {
                AuthOutcome.Failed("Google sign-in returned something unexpected.")
            }
        } catch (e: GetCredentialCancellationException) {
            android.util.Log.w("Auth", "Google sign-in cancelled or blocked", e)
            AuthOutcome.Failed(
                "Google sign-in was cancelled or blocked. If you picked an account, this app's SHA-1 " +
                        "isn't registered in Firebase yet (SETUP_CLOUD_SYNC.md, step 1)."
            )
        } catch (e: NoCredentialException) {
            AuthOutcome.Failed("No Google account found on this phone. Add one in Settings, or use email.")
        } catch (e: GetCredentialException) {
            AuthOutcome.Failed(e.message ?: "Google sign-in failed.")
        } catch (e: Exception) {
            AuthOutcome.Failed(explain(e))
        }
    }

    fun signOut() {
        auth.signOut()
    }

    private fun validate(email: String, password: String): String? = when {
        email.isBlank() || "@" !in email -> "Enter your email address."
        password.length < 6 -> "The password needs at least 6 characters."
        else -> null
    }

    private fun explain(e: Exception): String = when (e) {
        is FirebaseAuthWeakPasswordException -> "That password is too weak. Use at least 6 characters."
        is FirebaseAuthUserCollisionException -> "That email already has an account. Sign in instead."
        is FirebaseAuthInvalidUserException -> "No account with that email."
        is FirebaseAuthInvalidCredentialsException -> "Wrong email or password."
        is FirebaseNetworkException -> "No internet connection."
        else -> e.message ?: "Something went wrong. Try again."
    }
}
