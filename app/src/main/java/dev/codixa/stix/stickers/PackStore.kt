package dev.codixa.stix.stickers

import android.content.Context
import android.graphics.BitmapFactory
import dev.codixa.stix.net.Api
import dev.codixa.stix.net.PackDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

data class InstalledSticker(val file: String, val emojis: String, val a11y: String)

data class InstalledPack(
    val identifier: String,
    val name: String,
    val publisher: String,
    val trayFile: String,
    val imageDataVersion: String,
    val animated: Boolean,
    val stickers: List<InstalledSticker>
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("identifier", identifier)
        o.put("name", name)
        o.put("publisher", publisher)
        o.put("trayFile", trayFile)
        o.put("imageDataVersion", imageDataVersion)
        o.put("animated", animated)
        val arr = JSONArray()
        stickers.forEach { s ->
            val so = JSONObject()
            so.put("file", s.file)
            so.put("emojis", s.emojis)
            so.put("a11y", s.a11y)
            arr.put(so)
        }
        o.put("stickers", arr)
        return o
    }

    companion object {
        fun from(o: JSONObject): InstalledPack? {
            val id = o.optString("identifier")
            if (id.isEmpty()) return null
            val arr = o.optJSONArray("stickers") ?: JSONArray()
            val list = mutableListOf<InstalledSticker>()
            for (i in 0 until arr.length()) {
                val so = arr.optJSONObject(i) ?: continue
                val file = so.optString("file")
                if (file.isEmpty()) continue
                list.add(InstalledSticker(file, so.optString("emojis"), so.optString("a11y")))
            }
            return InstalledPack(
                identifier = id,
                name = o.optString("name"),
                publisher = o.optString("publisher"),
                trayFile = o.optString("trayFile").ifEmpty { "tray.webp" },
                imageDataVersion = o.optString("imageDataVersion").ifEmpty { "1" },
                animated = o.optBoolean("animated", false),
                stickers = list
            )
        }
    }
}

class PackInvalidException(val problems: List<String>) : IOException(problems.joinToString(" | "))

object PackStore {

    private const val INDEX = "index.json"

    fun root(ctx: Context): File = File(ctx.filesDir, "packs")
    fun packDir(ctx: Context, identifier: String): File = File(root(ctx), identifier)
    private fun indexFile(ctx: Context): File = File(root(ctx), INDEX)

    fun readIndex(ctx: Context): List<InstalledPack> {
        val f = indexFile(ctx)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { InstalledPack.from(arr.optJSONObject(it) ?: return@mapNotNull null) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun stored(ctx: Context, identifier: String): InstalledPack? =
        readIndex(ctx).firstOrNull { it.identifier == identifier }

    private fun writeIndex(ctx: Context, packs: List<InstalledPack>) {
        val arr = JSONArray()
        packs.forEach { arr.put(it.toJson()) }
        val f = indexFile(ctx)
        f.parentFile?.mkdirs()
        f.writeText(arr.toString())
    }

    fun remove(ctx: Context, identifier: String) {
        val remaining = readIndex(ctx).filterNot { it.identifier == identifier }
        writeIndex(ctx, remaining)
        packDir(ctx, identifier).deleteRecursively()
    }

    /**
     * Downloads a pack's stickers and tray into internal storage, checks every
     * WhatsApp limit, and only then registers it for the ContentProvider.
     */
    suspend fun install(
        ctx: Context,
        detail: PackDetail,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): InstalledPack = withContext(Dispatchers.IO) {
        val pack = detail.pack
        val dir = packDir(ctx, pack.id)
        if (dir.exists()) dir.deleteRecursively()
        dir.mkdirs()

        val totalSteps = detail.stickers.size + 1
        var done = 0

        val trayFile = File(dir, "tray.webp")
        Api.download(Api.imageUrl(pack.trayKey), trayFile)
        done++
        onProgress(done, totalSteps)

        val files = mutableListOf<File>()
        detail.stickers.forEach { s ->
            val f = File(dir, "${s.position}.webp")
            Api.download(Api.imageUrl(s.key), f)
            files.add(f)
            done++
            onProgress(done, totalSteps)
        }

        val trayBounds = bounds(trayFile)
        val facts = PackRules.PackFacts(
            identifier = pack.id,
            name = pack.name,
            publisher = pack.creatorName,
            animated = pack.animated,
            trayBytes = trayFile.length(),
            trayWidth = trayBounds.first,
            trayHeight = trayBounds.second,
            stickers = detail.stickers.mapIndexed { index, s ->
                val f = files[index]
                val b = bounds(f)
                PackRules.StickerFacts(
                    position = s.position,
                    width = b.first,
                    height = b.second,
                    bytes = f.length(),
                    emojis = s.emojis.size,
                    a11yChars = s.accessibility.length
                )
            }
        )

        val problems = PackRules.problems(facts)
        if (problems.isNotEmpty()) {
            dir.deleteRecursively()
            throw PackInvalidException(problems)
        }

        val installed = InstalledPack(
            identifier = pack.id,
            name = pack.name,
            publisher = pack.creatorName.ifBlank { "STIX" },
            trayFile = "tray.webp",
            imageDataVersion = detail.imageDataVersion,
            animated = pack.animated,
            stickers = detail.stickers.mapIndexed { index, s ->
                InstalledSticker(
                    file = files[index].name,
                    emojis = s.emojis.joinToString(","),
                    a11y = s.accessibility
                )
            }
        )

        val all = readIndex(ctx).filterNot { it.identifier == installed.identifier } + installed
        writeIndex(ctx, all)
        installed
    }

    private fun bounds(f: File): Pair<Int, Int> {
        val o = BitmapFactory.Options()
        o.inJustDecodeBounds = true
        BitmapFactory.decodeFile(f.absolutePath, o)
        return o.outWidth to o.outHeight
    }
}
