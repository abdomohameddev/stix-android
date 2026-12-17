package dev.codixa.stix.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import dev.codixa.stix.R

class OnboardingAdapter(private val slides: List<Pair<String, String>>) :
    RecyclerView.Adapter<OnboardingAdapter.Holder>() {

    override fun getItemCount(): Int = slides.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_onboarding, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.title.text = slides[position].first
        holder.body.text = slides[position].second
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.slide_title)
        val body: TextView = view.findViewById(R.id.slide_body)
    }
}
