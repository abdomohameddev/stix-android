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

    suspend fun packs(limit: Int = 120, sort: String? = null): List<PackSummary> = withContext(Dispatchers.IO) {
        val q = StringBuilder("$BASE/api/packs?limit=$limit")
        if (sort != null) q.append("&sort=$sort")
        val arr = JSONObject(getText(q.toString())).optJSONArray("items") ?: JSONArray()
        (0 until arr.length()).mapNotNull { Json.pack(arr.optJSONObject(it)) }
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

    fun getText(url: String): String {
        val conn = open(url)
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw HttpStatusException(code, url)
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 25000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept", "*/*")
        return c
    }

    class HttpStatusException(val code: Int, val url: String) : IOException("HTTP $code for $url")
}
