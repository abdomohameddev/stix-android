package dev.codixa.stix.net

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Saved packs. Kept on the device so it works signed out; the platform endpoint
 * (/api/me/favorites) is not published yet, and this store is the seam for it.
 */
object Favorites {

    private const val PREFS = "stix_favorites"
    private const val KEY_ITEMS = "items"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun ids(ctx: Context): Set<String> = items(ctx).map { it.id }.toSet()

    fun isSaved(ctx: Context, id: String): Boolean = ids(ctx).contains(id)

    fun items(ctx: Context): List<PackSummary> {
        val raw = prefs(ctx).getString(KEY_ITEMS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                Json.pack(o)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun toggle(ctx: Context, pack: PackSummary): Boolean {
        val current = items(ctx).toMutableList()
        val existing = current.indexOfFirst { it.id == pack.id }
        val saved: Boolean
        if (existing >= 0) {
            current.removeAt(existing)
            saved = false
        } else {
            current.add(0, pack)
            saved = true
        }
        val arr = JSONArray()
        current.forEach { p -> arr.put(packToJson(p)) }
        prefs(ctx).edit().putString(KEY_ITEMS, arr.toString()).apply()
        return saved
    }

    fun remove(ctx: Context, id: String) {
        val current = items(ctx).filterNot { it.id == id }
        val arr = JSONArray()
        current.forEach { p -> arr.put(packToJson(p)) }
        prefs(ctx).edit().putString(KEY_ITEMS, arr.toString()).apply()
    }

    private fun packToJson(p: PackSummary): JSONObject = JSONObject()
        .put("id", p.id)
        .put("slug", p.slug)
        .put("name", p.name)
        .put("description", p.description)
        .put("kind", p.kind)
        .put("sticker_count", p.stickerCount)
        .put("installs", p.installs)
        .put("tray_key", p.trayKey)
        .put("published_at", p.publishedAt)
        .put("category", JSONObject().put("slug", p.categorySlug).put("name", p.categoryName))
        .put("creator", JSONObject().put("display_name", p.creatorName))
}
