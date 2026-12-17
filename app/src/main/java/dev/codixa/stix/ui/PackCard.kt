package dev.codixa.stix.ui

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import dev.codixa.stix.R
import dev.codixa.stix.net.Api
import dev.codixa.stix.net.PackSummary

object PackCard {

    private val ART = intArrayOf(R.id.art1, R.id.art2, R.id.art3, R.id.art4)

    fun bind(root: View, pack: PackSummary, stickerImages: List<String>?, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
        root.findViewById<TextView>(R.id.pack_name).text = pack.name
        root.findViewById<TextView>(R.id.pack_count).text = "${pack.stickerCount} استيكر"
        root.findViewById<TextView>(R.id.pack_cat).text = pack.categoryName
        root.findViewById<View>(R.id.pack_art)?.transitionName = "pack_art_${pack.id}"
        root.setOnClickListener {
            onClick()
        }
        root.setOnLongClickListener {
            onLongClick?.invoke()
            onLongClick != null
        }

        val row2 = root.findViewById<View>(R.id.row2)
        val images = stickerImages?.filter { it.isNotEmpty() }.orEmpty()

        if (images.size >= 4) {
            row2.visibility = View.VISIBLE
            ART.forEachIndexed { index, id ->
                val iv = root.findViewById<ImageView>(id)
                iv.visibility = View.VISIBLE
                ImageLoader.load(iv, images[index])
            }
        } else {
            row2.visibility = View.GONE
            ART.forEachIndexed { index, id ->
                val iv = root.findViewById<ImageView>(id)
                if (index == 0) {
                    iv.visibility = View.VISIBLE
                    val single = images.firstOrNull() ?: Api.imageUrl(pack.trayKey)
                    ImageLoader.load(iv, single)
                } else {
                    iv.visibility = View.GONE
                }
            }
        }
    }
}
