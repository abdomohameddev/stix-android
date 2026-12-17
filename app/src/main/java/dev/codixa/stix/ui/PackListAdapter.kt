package dev.codixa.stix.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import dev.codixa.stix.R
import dev.codixa.stix.net.PackSummary

class PackListAdapter(
    private val imagesFor: (String) -> List<String>?,
    private val onPack: (PackSummary) -> Unit,
    private val onLongPress: ((PackSummary) -> Unit)? = null
) : RecyclerView.Adapter<PackListAdapter.Holder>() {

    private val items = mutableListOf<PackSummary>()

    fun submit(packs: List<PackSummary>) {
        items.clear()
        items.addAll(packs)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_pack, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val pack = items[position]
        PackCard.bind(holder.itemView, pack, imagesFor(pack.slug), { onPack(pack) }, onLongPress?.let { lp -> { lp(pack) } })
    }

    class Holder(view: android.view.View) : RecyclerView.ViewHolder(view)
}
