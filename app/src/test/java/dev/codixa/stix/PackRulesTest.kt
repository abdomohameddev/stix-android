package dev.codixa.stix

import dev.codixa.stix.stickers.PackRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackRulesTest {

    private fun sticker(
        position: Int,
        width: Int = 512,
        height: Int = 512,
        bytes: Long = 6000,
        emojis: Int = 2,
        a11y: Int = 20
    ) = PackRules.StickerFacts(position, width, height, bytes, emojis, a11y)

    private fun pack(
        stickers: List<PackRules.StickerFacts>,
        trayBytes: Long = 2000,
        trayW: Int = 96,
        trayH: Int = 96,
        animated: Boolean = false
    ) = PackRules.PackFacts("abc123", "Test pack", "STIX", animated, trayBytes, trayW, trayH, stickers)

    @Test
    fun aValidPackHasNoProblems() {
        assertEquals(emptyList<String>(), PackRules.problems(pack(List(6) { sticker(it + 1) })))
    }

    @Test
    fun tooFewStickersIsReported() {
        val problems = PackRules.problems(pack(List(2) { sticker(it + 1) }))
        assertTrue(problems.any { it.contains("2") })
    }

    @Test
    fun tooManyStickersIsReported() {
        val problems = PackRules.problems(pack(List(31) { sticker(it + 1) }))
        assertTrue(problems.isNotEmpty())
    }

    @Test
    fun wrongDimensionsAreReported() {
        val problems = PackRules.problems(pack(listOf(sticker(1), sticker(2), sticker(3, width = 256, height = 256))))
        assertTrue(problems.any { it.contains("256") })
    }

    @Test
    fun oversizeStaticStickerIsReported() {
        val problems = PackRules.problems(pack(listOf(sticker(1), sticker(2), sticker(3, bytes = 120 * 1024))))
        assertTrue(problems.any { it.contains("120") })
    }

    @Test
    fun animatedPackAllowsLargerFiles() {
        val stickers = listOf(sticker(1, bytes = 400 * 1024), sticker(2), sticker(3))
        assertEquals(emptyList<String>(), PackRules.problems(pack(stickers, animated = true)))
    }

    @Test
    fun stickerWithoutEmojiIsReported() {
        val problems = PackRules.problems(pack(listOf(sticker(1, emojis = 0), sticker(2), sticker(3))))
        assertTrue(problems.any { it.contains("إيموجي") })
    }

    @Test
    fun oversizeTrayIsReported() {
        val problems = PackRules.problems(pack(List(3) { sticker(it + 1) }, trayBytes = 80 * 1024))
        assertTrue(problems.isNotEmpty())
    }
}
