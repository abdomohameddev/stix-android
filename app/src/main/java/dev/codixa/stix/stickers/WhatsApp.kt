package dev.codixa.stix.stickers

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

object WhatsApp {

    const val CONSUMER = "com.whatsapp"
    const val BUSINESS = "com.whatsapp.w4b"

    private const val ACTION_ENABLE = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
    private const val WHITELIST_CONSUMER = "com.whatsapp.provider.sticker_whitelist_check"
    private const val WHITELIST_BUSINESS = "com.whatsapp.w4b.provider.sticker_whitelist_check"

    fun installedPackages(ctx: Context): List<String> {
        val pm = ctx.packageManager
        return listOf(CONSUMER, BUSINESS).filter { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (e: PackageManager.NameNotFoundException) {
                false
            }
        }
    }

    /** The documented intent that asks WhatsApp to add a pack this app provides. */
    fun addIntent(pkg: String, identifier: String, name: String, authority: String): Intent {
        val intent = Intent(ACTION_ENABLE)
        intent.setPackage(pkg)
        intent.putExtra("sticker_pack_id", identifier)
        intent.putExtra("sticker_pack_authority", authority)
        intent.putExtra("sticker_pack_name", name)
        return intent
    }

    /** WhatsApp's own answer to "is this pack added?", via its whitelist provider. */
    fun isWhitelisted(ctx: Context, pkg: String, identifier: String, authority: String): Boolean {
        val provider = if (pkg == BUSINESS) WHITELIST_BUSINESS else WHITELIST_CONSUMER
        val uri = Uri.parse("content://$provider/is_whitelisted").buildUpon()
            .appendQueryParameter("authority", authority)
            .appendQueryParameter("identifier", identifier)
            .build()
        return try {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex("result")
                    idx >= 0 && cursor.getInt(idx) == 1
                } else {
                    false
                }
            } ?: false
        } catch (e: Exception) {
            false
        }
    }
}
