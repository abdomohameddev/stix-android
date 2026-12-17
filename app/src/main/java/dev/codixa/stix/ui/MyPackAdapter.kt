package dev.codixa.stix.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import dev.codixa.stix.R
import dev.codixa.stix.net.PackSummary

/** One row per pack the signed-in account uploaded, with its real review status. */
class MyPackAdapter(private val onPack: (PackSummary) -> Unit) : RecyclerView.Adapter<MyPackAdapter.Holder>() {

    data class Item(val pack: PackSummary, val status: String, val rejection: String?)

    private val items = mutableListOf<Item>()

    fun submit(newItems: List<Item>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_my_pack, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.name.text = item.pack.name
        holder.status.text = item.status
        holder.count.text = "${item.pack.stickerCount} استيكر"
        if (item.rejection.isNullOrBlank()) {
            holder.rejection.visibility = View.GONE
        } else {
            holder.rejection.visibility = View.VISIBLE
            holder.rejection.text = item.rejection
        }
        holder.itemView.setOnClickListener { onPack(item.pack) }
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.my_pack_name)
        val status: TextView = view.findViewById(R.id.my_pack_status)
        val count: TextView = view.findViewById(R.id.my_pack_count)
        val rejection: TextView = view.findViewById(R.id.my_pack_rejection)
    }
}
