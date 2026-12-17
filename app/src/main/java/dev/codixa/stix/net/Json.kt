package dev.codixa.stix.net

import org.json.JSONArray
import org.json.JSONObject

object Json {

    fun pack(o: JSONObject?): PackSummary? {
        if (o == null) return null
        val id = o.optString("id")
        if (id.isEmpty()) return null
        val cat = o.optJSONObject("category")
        val creator = o.optJSONObject("creator")
        val creatorName = creator?.optString("display_name")?.takeIf { it.isNotBlank() }
            ?: creator?.optString("username").orEmpty()
        return PackSummary(
            id = id,
            slug = o.optString("slug").ifEmpty { id },
            name = o.optString("name"),
            description = o.optString("description"),
            kind = o.optString("kind").ifEmpty { "static" },
            stickerCount = o.optInt("sticker_count", 0),
            installs = o.optInt("installs", 0),
            categorySlug = cat?.optString("slug").orEmpty(),
            categoryName = cat?.optString("name").orEmpty(),
            creatorName = creatorName,
            trayKey = o.optString("tray_key"),
            publishedAt = o.optLong("published_at", 0L)
        )
    }

    fun sticker(o: JSONObject?): StickerInfo? {
        if (o == null) return null
        val key = o.optString("key")
        if (key.isEmpty()) return null
        val emojis = mutableListOf<String>()
        val arr: JSONArray? = o.optJSONArray("emojis")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val e = arr.optString(i)
                if (e.isNotEmpty()) emojis.add(e)
            }
        }
        return StickerInfo(
            position = o.optInt("position", 0),
            key = key,
            width = o.optInt("width", 0),
            height = o.optInt("height", 0),
            bytes = o.optLong("bytes", 0L),
            frames = o.optInt("frames", 1),
            emojis = emojis,
            accessibility = o.optString("accessibility_text")
        )
    }

    fun detail(o: JSONObject): PackDetail? {
        val p = pack(o.optJSONObject("pack")) ?: return null
        val arr = o.optJSONArray("stickers")
        val stickers = mutableListOf<StickerInfo>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                sticker(arr.optJSONObject(i))?.let { stickers.add(it) }
            }
        }
        val packObj = o.optJSONObject("pack")
        return PackDetail(
            pack = p,
            version = packObj?.optInt("version", 0) ?: 0,
            imageDataVersion = packObj?.optString("image_data_version").orEmpty()
                .ifEmpty { (packObj?.optInt("version", 0) ?: 0).toString() },
            stickers = stickers.sortedBy { it.position }
        )
    }
}
