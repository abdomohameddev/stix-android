package dev.codixa.stix.stickers

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * Serves the packs this app installed to WhatsApp. The route names, column names
 * and authority shape are fixed by WhatsApp's documented sticker API; do not rename them.
 */
class StickerContentProvider : ContentProvider() {

    companion object {
        const val AUTHORITY_SUFFIX = ".stickercontentprovider"

        fun authorityFor(packageName: String): String = packageName + AUTHORITY_SUFFIX

        private const val COL_IDENTIFIER = "sticker_pack_identifier"
        private const val COL_NAME = "sticker_pack_name"
        private const val COL_PUBLISHER = "sticker_pack_publisher"
        private const val COL_ICON = "sticker_pack_icon"
        private const val COL_ANDROID_LINK = "android_play_store_link"
        private const val COL_IOS_LINK = "ios_app_download_link"
        private const val COL_PUBLISHER_EMAIL = "sticker_pack_publisher_email"
        private const val COL_PUBLISHER_WEBSITE = "sticker_pack_publisher_website"
        private const val COL_PRIVACY = "sticker_pack_privacy_policy_website"
        private const val COL_LICENSE = "sticker_pack_license_agreement_website"
        private const val COL_IMAGE_DATA_VERSION = "image_data_version"
        private const val COL_AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        private const val COL_ANIMATED = "animated_sticker_pack"

        private const val COL_STICKER_FILE = "sticker_file_name"
        private const val COL_STICKER_EMOJI = "sticker_emoji"
        private const val COL_STICKER_A11Y = "sticker_accessibility_text"
        private const val COL_STICKER_SOUND = "sticker_sound_file_name"

        private const val CODE_METADATA = 1
        private const val CODE_METADATA_ONE = 2
        private const val CODE_STICKERS = 3
        private const val CODE_ASSET = 4
    }

    private var matcher: UriMatcher? = null

    private fun matcher(): UriMatcher {
        val existing = matcher
        if (existing != null) return existing
        val authority = authorityFor(requireNotNull(context).packageName)
        val m = UriMatcher(UriMatcher.NO_MATCH)
        m.addURI(authority, "metadata", CODE_METADATA)
        m.addURI(authority, "metadata/*", CODE_METADATA_ONE)
        m.addURI(authority, "stickers/*", CODE_STICKERS)
        m.addURI(authority, "stickers_asset/*/*", CODE_ASSET)
        matcher = m
        return m
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val ctx = requireNotNull(context)
        val code = matcher().match(uri)
        return when (code) {
            CODE_METADATA -> metadataCursor(uri, PackStore.readIndex(ctx))
            CODE_METADATA_ONE -> {
                val id = uri.lastPathSegment.orEmpty()
                metadataCursor(uri, PackStore.readIndex(ctx).filter { it.identifier == id })
            }
            CODE_STICKERS -> stickersCursor(uri, PackStore.readIndex(ctx).firstOrNull { it.identifier == uri.lastPathSegment })
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }

    private fun metadataCursor(uri: Uri, packs: List<InstalledPack>): Cursor {
        val cursor = MatrixCursor(
            arrayOf(
                COL_IDENTIFIER, COL_NAME, COL_PUBLISHER, COL_ICON, COL_ANDROID_LINK, COL_IOS_LINK,
                COL_PUBLISHER_EMAIL, COL_PUBLISHER_WEBSITE, COL_PRIVACY, COL_LICENSE,
                COL_IMAGE_DATA_VERSION, COL_AVOID_CACHE, COL_ANIMATED
            )
        )
        packs.forEach { p ->
            cursor.newRow()
                .add(p.identifier)
                .add(p.name)
                .add(p.publisher)
                .add(p.trayFile)
                .add("")
                .add("")
                .add("")
                .add("")
                .add("")
                .add("")
                .add(p.imageDataVersion)
                .add(0)
                .add(if (p.animated) 1 else 0)
        }
        cursor.setNotificationUri(requireNotNull(context).contentResolver, uri)
        return cursor
    }

    private fun stickersCursor(uri: Uri, pack: InstalledPack?): Cursor {
        val cursor = MatrixCursor(
            arrayOf(COL_STICKER_FILE, COL_STICKER_EMOJI, COL_STICKER_A11Y, COL_STICKER_SOUND)
        )
        pack?.stickers?.forEach { s ->
            cursor.addRow(arrayOf(s.file, s.emojis, s.a11y, null))
        }
        cursor.setNotificationUri(requireNotNull(context).contentResolver, uri)
        return cursor
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (matcher().match(uri) != CODE_ASSET) return null
        val segments = uri.pathSegments
        if (segments.size != 3) return null
        val identifier = segments[1]
        val fileName = segments[2]
        val ctx = requireNotNull(context)
        val pack = PackStore.readIndex(ctx).firstOrNull { it.identifier == identifier } ?: return null
        val allowed = fileName == pack.trayFile || pack.stickers.any { it.file == fileName }
        if (!allowed) return null
        val file = File(PackStore.packDir(ctx, identifier), fileName)
        if (!file.exists()) return null
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0, file.length())
    }

    override fun getType(uri: Uri): String? = when (matcher().match(uri)) {
        CODE_METADATA -> "vnd.android.cursor.dir/vnd.${authorityFor(requireNotNull(context).packageName)}.metadata"
        CODE_METADATA_ONE -> "vnd.android.cursor.item/vnd.${authorityFor(requireNotNull(context).packageName)}.metadata"
        CODE_STICKERS -> "vnd.android.cursor.dir/vnd.${authorityFor(requireNotNull(context).packageName)}.stickers"
        CODE_ASSET -> "image/webp"
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException("Not supported")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Not supported")

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Not supported")
}
