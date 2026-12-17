package dev.codixa.stix.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.TextView
import dev.codixa.stix.R
import dev.codixa.stix.net.Api
import dev.codixa.stix.net.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Receives stix://auth?code=... from the platform after Google sign-in in a Custom Tab,
 * trades the code for a session cookie, and hands the user to the app signed in.
 */
class AuthCallbackActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_callback)
        val status = findViewById<TextView>(R.id.callback_status)
        status.text = getString(R.string.auth_checking)

        val code = codeFrom(intent?.data)
        if (code.isNullOrBlank()) {
            status.text = getString(R.string.auth_failed)
            return
        }

        scope.launch {
            val result = Api.exchangeCode(code)
            val cookie = result.cookie
            if (cookie.isNullOrBlank()) {
                when (result.status) {
                    410 -> {
                        status.text = getString(R.string.auth_expired)
                        startActivity(Intent(this@AuthCallbackActivity, LoginActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK))
                        finish()
                    }
                    403 -> status.text = getString(R.string.auth_inactive)
                    401 -> status.text = getString(R.string.auth_failed)
                    else -> status.text = getString(R.string.auth_failed)
                }
                return@launch
            }
            Session.save(this@AuthCallbackActivity, cookie, null)
            val profile = try {
                Api.me(cookie)
            } catch (e: Exception) {
                null
            }
            if (profile != null) Session.save(this@AuthCallbackActivity, cookie, profile)
            Session.setSkippedLogin(this@AuthCallbackActivity, false)
            startActivity(Intent(this@AuthCallbackActivity, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        }
    }

    private fun codeFrom(uri: Uri?): String? {
        if (uri == null) return null
        return uri.getQueryParameter("code") ?: uri.getQueryParameter("auth_code")
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
