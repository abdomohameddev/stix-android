package dev.codixa.stix.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Api {

    const val BASE = "https://stix.codixa-labs.workers.dev"
    private const val UA = "STIX-Android"

    fun imageUrl(key: String): String = "$BASE/api/s/$key"
    fun wastickersUrl(packId: String): String = "$BASE/api/packs/$packId/wastickers"
    fun packPageUrl(slug: String): String = "$BASE/p/$slug"

    suspend fun packs(
        limit: Int = 120,
        sort: String? = null,
        q: String? = null,
        category: String? = null
    ): List<PackSummary> = withContext(Dispatchers.IO) {
        val url = StringBuilder("$BASE/api/packs?limit=$limit")
        if (!sort.isNullOrBlank()) url.append("&sort=").append(sort)
        if (!category.isNullOrBlank()) url.append("&category=").append(java.net.URLEncoder.encode(category, "UTF-8"))
        if (!q.isNullOrBlank()) url.append("&q=").append(java.net.URLEncoder.encode(q, "UTF-8"))
        val arr = JSONObject(getText(url.toString())).optJSONArray("items") ?: JSONArray()
        (0 until arr.length()).mapNotNull { Json.pack(arr.optJSONObject(it)) }
    }

    suspend fun favorites(cookie: String): List<PackSummary> = withContext(Dispatchers.IO) {
        val arr = JSONObject(getText("$BASE/api/me/favorites?limit=100", cookie))
            .optJSONArray("items") ?: JSONArray()
        (0 until arr.length()).mapNotNull { Json.pack(arr.optJSONObject(it)) }
    }

    suspend fun setFavorite(cookie: String, packId: String, saved: Boolean): Boolean = withContext(Dispatchers.IO) {
        try {
            if (saved) {
                send("POST", "$BASE/api/me/favorites", cookie, JSONObject().put("pack_id", packId).toString())
            } else {
                send("DELETE", "$BASE/api/me/favorites/$packId", cookie, null)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun categories(): List<Category> = withContext(Dispatchers.IO) {
        val arr = JSONObject(getText("$BASE/api/categories")).optJSONArray("items") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val slug = o.optString("slug")
            if (slug.isEmpty()) null
            else Category(slug, o.optString("name"), o.optInt("pack_count", 0))
        }
    }

    suspend fun search(query: String): List<PackSummary> = packs(limit = 60, q = query)

    /**
     * Trades the one-time code from stix://auth for a session cookie.
     * Returns the cookie string to keep, or null when the exchange failed.
     */
    data class ExchangeResult(val status: Int, val cookie: String?)

    suspend fun exchangeCode(code: String): ExchangeResult = withContext(Dispatchers.IO) {
        val conn = open("$BASE/api/auth/exchange", null)
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            val body = JSONObject().put("code", code).toString()
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = conn.responseCode
            val headers = conn.headerFields
            try {
                conn.inputStream.close()
            } catch (e: Exception) {
                // no body
            }
            if (status !in 200..299) return@withContext ExchangeResult(status, null)
            val cookies = headers["Set-Cookie"]?.mapNotNull { raw ->
                raw.substringBefore(";").trim().takeIf { it.contains("=") }
            }
            ExchangeResult(status, cookies?.joinToString("; ")?.takeIf { it.isNotBlank() })
        } catch (e: Exception) {
            ExchangeResult(0, null)
        } finally {
            conn.disconnect()
        }
    }

    /** Throws HttpStatusException(401) when the cookie is not a live session. */
    suspend fun me(cookie: String): Profile? = withContext(Dispatchers.IO) {
        val body = getText("$BASE/api/me", cookie)
        try {
            val root = JSONObject(body)
            val o = root.optJSONObject("user") ?: root.optJSONObject("profile") ?: root
            val name = o.optString("name").ifEmpty { o.optString("display_name") }
            val username = o.optString("username")
            val id = o.optString("id").ifEmpty { username }
            if (name.isEmpty() && username.isEmpty()) return@withContext null
            Profile(
                id = id,
                name = name.ifEmpty { username },
                username = username,
                avatarUrl = o.optString("avatar_url").ifEmpty { o.optString("avatarUrl") },
                email = o.optString("email")
            )
        } catch (e: Exception) {
            null
        }
    }

    suspend fun myPackRows(cookie: String): List<MyPack> = withContext(Dispatchers.IO) {
        val body = try {
            getText("$BASE/api/me/packs?limit=100", cookie)
        } catch (e: Exception) {
            return@withContext emptyList()
        }
        try {
            val arr = JSONObject(body).optJSONArray("items") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val pack = Json.pack(o) ?: return@mapNotNull null
                val rejection = o.optJSONObject("rejection")
                val reason = rejection?.let { r ->
                    listOf(r.optString("title"), r.optString("note"))
                        .filter { it.isNotBlank() }
                        .joinToString(" — ")
                        .ifBlank { null }
                }
                MyPack(pack, o.optString("status"), reason)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun myPacks(cookie: String): List<PackSummary> = withContext(Dispatchers.IO) {
        val body = try {
            getText("$BASE/api/me/packs", cookie)
        } catch (e: Exception) {
            return@withContext emptyList()
        }
        try {
            val root = JSONObject(body)
            val arr = root.optJSONArray("items") ?: root.optJSONArray("packs") ?: JSONArray()
            (0 until arr.length()).mapNotNull { Json.pack(arr.optJSONObject(it)) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun stats(): Stats? = withContext(Dispatchers.IO) {
        try {
            val o = JSONObject(getText("$BASE/api/stats"))
            Stats(o.optInt("packs"), o.optInt("stickers"), o.optInt("creators"))
        } catch (e: Exception) {
            null
        }
    }

    suspend fun detail(idOrSlug: String): PackDetail = withContext(Dispatchers.IO) {
        val body = getText("$BASE/api/packs/$idOrSlug")
        Json.detail(JSONObject(body)) ?: throw IOException("bad pack payload")
    }

    /** Returns null when the server answers 404 (no update endpoint yet). */
    suspend fun getTextOrNull(url: String): String? = withContext(Dispatchers.IO) {
        try {
            getText(url)
        } catch (e: HttpStatusException) {
            if (e.code == 404) null else throw e
        }
    }

    suspend fun download(url: String, dest: File, onProgress: (Long, Long) -> Unit = { _, _ -> }): Long =
        withContext(Dispatchers.IO) {
            dest.parentFile?.mkdirs()
            val conn = open(url)
            try {
                val code = conn.responseCode
                if (code !in 200..299) throw HttpStatusException(code, url)
                val total = conn.contentLengthLong
                var written = 0L
                conn.inputStream.use { input ->
                    dest.outputStream().use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            written += read
                            onProgress(written, total)
                        }
                    }
                }
                written
            } finally {
                conn.disconnect()
            }
        }

    fun send(method: String, url: String, cookie: String?, body: String?): String {
        val conn = open(url, cookie)
        try {
            conn.requestMethod = method
            conn.setRequestProperty("Content-Type", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (code !in 200..299) throw HttpStatusException(code, url)
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    fun getText(url: String, cookie: String? = null): String {
        val conn = open(url, cookie)
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw HttpStatusException(code, url)
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String, cookie: String? = null): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        if (!cookie.isNullOrBlank()) c.setRequestProperty("Cookie", cookie)
        c.connectTimeout = 15000
        c.readTimeout = 25000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept", "*/*")
        return c
    }

    class HttpStatusException(val code: Int, val url: String) : IOException("HTTP $code for $url")
}
