package dev.codixa.stix.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import dev.codixa.stix.BuildConfig
import dev.codixa.stix.net.Api
import dev.codixa.stix.net.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Updater {

    private const val GITHUB_LATEST =
        "https://api.github.com/repos/abdomohameddev/stix-android/releases/latest"

    private sealed interface PlatformResult {
        data class Answer(val update: UpdateInfo?) : PlatformResult
        data object Unavailable : PlatformResult
    }

    /**
     * The platform's release endpoint is the source of truth. Returns null when the
     * installed build is current, throws nothing: a failed check falls back to the
     * GitHub release, and only a total failure surfaces as an error to the caller.
     */
    private const val TAG = "STIX"

    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        when (val result = tryPlatform()) {
            is PlatformResult.Answer -> {
                Log.i(TAG, "update: platform answered, update=${result.update?.versionName}")
                result.update
            }
            PlatformResult.Unavailable -> {
                Log.i(TAG, "update: platform unavailable, trying github")
                val fromGithub = fromGithub()
                Log.i(TAG, "update: github answered, update=${fromGithub?.versionName}")
                fromGithub
            }
        }
    }

    private suspend fun tryPlatform(): PlatformResult {
        val body = try {
            Api.getTextOrNull("${Api.BASE}/api/app/latest")
        } catch (e: Exception) {
            null
        } ?: return PlatformResult.Unavailable

        return try {
            val o = JSONObject(body)
            val code = o.optInt("version_code", 0)
            val name = o.optString("version_name")
            val rawUrl = o.optString("apk_url")
            if (code <= 0 || rawUrl.isEmpty()) {
                PlatformResult.Unavailable
            } else {
                Log.i(TAG, "update: platform version_code=$code installed=${BuildConfig.VERSION_CODE}")
                val update = if (code > BuildConfig.VERSION_CODE) {
                    UpdateInfo(code, name, absoluteUrl(rawUrl), o.optString("notes"))
                } else {
                    null
                }
                PlatformResult.Answer(update)
            }
        } catch (e: Exception) {
            PlatformResult.Unavailable
        }
    }

    /** apk_url is served as a path such as /api/app/apk/1, so resolve it against the API host. */
    fun absoluteUrl(raw: String): String = when {
        raw.startsWith("http://") || raw.startsWith("https://") -> raw
        raw.startsWith("/") -> Api.BASE + raw
        else -> "${Api.BASE}/$raw"
    }

    private suspend fun fromGithub(): UpdateInfo? {
        val conn = URL(GITHUB_LATEST).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "STIX-Android")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("GitHub returned $code")
            val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = o.optString("tag_name").removePrefix("v").removePrefix("V")
            val assets = o.optJSONArray("assets") ?: return null
            var apkUrl = ""
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name")
                if (name.endsWith(".apk", true)) {
                    apkUrl = a.optString("browser_download_url")
                    break
                }
            }
            if (apkUrl.isEmpty() || tag.isEmpty()) return null
            if (compareVersions(tag, BuildConfig.VERSION_NAME) <= 0) return null
            return UpdateInfo(0, tag, apkUrl, o.optString("body"))
        } finally {
            conn.disconnect()
        }
    }

    fun compareVersions(a: String, b: String): Int {
        val pa = a.split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    suspend fun download(ctx: Context, info: UpdateInfo, onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(ctx.cacheDir, "update")
            if (dir.exists()) dir.listFiles()?.forEach { it.delete() }
            dir.mkdirs()
            val file = File(dir, "stix-${info.versionName}.apk")
            Api.download(info.apkUrl, file) { written, total ->
                if (total > 0) onProgress(((written * 100) / total).toInt())
            }
            file
        }

    fun canInstall(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        return ctx.packageManager.canRequestPackageInstalls()
    }

    fun openInstallPermission(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
        intent.data = Uri.parse("package:${ctx.packageName}")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    }

    fun install(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
        intent.setDataAndType(uri, "application/vnd.android.package-archive")
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    }
}
