package dev.codixa.stix.stickers

/**
 * WhatsApp's documented limits for third-party sticker packs on Android.
 * Kept free of Android APIs so it can be unit tested on the JVM.
 */
object PackRules {
    const val MIN_STICKERS = 3
    const val MAX_STICKERS = 30
    const val STICKER_SIZE = 512
    const val STATIC_MAX_BYTES = 100L * 1024
    const val ANIMATED_MAX_BYTES = 500L * 1024
    const val TRAY_MAX_BYTES = 50L * 1024
    const val TRAY_MIN_DIM = 24
    const val TRAY_MAX_DIM = 512
    const val MAX_NAME_CHARS = 128
    const val MAX_IDENTIFIER_CHARS = 128
    const val MAX_A11Y_STATIC = 125
    const val MAX_A11Y_ANIMATED = 255
    const val MAX_EMOJIS = 3

    data class StickerFacts(
        val position: Int,
        val width: Int,
        val height: Int,
        val bytes: Long,
        val emojis: Int,
        val a11yChars: Int
    )

    data class PackFacts(
        val identifier: String,
        val name: String,
        val publisher: String,
        val animated: Boolean,
        val trayBytes: Long,
        val trayWidth: Int,
        val trayHeight: Int,
        val stickers: List<StickerFacts>
    )

    fun kb(bytes: Long): String = "${bytes / 1024} كيلوبايت"

    fun problems(f: PackFacts): List<String> {
        val out = mutableListOf<String>()
        if (f.identifier.isBlank()) out.add("الباك مالوش معرّف.")
        if (f.identifier.length > MAX_IDENTIFIER_CHARS) out.add("معرّف الباك أطول من $MAX_IDENTIFIER_CHARS حرف.")
        if (f.name.isBlank()) out.add("الباك مالوش اسم.")
        if (f.name.length > MAX_NAME_CHARS) out.add("اسم الباك أطول من $MAX_NAME_CHARS حرف.")
        if (f.publisher.length > MAX_NAME_CHARS) out.add("اسم الناشر أطول من $MAX_NAME_CHARS حرف.")

        if (f.stickers.size < MIN_STICKERS || f.stickers.size > MAX_STICKERS) {
            out.add("عدد الاستيكرات ${f.stickers.size}، وواتساب بيقبل من $MIN_STICKERS لـ $MAX_STICKERS.")
        }
        if (f.trayBytes > TRAY_MAX_BYTES) {
            out.add("صورة الباك حجمها ${kb(f.trayBytes)}، والحد ${kb(TRAY_MAX_BYTES)}.")
        }
        if (f.trayWidth !in TRAY_MIN_DIM..TRAY_MAX_DIM || f.trayHeight !in TRAY_MIN_DIM..TRAY_MAX_DIM) {
            out.add("صورة الباك مقاسها ${f.trayWidth}×${f.trayHeight}، ولازم بين $TRAY_MIN_DIM و$TRAY_MAX_DIM بكسل.")
        }

        val sizeLimit = if (f.animated) ANIMATED_MAX_BYTES else STATIC_MAX_BYTES
        val a11yLimit = if (f.animated) MAX_A11Y_ANIMATED else MAX_A11Y_STATIC
        f.stickers.forEach { s ->
            if (s.width != STICKER_SIZE || s.height != STICKER_SIZE) {
                out.add("استيكر ${s.position} مقاسه ${s.width}×${s.height}، ولازم $STICKER_SIZE×$STICKER_SIZE.")
            }
            if (s.bytes > sizeLimit) {
                out.add("استيكر ${s.position} حجمه ${kb(s.bytes)}، والحد ${kb(sizeLimit)}.")
            }
            if (s.emojis < 1) out.add("استيكر ${s.position} مالوش إيموجي.")
            if (s.emojis > MAX_EMOJIS) out.add("استيكر ${s.position} فيه ${s.emojis} إيموجي، والحد $MAX_EMOJIS.")
            if (s.a11yChars > a11yLimit) out.add("وصف استيكر ${s.position} أطول من $a11yLimit حرف.")
        }
        return out
    }
}
