package dev.codixa.stix.net

data class PackSummary(
    val id: String,
    val slug: String,
    val name: String,
    val description: String,
    val kind: String,
    val stickerCount: Int,
    val installs: Int,
    val categorySlug: String,
    val categoryName: String,
    val creatorName: String,
    val trayKey: String,
    val publishedAt: Long
) {
    val animated: Boolean get() = kind.equals("animated", true)
}

data class StickerInfo(
    val position: Int,
    val key: String,
    val width: Int,
    val height: Int,
    val bytes: Long,
    val frames: Int,
    val emojis: List<String>,
    val accessibility: String
)

data class PackDetail(
    val pack: PackSummary,
    val version: Int,
    val imageDataVersion: String,
    val stickers: List<StickerInfo>
)

data class Category(val slug: String, val name: String, val count: Int)

data class Stats(val packs: Int, val stickers: Int, val creators: Int)

data class MyPack(val pack: PackSummary, val status: String, val rejection: String?)

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String
)
