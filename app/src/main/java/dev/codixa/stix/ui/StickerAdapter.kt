package dev.codixa.stix.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import dev.codixa.stix.R

class StickerAdapter(
    private val urls: List<String>,
    private val onClick: (Int) -> Unit
) : RecyclerView.Adapter<StickerAdapter.Holder>() {

    override fun getItemCount(): Int = urls.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_sticker, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        ImageLoader.load(holder.image, urls[position])
        holder.itemView.setOnClickListener { onClick(position) }
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.sticker_img)
    }
}
