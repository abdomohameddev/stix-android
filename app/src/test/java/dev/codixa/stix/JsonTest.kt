package dev.codixa.stix

import dev.codixa.stix.net.Json
import dev.codixa.stix.update.Updater
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonTest {

    @Test
    fun parsesAPackFromTheListEndpoint() {
        val body = """
            {"items":[{"id":"p1","slug":"p1","name":"Test Pack","description":"desc","kind":"static",
            "sticker_count":6,"installs":12,"category":{"slug":"animals","name":"Animals"},
            "creator":{"username":"stix","display_name":"STIX Team"},"tray_key":"p/p1/1/tray.webp",
            "published_at":1797466829186}]}
        """.trimIndent()
        val item = JSONObject(body).getJSONArray("items").getJSONObject(0)
        val pack = Json.pack(item)
        assertNotNull(pack)
        assertEquals("p1", pack!!.id)
        assertEquals("Test Pack", pack.name)
        assertEquals(6, pack.stickerCount)
        assertEquals("animals", pack.categorySlug)
        assertEquals("STIX Team", pack.creatorName)
        assertEquals(false, pack.animated)
    }

    @Test
    fun parsesPackDetailWithStickers() {
        val body = """
            {"pack":{"id":"p1","slug":"p1","name":"Test Pack","description":"desc","kind":"static",
            "sticker_count":2,"installs":0,"category":{"slug":"animals","name":"Animals"},
            "creator":{"username":"stix","display_name":"STIX Team"},"tray_key":"p/p1/1/tray.webp",
            "version":3,"image_data_version":"1797466870655"},
            "stickers":[
              {"position":2,"key":"p/p1/3/st/b.webp","width":512,"height":512,"bytes":6000,"frames":1,"emojis":["A"],"accessibility_text":"two"},
              {"position":1,"key":"p/p1/3/st/a.webp","width":512,"height":512,"bytes":5000,"frames":1,"emojis":["B"],"accessibility_text":"one"}
            ]}
        """.trimIndent()
        val detail = Json.detail(JSONObject(body))
        assertNotNull(detail)
        assertEquals(2, detail!!.stickers.size)
        assertEquals(1, detail.stickers[0].position)
        assertEquals("p/p1/3/st/a.webp", detail.stickers[0].key)
        assertEquals("1797466870655", detail.imageDataVersion)
        assertEquals(3, detail.version)
    }

    @Test
    fun resolvesThePlatformApkPathAgainstTheApiHost() {
        assertEquals(
            "https://stix.codixa-labs.workers.dev/api/app/apk/1",
            Updater.absoluteUrl("/api/app/apk/1")
        )
        assertEquals(
            "https://stix.codixa-labs.workers.dev/api/app/apk/1",
            Updater.absoluteUrl("api/app/apk/1")
        )
        assertEquals(
            "https://example.com/stix.apk",
            Updater.absoluteUrl("https://example.com/stix.apk")
        )
    }

    @Test
    fun comparesVersionsNumerically() {
        assertTrue(Updater.compareVersions("1.0.1", "1.0.0") > 0)
        assertTrue(Updater.compareVersions("1.10.0", "1.9.9") > 0)
        assertEquals(0, Updater.compareVersions("2.0", "2.0.0"))
        assertTrue(Updater.compareVersions("1.0.0", "1.0.1") < 0)
    }
}
