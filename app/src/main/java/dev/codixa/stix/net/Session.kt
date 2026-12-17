package dev.codixa.stix.net

import android.content.Context
import org.json.JSONObject

data class Profile(
    val id: String,
    val name: String,
    val username: String,
    val avatarUrl: String,
    val email: String = ""
)

/** Keeps the platform session cookie and the signed-in profile on the device. */
object Session {

    private const val PREFS = "stix_session"
    private const val KEY_COOKIE = "cookie"
    private const val KEY_PROFILE = "profile"
    private const val KEY_SKIPPED = "skipped"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun cookie(ctx: Context): String? = prefs(ctx).getString(KEY_COOKIE, null)?.takeIf { it.isNotBlank() }

    fun isSignedIn(ctx: Context): Boolean = cookie(ctx) != null

    fun save(ctx: Context, cookie: String, profile: Profile?) {
        prefs(ctx).edit()
            .putString(KEY_COOKIE, cookie)
            .putString(KEY_PROFILE, profile?.let { profileToJson(it).toString() })
            .apply()
    }

    fun profile(ctx: Context): Profile? {
        val raw = prefs(ctx).getString(KEY_PROFILE, null) ?: return null
        return try {
            val o = JSONObject(raw)
            Profile(
                id = o.optString("id"),
                name = o.optString("name"),
                username = o.optString("username"),
                avatarUrl = o.optString("avatarUrl"),
                email = o.optString("email")
            )
        } catch (e: Exception) {
            null
        }
    }

    fun signOut(ctx: Context) {
        prefs(ctx).edit().remove(KEY_COOKIE).remove(KEY_PROFILE).apply()
    }

    fun skippedLogin(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_SKIPPED, false)

    fun setSkippedLogin(ctx: Context, skipped: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_SKIPPED, skipped).apply()
    }

    fun profileToJson(p: Profile): JSONObject = JSONObject()
        .put("id", p.id)
        .put("name", p.name)
        .put("username", p.username)
        .put("avatarUrl", p.avatarUrl)
}
