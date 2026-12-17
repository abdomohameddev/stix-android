package dev.codixa.stix.ui

import android.graphics.Color
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import dev.codixa.stix.R
import dev.codixa.stix.net.Category
import dev.codixa.stix.net.PackSummary
import dev.codixa.stix.net.Stats

sealed interface Row {
    data object Hero : Row
    data object Chips : Row
    data object Skeleton : Row
    data class SectionRow(val title: String) : Row
    data class TrendRow(val packs: List<PackSummary>) : Row
    data class PackRow(val pack: PackSummary) : Row
    data class Message(val text: String, val action: Boolean = false) : Row
}

class HomeAdapter(
    private val imagesFor: (String) -> List<String>?,
    private val requestDetail: (String) -> Unit,
    private val onPack: (PackSummary) -> Unit,
    private val onCategory: (String?) -> Unit,
    private val onCta: () -> Unit,
    private val onRetry: () -> Unit,
    private val onLongPress: (PackSummary) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val rows = mutableListOf<Row>()

    var stats: Stats? = null
    var categories: List<Category> = emptyList()
    var selectedCategory: String? = null
    var trendingFullSpan = true

    fun submit(newRows: List<Row>) {
        rows.clear()
        rows.addAll(newRows)
        notifyDataSetChanged()
    }

    fun isFullSpan(position: Int): Boolean = when (rows[position]) {
        is Row.PackRow -> false
        else -> true
    }

    fun firstPackPosition(): Int = rows.indexOfFirst { it is Row.PackRow }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is Row.Hero -> T_HERO
        is Row.Chips -> T_CHIPS
        is Row.Skeleton -> T_SKELETON
        is Row.SectionRow -> T_SECTION
        is Row.TrendRow -> T_TREND
        is Row.PackRow -> T_PACK
        is Row.Message -> T_MSG
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            T_HERO -> SimpleHolder(inflater.inflate(R.layout.item_hero, parent, false))
            T_CHIPS -> SimpleHolder(inflater.inflate(R.layout.item_chips, parent, false))
            T_SKELETON -> SimpleHolder(inflater.inflate(R.layout.item_skeleton, parent, false))
            T_SECTION -> SimpleHolder(inflater.inflate(R.layout.item_section, parent, false))
            T_TREND -> SimpleHolder(inflater.inflate(R.layout.item_trending, parent, false))
            T_MSG -> SimpleHolder(inflater.inflate(R.layout.item_message, parent, false))
            else -> SimpleHolder(inflater.inflate(R.layout.item_pack, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val view = holder.itemView
        when (val row = rows[position]) {
            is Row.Hero -> bindHero(view)
            is Row.Chips -> bindChips(view)
            is Row.Skeleton -> {
                val pulse = android.animation.ObjectAnimator.ofFloat(view, "alpha", 0.35f, 1f)
                pulse.duration = 850
                pulse.repeatCount = android.animation.ObjectAnimator.INFINITE
                pulse.repeatMode = android.animation.ObjectAnimator.REVERSE
                pulse.start()
            }
            is Row.SectionRow -> {
                view.findViewById<TextView>(R.id.section_title).text = row.title
                view.findViewById<TextView>(R.id.section_link).visibility = View.GONE
            }
            is Row.TrendRow -> bindTrend(view, row.packs)
            is Row.PackRow -> {
                val images = imagesFor(row.pack.slug)
                if (images == null) requestDetail(row.pack.slug)
                PackCard.bind(view, row.pack, images, { onPack(row.pack) }, { onLongPress(row.pack) })
            }
            is Row.Message -> {
                view.findViewById<TextView>(R.id.message_text).text = row.text
                val action = view.findViewById<TextView>(R.id.message_action)
                action.visibility = if (row.action) View.VISIBLE else View.GONE
                action.setOnClickListener { onRetry() }
            }
        }
    }

    private fun bindHero(view: View) {
        val container = view.findViewById<LinearLayout>(R.id.hero_stats)
        container.removeAllViews()
        val s = stats
        val items = listOf(
            (s?.packs ?: 0).toString() to view.context.getString(R.string.stat_packs),
            (s?.stickers ?: 0).toString() to view.context.getString(R.string.stat_stickers),
            (s?.creators ?: 0).toString() to view.context.getString(R.string.stat_creators)
        )
        items.forEach { (value, label) ->
            val col = LinearLayout(view.context)
            col.orientation = LinearLayout.VERTICAL
            col.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

            val v = TextView(view.context)
            v.text = value
            v.setTextColor(Color.WHITE)
            v.textSize = 26f
            v.typeface = androidx.core.content.res.ResourcesCompat.getFont(view.context, R.font.plex_bold)
            col.addView(v)

            val k = TextView(view.context)
            k.text = label
            k.setTextColor(Color.parseColor("#B8FFFFFF"))
            k.textSize = 10.5f
            col.addView(k)
            container.addView(col)
        }
        view.findViewById<View>(R.id.hero_cta).setOnClickListener { onCta() }
    }

    private fun bindChips(view: View) {
        val container = view.findViewById<LinearLayout>(R.id.chip_row)
        container.removeAllViews()
        addChip(container, view.context.getString(R.string.section_all), selectedCategory == null) {
            onCategory(null)
        }
        categories.forEach { cat ->
            addChip(container, cat.name, selectedCategory == cat.slug) {
                onCategory(cat.slug)
            }
        }
    }

    private fun addChip(container: LinearLayout, label: String, active: Boolean, onClick: () -> Unit) {
        val tv = TextView(container.context)
        tv.text = label
        tv.textSize = 12.5f
        tv.gravity = Gravity.CENTER
        tv.setPadding(dp(16), 0, dp(16), 0)
        tv.height = dp(38)
        tv.setTextColor(if (active) Color.WHITE else Color.parseColor("#8E8E9A"))
        tv.background = container.context.getDrawable(if (active) R.drawable.bg_chip_active else R.drawable.bg_chip)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38))
        lp.marginEnd = dp(8)
        tv.layoutParams = lp
        tv.setOnClickListener { onClick() }
        container.addView(tv)
    }

    private fun bindTrend(view: View, packs: List<PackSummary>) {
        val container = view.findViewById<LinearLayout>(R.id.trend_row)
        container.removeAllViews()
        val inflater = LayoutInflater.from(view.context)
        packs.take(8).forEach { pack ->
            val images = imagesFor(pack.slug)
            if (images == null) requestDetail(pack.slug)
            val card = inflater.inflate(R.layout.item_pack, container, false)
            val lp = LinearLayout.LayoutParams(dp(168), ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.marginEnd = dp(12)
            card.layoutParams = lp
            PackCard.bind(card, pack, images, { onPack(pack) }, { onLongPress(pack) })
            container.addView(card)
        }
    }

    private fun dp(value: Int): Int =
        (value * android.content.res.Resources.getSystem().displayMetrics.density).toInt()

    class SimpleHolder(view: View) : RecyclerView.ViewHolder(view)

    companion object {
        private const val T_HERO = 0
        private const val T_CHIPS = 1
        private const val T_SECTION = 2
        private const val T_TREND = 3
        private const val T_PACK = 4
        private const val T_MSG = 5
        private const val T_SKELETON = 6
    }
}
