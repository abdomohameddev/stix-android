package dev.codixa.stix.ui

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import dev.codixa.stix.BuildConfig
import dev.codixa.stix.R
import dev.codixa.stix.net.Api
import dev.codixa.stix.net.Category
import dev.codixa.stix.net.Favorites
import dev.codixa.stix.net.PackSummary
import dev.codixa.stix.net.Session
import dev.codixa.stix.net.Stats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var homeList: RecyclerView
    private lateinit var homeAdapter: HomeAdapter
    private lateinit var exploreView: View
    private lateinit var searchView: View
    private lateinit var favoritesView: View
    private lateinit var accountView: View
    private lateinit var exploreAdapter: PackListAdapter
    private lateinit var searchAdapter: PackListAdapter
    private lateinit var favAdapter: PackListAdapter
    private lateinit var myPacksAdapter: MyPackAdapter
    private lateinit var searchInput: EditText
    private lateinit var searchStatus: TextView
    private lateinit var favStatus: TextView
    private lateinit var sortRow: LinearLayout
    private lateinit var categoryGrid: LinearLayout

    private var packs: List<PackSummary> = emptyList()
    private var trending: List<PackSummary> = emptyList()
    private var categories: List<Category> = emptyList()
    private var stats: Stats? = null
    private var loading = false
    private var loadError: String? = null
    private var loadAttempt = 0
    private var sort = "new"
    private var categoryFilter: String? = null
    private var currentTab = 0
    private var searchJob: Job? = null

    private val detailImages = mutableMapOf<String, List<String>>()
    private val detailInFlight = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session.isSignedIn(this) && !Session.skippedLogin(this)) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        setContentView(R.layout.activity_main)

        homeList = findViewById(R.id.home_list)
        exploreView = findViewById(R.id.explore_view)
        searchView = findViewById(R.id.search_view)
        favoritesView = findViewById(R.id.favorites_view)
        accountView = findViewById(R.id.account_view)
        searchInput = findViewById(R.id.search_input)
        searchStatus = findViewById(R.id.search_status)
        favStatus = findViewById(R.id.fav_status)
        sortRow = findViewById(R.id.sort_row)
        categoryGrid = findViewById(R.id.category_grid)

        homeAdapter = HomeAdapter(
            imagesFor = { key -> detailImages[key] },
            requestDetail = { key -> ensureDetail(key) },
            onPack = { openPack(it) },
            onCategory = { slug -> categoryFilter = slug; rebuild() },
            onCta = { scrollToGrid() },
            onRetry = { loadAttempt = 0; load(force = true) },
            onLongPress = { toggleFavorite(it) },
            onQuick = { index ->
                when (index) {
                    0 -> selectTab(1)
                    1 -> selectTab(2)
                    2 -> selectTab(3)
                    else -> selectTab(4)
                }
            },
            onHeroAction = { selectTab(1) }
        )
        val lm = GridLayoutManager(this, 2)
        lm.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int = if (homeAdapter.isFullSpan(position)) 2 else 1
        }
        homeList.layoutManager = lm
        homeList.adapter = homeAdapter

        exploreAdapter = PackListAdapter({ key -> detailImages[key] }, { openPack(it) }, { toggleFavorite(it) })
        val exploreList = findViewById<RecyclerView>(R.id.explore_list)
        exploreList.layoutManager = GridLayoutManager(this, 2)
        exploreList.adapter = exploreAdapter

        searchAdapter = PackListAdapter({ key -> detailImages[key] }, { openPack(it) }, { toggleFavorite(it) })
        val searchList = findViewById<RecyclerView>(R.id.search_list)
        searchList.layoutManager = GridLayoutManager(this, 2)
        searchList.adapter = searchAdapter

        favAdapter = PackListAdapter({ key -> detailImages[key] }, { openPack(it) }, { toggleFavorite(it) })
        val favList = findViewById<RecyclerView>(R.id.favorites_list)
        favList.layoutManager = GridLayoutManager(this, 2)
        favList.adapter = favAdapter

        myPacksAdapter = MyPackAdapter { openPack(it) }
        val myPacks = findViewById<RecyclerView>(R.id.my_packs_list)
        myPacks.layoutManager = GridLayoutManager(this, 1)
        myPacks.adapter = myPacksAdapter

        findViewById<SwipeRefreshLayout>(R.id.swipe_home).setOnRefreshListener {
            detailImages.clear()
            load(force = true)
        }
        findViewById<View>(R.id.btn_refresh).setOnClickListener {
            detailImages.clear()
            load(force = true)
            if (currentTab == 1) loadExplore()
            if (currentTab == 3) refreshFavorites()
            if (currentTab == 4) refreshAccount()
        }

        findViewById<View>(R.id.top_saved).setOnClickListener { selectTab(3) }
        findViewById<View>(R.id.top_search).setOnClickListener { selectTab(2) }
        findViewById<View>(R.id.top_categories).setOnClickListener { selectTab(1) }
        findViewById<View>(R.id.top_avatar).setOnClickListener { selectTab(4) }

        findViewById<View>(R.id.nav_home).setOnClickListener { selectTab(0) }
        findViewById<View>(R.id.nav_explore).setOnClickListener { selectTab(1) }
        findViewById<View>(R.id.nav_search).setOnClickListener { selectTab(2) }
        findViewById<View>(R.id.nav_fav).setOnClickListener { selectTab(3) }
        findViewById<View>(R.id.nav_account).setOnClickListener { selectTab(4) }

        findViewById<TextView>(R.id.version_value).text = "الإصدار ${BuildConfig.VERSION_NAME}"
        val avatar = findViewById<TextView>(R.id.top_avatar)
        avatar.text = (Session.profile(this)?.name?.trim()?.take(1)).orEmpty().ifEmpty { "؟" }
        val site = findViewById<TextView>(R.id.site_link)
        site.text = "stix.codixa-labs.workers.dev"
        site.setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Api.BASE))) }

        findViewById<View>(R.id.btn_sign_in).setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
        }
        findViewById<View>(R.id.btn_sign_out).setOnClickListener {
            Session.signOut(this)
            Session.setSkippedLogin(this, true)
            refreshAccount()
            refreshFavorites()
            toast(getString(R.string.account_signed_out))
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = onQueryChanged(s?.toString().orEmpty())
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })

        buildSortChips()
        selectTab(0)
        load(force = false)
    }

    override fun onResume() {
        super.onResume()
        if (currentTab == 4) refreshAccount()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    // ---------- tabs ----------

    private fun selectTab(index: Int) {
        currentTab = index
        homeList.visibility = if (index == 0) View.VISIBLE else View.GONE
        exploreView.visibility = if (index == 1) View.VISIBLE else View.GONE
        searchView.visibility = if (index == 2) View.VISIBLE else View.GONE
        favoritesView.visibility = if (index == 3) View.VISIBLE else View.GONE
        accountView.visibility = if (index == 4) View.VISIBLE else View.GONE

        styleNav("home", index == 0)
        styleNav("explore", index == 1)
        styleNav("search", index == 2)
        styleNav("fav", index == 3)
        styleNav("account", index == 4)

        val shown = when (index) {
            0 -> homeList
            1 -> exploreView
            2 -> searchView
            3 -> favoritesView
            else -> accountView
        }
        Motion.crossFade(shown)

        when (index) {
            1 -> loadExplore()
            2 -> searchInput.requestFocus()
            3 -> refreshFavorites()
            4 -> refreshAccount()
        }
        if (index != 2) searchInput.hideKeyboard()
    }

    private fun styleNav(key: String, active: Boolean) {
        val item = findViewById<LinearLayout>(resources.getIdentifier("nav_$key", "id", packageName))
        val icon = findViewById<ImageView>(resources.getIdentifier("nav_${key}_icon", "id", packageName))
        val label = findViewById<TextView>(resources.getIdentifier("nav_${key}_label", "id", packageName))
        item.setBackgroundResource(if (active) R.drawable.bg_nav_active else android.R.color.transparent)
        val color = getColor(if (active) R.color.ink0 else R.color.text3)
        icon.imageTintList = ColorStateList.valueOf(color)
        label.setTextColor(color)
        label.visibility = if (active) View.VISIBLE else View.GONE
        label.typeface = androidx.core.content.res.ResourcesCompat.getFont(
            this, if (active) R.font.plex_semibold else R.font.plex_medium
        )
    }

    // ---------- home ----------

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
            findViewById<SwipeRefreshLayout>(R.id.swipe_home).isRefreshing = false
            if (currentTab == 1) loadExplore()
        }
    }

    private fun rebuild() {
        val rows = mutableListOf<Row>()
        val firstName = Session.profile(this)?.name?.trim()?.split(" ")?.firstOrNull()
            ?.takeIf { it.isNotBlank() } ?: getString(R.string.account_guest)
        val packsCount = stats?.packs ?: packs.size
        val stickersCount = stats?.stickers ?: packs.sumOf { it.stickerCount }
        rows.add(
            Row.Greeting(
                getString(R.string.greeting_hello, firstName),
                getString(R.string.greeting_sub, packsCount, stickersCount)
            )
        )
        rows.add(Row.Hero)
        rows.add(Row.Quick)
        homeAdapter.stats = stats
        homeAdapter.savedCount = Favorites.items(this).size
        homeAdapter.categories = categories
        homeAdapter.selectedCategory = categoryFilter

        if (packs.isEmpty()) {
            if (loading && loadError == null) {
                rows.add(Row.Skeleton)
            } else {
                val message = loadError ?: getString(R.string.err_load)
                rows.add(Row.Message(message, action = loadError != null))
            }
            homeAdapter.submit(rows)
            return
        }

        rows.add(Row.Chips)
        val filtered = packs.filter { categoryFilter == null || it.categorySlug == categoryFilter }
        rows.add(Row.PanelHeader(getString(R.string.section_all), "${filtered.size} باك"))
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

    // ---------- explore ----------

    private fun buildSortChips() {
        sortRow.removeAllViews()
        val options = listOf(
            "new" to getString(R.string.sort_new),
            "downloads" to getString(R.string.sort_downloads),
            "trending" to getString(R.string.sort_trending)
        )
        options.forEach { (key, label) ->
            val chip = TextView(this)
            chip.text = label
            chip.textSize = 12.5f
            chip.gravity = android.view.Gravity.CENTER
            chip.setPadding(dp(16), 0, dp(16), 0)
            val active = sort == key
            chip.setTextColor(if (active) Color.WHITE else Color.parseColor("#8E8E9A"))
            chip.background = getDrawable(if (active) R.drawable.bg_chip_active else R.drawable.bg_chip)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38))
            lp.marginEnd = dp(8)
            chip.layoutParams = lp
            chip.setOnClickListener {
                sort = key
                buildSortChips()
                loadExplore()
            }
            sortRow.addView(chip)
        }
    }

    private fun categoryEmoji(slug: String): String = when (slug) {
        "animals" -> "🐱"
        "football" -> "⚽"
        "text" -> "💬"
        "funny" -> "😂"
        "love" -> "❤️"
        "anime" -> "🎌"
        "school" -> "🏫"
        "drama" -> "🎭"
        "food" -> "🍔"
        "trend" -> "🔥"
        else -> "✨"
    }

    private fun buildCategoryGrid() {
        categoryGrid.removeAllViews()
        val sorted = categories.sortedByDescending { it.count }
        val active = sorted.filter { it.count > 0 }
        val empty = sorted.filter { it.count == 0 }

        var row: LinearLayout? = null
        active.forEachIndexed { index, cat ->
            if (index % 2 == 0) {
                row = LinearLayout(this)
                row!!.orientation = LinearLayout.HORIZONTAL
                row!!.layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
                categoryGrid.addView(row)
            }
            val tile = TextView(this)
            val selected = categoryFilter == cat.slug
            tile.text = "${categoryEmoji(cat.slug)}  ${cat.name}\n${cat.count} باك"
            tile.textSize = 13f
            tile.setTextColor(getColor(if (selected) R.color.text else R.color.text))
            tile.background = getDrawable(if (selected) R.drawable.bg_chip_active else R.drawable.bg_card)
            tile.setPadding(dp(14), dp(12), dp(14), dp(12))
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            lp.marginEnd = dp(8)
            lp.topMargin = dp(8)
            tile.layoutParams = lp
            tile.setOnClickListener {
                categoryFilter = if (categoryFilter == cat.slug) null else cat.slug
                buildCategoryGrid()
                loadExplore()
                rebuild()
            }
            row!!.addView(tile)
        }

        if (empty.isNotEmpty()) {
            val scroll = HorizontalScrollView(this)
            scroll.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            scroll.isHorizontalScrollBarEnabled = false
            val strip = LinearLayout(this)
            strip.orientation = LinearLayout.HORIZONTAL
            strip.setPadding(0, dp(10), 0, 0)
            empty.forEach { cat ->
                val chip = TextView(this)
                chip.text = "${categoryEmoji(cat.slug)} ${cat.name}"
                chip.textSize = 11.5f
                chip.alpha = 0.55f
                chip.gravity = android.view.Gravity.CENTER
                chip.setTextColor(getColor(R.color.text2))
                chip.background = getDrawable(R.drawable.bg_chip)
                chip.setPadding(dp(12), dp(7), dp(12), dp(7))
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.marginEnd = dp(8)
                chip.layoutParams = lp
                chip.setOnClickListener {
                    categoryFilter = if (categoryFilter == cat.slug) null else cat.slug
                    buildCategoryGrid()
                    loadExplore()
                    rebuild()
                }
                strip.addView(chip)
            }
            scroll.addView(strip)
            categoryGrid.addView(scroll)
        }
    }

    private fun loadExplore() {
        buildCategoryGrid()
        scope.launch {
            val list = try {
                Api.packs(limit = 100, sort = sort, category = categoryFilter)
            } catch (e: Exception) {
                emptyList()
            }
            exploreAdapter.submit(list)
            list.take(24).forEach { ensureDetail(it.slug) }
        }
    }

    // ---------- search ----------

    private fun onQueryChanged(text: String) {
        searchJob?.cancel()
        val query = text.trim()
        if (query.isEmpty()) {
            searchAdapter.submit(emptyList())
            searchStatus.visibility = View.VISIBLE
            searchStatus.text = getString(R.string.search_idle)
            return
        }
        searchStatus.visibility = View.VISIBLE
        searchStatus.text = getString(R.string.search_searching)
        searchJob = scope.launch {
            delay(350)
            val results = try {
                Api.search(query)
            } catch (e: Exception) {
                null
            }
            if (results == null) {
                searchStatus.text = getString(R.string.err_load)
            } else if (results.isEmpty()) {
                searchAdapter.submit(emptyList())
                searchStatus.text = getString(R.string.search_empty)
            } else {
                searchAdapter.submit(results)
                searchStatus.text = getString(R.string.search_results, results.size)
                results.take(12).forEach { ensureDetail(it.slug) }
            }
        }
    }

    // ---------- favorites ----------

    private fun toggleFavorite(pack: PackSummary) {
        val saved = Favorites.toggle(this, pack)
        toast(getString(if (saved) R.string.saved_toast else R.string.removed_toast))
        val cookie = Session.cookie(this)
        if (cookie != null) {
            scope.launch { Api.setFavorite(cookie, pack.id, saved) }
        }
        refreshFavorites()
        if (currentTab == 4) refreshAccount()
    }

    private fun refreshFavorites() {
        val local = Favorites.items(this)
        renderFavorites(local)
        val cookie = Session.cookie(this) ?: return
        scope.launch {
            val remote = Api.favorites(cookie)
            if (remote.isNotEmpty()) renderFavorites(remote)
        }
    }

    private fun renderFavorites(list: List<PackSummary>) {
        favAdapter.submit(list)
        favStatus.text = if (list.isEmpty()) getString(R.string.fav_empty) else getString(R.string.fav_count, list.size)
        list.take(12).forEach { ensureDetail(it.slug) }
    }

    // ---------- account ----------

    private fun refreshAccount() {
        val profile = Session.profile(this)
        val signedIn = Session.isSignedIn(this)
        val name = profile?.name?.takeIf { it.isNotBlank() } ?: getString(R.string.account_guest)
        findViewById<TextView>(R.id.account_name).text = name
        findViewById<TextView>(R.id.account_username).text =
            profile?.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: getString(R.string.account_guest_hint)
        findViewById<TextView>(R.id.account_email).text = profile?.email.orEmpty()
        findViewById<TextView>(R.id.account_avatar).text = name.trim().take(1).ifEmpty { "؟" }
        findViewById<TextView>(R.id.account_role).text =
            getString(if (signedIn) R.string.account_role_member else R.string.account_role_guest)
        findViewById<View>(R.id.account_hint).visibility = if (signedIn) View.GONE else View.VISIBLE
        (findViewById<View>(R.id.account_hint) as TextView).text = getString(R.string.account_signed_out)
        findViewById<View>(R.id.btn_sign_in).visibility = if (signedIn) View.GONE else View.VISIBLE
        findViewById<View>(R.id.btn_sign_out).visibility = if (signedIn) View.VISIBLE else View.GONE

        buildSettings(Favorites.items(this).size, null)

        val cookie = Session.cookie(this) ?: run {
            myPacksAdapter.submit(emptyList())
            findViewById<View>(R.id.my_packs_empty).visibility = View.VISIBLE
            return
        }

        scope.launch {
            val me = try {
                Api.me(cookie)
            } catch (e: Api.HttpStatusException) {
                if (e.code == 401) {
                    Session.signOut(this@MainActivity)
                    refreshAccount()
                }
                null
            } catch (e: Exception) {
                null
            }
            if (me != null) {
                Session.save(this@MainActivity, cookie, me)
                findViewById<TextView>(R.id.account_name).text = me.name
                findViewById<TextView>(R.id.account_username).text =
                    me.username.takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty()
                findViewById<TextView>(R.id.account_email).text = me.email
                findViewById<TextView>(R.id.account_avatar).text = me.name.trim().take(1).ifEmpty { "؟" }
            }
            val rows = Api.myPackRows(cookie)
            myPacksAdapter.submit(rows.map { MyPackAdapter.Item(it.pack, statusLabel(it.status), it.rejection) })
            findViewById<View>(R.id.my_packs_empty).visibility =
                if (rows.isEmpty()) View.VISIBLE else View.GONE
            buildSettings(Favorites.items(this@MainActivity).size, rows.size)
            rows.take(8).forEach { ensureDetail(it.pack.slug) }
        }
    }

    private fun buildSettings(saved: Int, myPacks: Int?) {
        val container = findViewById<LinearLayout>(R.id.account_settings)
        container.removeAllViews()
        val inflater = android.view.LayoutInflater.from(this)
        fun addRow(emoji: String, label: String, value: String, ring: Int) {
            val row = inflater.inflate(R.layout.item_setting, container, false)
            row.findViewById<TextView>(R.id.setting_icon).apply {
                text = emoji
                setBackgroundResource(ring)
            }
            row.findViewById<TextView>(R.id.setting_label).text = label
            row.findViewById<TextView>(R.id.setting_value).text = value
            container.addView(row)
        }
        addRow("★", getString(R.string.account_saved), saved.toString(), R.drawable.bg_ring_y)
        if (myPacks != null) {
            addRow("◧", getString(R.string.account_my_packs), myPacks.toString(), R.drawable.bg_ring_v)
        }
        addRow("ⓘ", getString(R.string.about_version), BuildConfig.VERSION_NAME, R.drawable.bg_ring_b)
        val siteRow = inflater.inflate(R.layout.item_setting, container, false)
        siteRow.findViewById<TextView>(R.id.setting_icon).apply {
            text = "◎"
            setBackgroundResource(R.drawable.bg_ring_g)
        }
        siteRow.findViewById<TextView>(R.id.setting_label).text = getString(R.string.about_source)
        siteRow.findViewById<TextView>(R.id.setting_value).text = "stix.codixa-labs.workers.dev"
        siteRow.setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Api.BASE))) }
        container.addView(siteRow)
    }

    private fun statusLabel(status: String): String = when (status) {
        "approved" -> "مقبول"
        "pending" -> "تحت المراجعة"
        "rejected" -> "مرفوض"
        "draft" -> "مسودة"
        "hidden" -> "مخفي"
        "removed" -> "متشال"
        else -> status
    }

    private fun statView(value: String, label: String): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val v = TextView(this)
        v.text = value
        v.setTextColor(getColor(R.color.text))
        v.textSize = 22f
        v.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this, R.font.plex_bold))
        col.addView(v)
        val l = TextView(this)
        l.text = label
        l.setTextColor(getColor(R.color.text2))
        l.textSize = 11.5f
        col.addView(l)
        return col
    }

    // ---------- shared ----------

    private fun ensureDetail(key: String) {
        if (detailImages.containsKey(key) || !detailInFlight.add(key)) return
        scope.launch {
            try {
                val detail = Api.detail(key)
                detailImages[key] = detail.stickers.map { Api.imageUrl(it.key) }
            } catch (e: Exception) {
                // keep the tray image
            } finally {
                detailInFlight.remove(key)
                if (detailImages.containsKey(key)) homeAdapter.notifyDataSetChanged()
            }
        }
    }

    private fun openPack(pack: PackSummary, shared: View? = null) {
        val intent = Intent(this, PackActivity::class.java)
        intent.putExtra(PackActivity.EXTRA_ID, pack.slug)
        intent.putExtra(PackActivity.EXTRA_NAME, pack.name)
        if (shared != null && shared.transitionName != null) {
            intent.putExtra(PackActivity.EXTRA_TRANSITION, shared.transitionName)
            val options = android.app.ActivityOptions
                .makeSceneTransitionAnimation(this, shared, shared.transitionName)
            startActivity(intent, options.toBundle())
        } else {
            startActivity(intent)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
