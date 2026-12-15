/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.discord

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.j.m3play.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import timber.log.Timber

data class AuthCodeResult(val code: String, val state: String)

class DiscordOAuthActivity : Activity() {

    companion object {
        private const val TAG = "DiscordOAuth"

        @Volatile
        private var deferred: CompletableDeferred<AuthCodeResult>? = null

        fun newDeferred(): CompletableDeferred<AuthCodeResult> {
            val d = CompletableDeferred<AuthCodeResult>()
            deferred = d
            return d
        }

        suspend fun awaitCode(timeoutMs: Long = 120_000L): AuthCodeResult {
            val d = deferred ?: throw CancellationException("No pending authorization")
            return withTimeout(timeoutMs) { d.await() }
        }

        fun cancelPending() {
            deferred?.let { d ->
                if (!d.isCompleted) {
                    d.completeExceptionally(CancellationException("Authorization cancelled by user"))
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleCallbackIntent(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        handleCallbackIntent(intent)
    }

    private fun returnToMainAndFinish() {
        runCatching {
            val returnIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(returnIntent)
        }
        finish()
    }

    private fun handleCallbackIntent(callbackIntent: Intent?) {
        val uri = callbackIntent?.data ?: run {
            Timber.tag(TAG).w("OAuthActivity: no URI in intent")
            returnToMainAndFinish()
            return
        }

        val code = uri.getQueryParameter("code")
        val state = uri.getQueryParameter("state")
        val error = uri.getQueryParameter("error")
        val errorDescription = uri.getQueryParameter("error_description")

        if (error != null) {
            val detail = listOfNotNull(error, errorDescription?.takeIf { it.isNotBlank() }).joinToString(": ")
            Timber.tag(TAG).w("OAuthActivity: callback error=%s", detail)
            deferred?.completeExceptionally(
                DiscordAuthException.OAuthCallbackError(error, detail)
            )
            returnToMainAndFinish()
            return
        }

        if (code.isNullOrBlank()) {
            Timber.tag(TAG).w("OAuthActivity: missing code in callback URI")
            deferred?.completeExceptionally(
                DiscordAuthException.InvalidGrant("Discord callback did not include an authorization code.")
            )
            returnToMainAndFinish()
            return
        }

        Timber.tag(TAG).i("OAuthActivity: received code (length=%d)", code.length)
        deferred?.complete(AuthCodeResult(code = code, state = state ?: ""))
        returnToMainAndFinish()
    }
}
