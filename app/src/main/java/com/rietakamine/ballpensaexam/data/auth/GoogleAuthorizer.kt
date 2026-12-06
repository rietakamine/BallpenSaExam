package com.rietakamine.ballpensaexam.data.auth

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

sealed interface TokenResult {
    data class Token(val value: String) : TokenResult
    /** Google needs the person to approve access once. Launch [intent] and call again afterwards. */
    data class NeedsConsent(val intent: PendingIntent) : TokenResult
    data class Failed(val message: String) : TokenResult
}

/**
 * Gets short-lived Google access tokens for Sheets (and a read-only list of file names in Drive,
 * used only by the sheet picker). Signing in alone does not grant these; the person approves them once.
 */
class GoogleAuthorizer(private val context: Context) {
    private val sheetsScope = Scope("https://www.googleapis.com/auth/spreadsheets")
    private val driveNamesScope = Scope("https://www.googleapis.com/auth/drive.metadata.readonly")

    suspend fun requestToken(accountEmail: String?): TokenResult {
        val builder = AuthorizationRequest.builder().setRequestedScopes(listOf(sheetsScope, driveNamesScope))
        if (!accountEmail.isNullOrBlank()) builder.setAccount(Account(accountEmail, "com.google"))
        return try {
            val result = Identity.getAuthorizationClient(context).authorize(builder.build()).await()
            val pending = result.pendingIntent
            when {
                result.hasResolution() && pending != null -> TokenResult.NeedsConsent(pending)
                result.accessToken == null -> TokenResult.Failed("Google didn't give access. Try again.")
                sheetsScope.scopeUri !in result.grantedScopes ->
                    TokenResult.Failed("Google Sheets access wasn't allowed. Tap Allow and accept every permission.")
                else -> TokenResult.Token(result.accessToken!!)
            }
        } catch (e: ApiException) {
            TokenResult.Failed(e.message ?: "Couldn't reach Google.")
        } catch (e: Exception) {
            TokenResult.Failed(e.message ?: "Couldn't reach Google.")
        }
    }
}
