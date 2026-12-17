package dev.codixa.stix.ui

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.codixa.stix.BuildConfig
import dev.codixa.stix.R
import dev.codixa.stix.net.Api
import dev.codixa.stix.net.Category
import dev.codixa.stix.net.PackSummary
import dev.codixa.stix.net.Stats
import dev.codixa.stix.net.UpdateInfo
import dev.codixa.stix.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var homeList: RecyclerView
    private lateinit var homeAdapter: HomeAdapter
    private lateinit var searchAdapter: PackListAdapter
    private lateinit var searchView: View
    private lateinit var aboutView: View
    private lateinit var searchInput: EditText
    private lateinit var searchStatus: TextView

    private var packs: List<PackSummary> = emptyList()
    private var trending: List<PackSummary> = emptyList()
    private var categories: List<Category> = emptyList()
    private var stats: Stats? = null
    private var selectedCategory: String? = null
    private var loading = false
    private var loadError: String? = null
    private var loadAttempt = 0

    private val detailImages = mutableMapOf<String, List<String>>()
    private val detailInFlight = mutableSetOf<String>()

    private var updateChecked = false
    private var pendingUpdate: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        homeList = findViewById(R.id.home_list)
        searchView = findViewById(R.id.search_view)
        aboutView = findViewById(R.id.about_view)
        searchInput = findViewById(R.id.search_input)
        searchStatus = findViewById(R.id.search_status)

        homeAdapter = HomeAdapter(
            imagesFor = { id -> detailImages[id] },
            requestDetail = { id -> ensureDetail(id) },
            onPack = { openPack(it) },
            onCategory = { slug ->
                selectedCategory = slug
                rebuild()
            },
            onCta = { scrollToGrid() },
            onRetry = { loadAttempt = 0; load(force = true) }
        )
        val lm = GridLayoutManager(this, 2)
        lm.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int = if (homeAdapter.isFullSpan(position)) 2 else 1
        }
        homeList.layoutManager = lm
        homeList.adapter = homeAdapter
        homeList.setHasFixedSize(false)

        searchAdapter = PackListAdapter({ key -> detailImages[key] }, { openPack(it) })
        val searchList = findViewById<RecyclerView>(R.id.search_list)
        searchList.layoutManager = GridLayoutManager(this, 2)
        searchList.adapter = searchAdapter

        findViewById<View>(R.id.btn_refresh).setOnClickListener {
            detailImages.clear()
            load(force = true)
        }

        findViewById<View>(R.id.nav_home).setOnClickListener { selectTab(0) }
        findViewById<View>(R.id.nav_search).setOnClickListener { selectTab(1) }
        findViewById<View>(R.id.nav_about).setOnClickListener { selectTab(2) }

        findViewById<TextView>(R.id.version_value).text = BuildConfig.VERSION_NAME

        val site = findViewById<TextView>(R.id.site_link)
        site.text = "المنصة: stix.codixa-labs.workers.dev"
        site.setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Api.BASE)))
        }

        findViewById<View>(R.id.btn_check_update).setOnClickListener { checkUpdate(manual = true) }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = applySearch(s?.toString().orEmpty())
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })

        selectTab(0)
        load(force = false)
        checkUpdate(manual = false)
    }

    override fun onResume() {
        super.onResume()
        val pending = pendingUpdate
        if (pending != null && pending.exists() && Updater.canInstall(this)) {
            pendingUpdate = null
            Updater.install(this, pending)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun selectTab(index: Int) {
        homeList.visibility = if (index == 0) View.VISIBLE else View.GONE
        searchView.visibility = if (index == 1) View.VISIBLE else View.GONE
        aboutView.visibility = if (index == 2) View.VISIBLE else View.GONE
        styleNav(R.id.nav_home, R.id.nav_home_icon, R.id.nav_home_label, index == 0)
        styleNav(R.id.nav_search, R.id.nav_search_icon, R.id.nav_search_label, index == 1)
        styleNav(R.id.nav_about, R.id.nav_about_icon, R.id.nav_about_label, index == 2)
        if (index == 1) searchInput.requestFocus()
        if (index != 1) searchInput.hideKeyboard()
    }

    private fun styleNav(itemId: Int, iconId: Int, labelId: Int, active: Boolean) {
        val item = findViewById<LinearLayout>(itemId)
        val icon = findViewById<ImageView>(iconId)
        val label = findViewById<TextView>(labelId)
        item.setBackgroundResource(if (active) R.drawable.bg_nav_active else android.R.color.transparent)
        val color = getColor(if (active) R.color.ink0 else R.color.text3)
        icon.imageTintList = ColorStateList.valueOf(color)
        label.setTextColor(color)
    }

    private fun load(force: Boolean) {
        if (loading) return
        loading = true
        loadError = null
        rebuild()
        scope.launch {
            try {
                val all = Api.packs(limit = 120)
                val trend = try {
                    Api.packs(limit = 6, sort = "trending")
                } catch (e: Exception) {
                    emptyList()
                }
                val cats = try {
                    Api.categories()
                } catch (e: Exception) {
                    emptyList()
                }
                packs = all
                trending = if (trend.isEmpty()) all.take(6) else trend
                categories = cats
                stats = Api.stats()
                loading = false
                loadAttempt = 0
            } catch (e: Exception) {
                loading = false
                loadError = getString(R.string.err_load)
                if (packs.isEmpty() && loadAttempt < 2) {
                    loadAttempt++
                    rebuild()
                    delay(2500)
                    load(force = true)
                    return@launch
                }
            }
            rebuild()
            if (searchInput.text.isNotEmpty()) applySearch(searchInput.text.toString())
        }
    }

    private fun rebuild() {
        val rows = mutableListOf<Row>()
        rows.add(Row.Hero)
        homeAdapter.stats = stats
        homeAdapter.categories = categories
        homeAdapter.selectedCategory = selectedCategory

        if (packs.isEmpty()) {
            val message = when {
                loadError != null -> loadError!!
                loading -> getString(R.string.pack_loading)
                else -> getString(R.string.err_load)
            }
            rows.add(Row.Message(message, action = loadError != null))
            homeAdapter.submit(rows)
            return
        }

        rows.add(Row.Chips)
        if (trending.isNotEmpty()) {
            rows.add(Row.SectionRow(getString(R.string.section_trend)))
            rows.add(Row.TrendRow(trending))
        }
        rows.add(Row.SectionRow(getString(R.string.section_all)))

        val filtered = packs.filter { selectedCategory == null || it.categorySlug == selectedCategory }
        if (filtered.isEmpty()) {
            rows.add(Row.Message(getString(R.string.search_empty)))
        } else {
            filtered.forEach { rows.add(Row.PackRow(it)) }
        }
        homeAdapter.submit(rows)
    }

    private fun scrollToGrid() {
        val position = homeAdapter.firstPackPosition()
        if (position >= 0) homeList.smoothScrollToPosition(position)
    }

    private fun applySearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) {
            searchAdapter.submit(emptyList())
            searchStatus.text = getString(R.string.search_idle)
            searchStatus.visibility = View.VISIBLE
            return
        }
        val results = packs.filter {
            it.name.contains(q, true) || it.description.contains(q, true) || it.categoryName.contains(q, true)
        }
        searchAdapter.submit(results)
        searchStatus.visibility = if (results.isEmpty()) View.VISIBLE else View.GONE
        searchStatus.text = getString(R.string.search_empty)
    }

    private fun ensureDetail(id: String) {
        if (detailImages.containsKey(id) || !detailInFlight.add(id)) return
        if (packs.size > 40) return
        scope.launch {
            try {
                val detail = Api.detail(id)
                detailImages[id] = detail.stickers.map { Api.imageUrl(it.key) }
            } catch (e: Exception) {
                // keep the tray image
            } finally {
                detailInFlight.remove(id)
                if (detailImages.containsKey(id)) homeAdapter.notifyDataSetChanged()
            }
        }
    }

    private fun openPack(pack: PackSummary) {
        val intent = Intent(this, PackActivity::class.java)
        intent.putExtra(PackActivity.EXTRA_ID, pack.slug)
        intent.putExtra(PackActivity.EXTRA_NAME, pack.name)
        startActivity(intent)
    }

    private fun checkUpdate(manual: Boolean) {
        if (!manual && updateChecked) return
        updateChecked = true
        val status = findViewById<TextView>(R.id.update_status)
        val progress = findViewById<ProgressBar>(R.id.update_progress)
        if (manual) {
            status.visibility = View.VISIBLE
            status.text = getString(R.string.about_update_checking)
            progress.visibility = View.VISIBLE
        }
        scope.launch {
            val info: UpdateInfo? = try {
                Updater.check()
            } catch (e: Exception) {
                null
            }
            progress.visibility = View.GONE
            when {
                info != null -> {
                    if (manual) status.visibility = View.GONE
                    showUpdateSheet(info)
                }
                manual -> {
                    status.visibility = View.VISIBLE
                    status.text = getString(R.string.about_update_none)
                }
                else -> status.visibility = View.GONE
            }
        }
    }

    private fun showUpdateSheet(info: UpdateInfo) {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_update)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.window?.setGravity(Gravity.BOTTOM)

        dialog.findViewById<TextView>(R.id.dialog_version).text = "الإصدار ${info.versionName}"
        val notes = dialog.findViewById<TextView>(R.id.dialog_notes)
        if (info.notes.isBlank()) {
            notes.visibility = View.GONE
        } else {
            notes.text = info.notes
        }
        dialog.findViewById<View>(R.id.dialog_later).setOnClickListener { dialog.dismiss() }

        val progress = dialog.findViewById<ProgressBar>(R.id.dialog_progress)
        dialog.findViewById<View>(R.id.dialog_install).setOnClickListener {
            progress.visibility = View.VISIBLE
            scope.launch {
                try {
                    val file = Updater.download(this@MainActivity, info) { p ->
                        progress.progress = p
                    }
                    if (Updater.canInstall(this@MainActivity)) {
                        dialog.dismiss()
                        Updater.install(this@MainActivity, file)
                    } else {
                        pendingUpdate = file
                        toast(getString(R.string.about_update_perm))
                        dialog.dismiss()
                        Updater.openInstallPermission(this@MainActivity)
                    }
                } catch (e: Exception) {
                    progress.visibility = View.GONE
                    toast(getString(R.string.about_update_fail_dl))
                }
            }
        }
        dialog.show()
    }
}
