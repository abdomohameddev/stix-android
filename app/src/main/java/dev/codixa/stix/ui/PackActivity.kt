package dev.codixa.stix.ui

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import dev.codixa.stix.R
import dev.codixa.stix.net.Api
import dev.codixa.stix.net.Favorites
import dev.codixa.stix.net.PackDetail
import dev.codixa.stix.net.PackSummary
import dev.codixa.stix.net.Session
import dev.codixa.stix.stickers.PackInvalidException
import dev.codixa.stix.stickers.PackStore
import dev.codixa.stix.stickers.StickerContentProvider
import dev.codixa.stix.stickers.WhatsApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class PackActivity : Activity() {

    companion object {
        const val EXTRA_ID = "pack_id"
        const val EXTRA_NAME = "pack_name"
        const val EXTRA_TRANSITION = "transition_name"
        private const val REQ_ADD = 200
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var lookupKey: String
    private var identifier: String? = null
    private lateinit var btnAdd: TextView
    private lateinit var statusBox: View
    private lateinit var statusText: TextView
    private lateinit var statusProgress: ProgressBar
    private var detail: PackDetail? = null
    private var busy = false
    private var current: PackSummary? = null
    private var stickerUrls: List<String> = emptyList()

    private val authority: String by lazy { StickerContentProvider.authorityFor(packageName) }

    override fun onCreate(savedInstanceState: Bundle?) {
        window.requestFeature(android.view.Window.FEATURE_ACTIVITY_TRANSITIONS)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pack)
        window.sharedElementEnterTransition = android.transition.TransitionSet().apply {
            addTransition(android.transition.ChangeBounds())
            addTransition(android.transition.Fade())
            duration = 320
        }
        intent.getStringExtra(EXTRA_TRANSITION)?.let { name ->
            findViewById<View>(R.id.cover).transitionName = name
        }

        lookupKey = intent.getStringExtra(EXTRA_ID).orEmpty()
        val fallbackName = intent.getStringExtra(EXTRA_NAME).orEmpty()

        btnAdd = findViewById(R.id.btn_add)
        statusBox = findViewById(R.id.status_box)
        statusText = findViewById(R.id.status_text)
        statusProgress = findViewById(R.id.status_progress)

        findViewById<TextView>(R.id.pack_title).text = fallbackName
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }

        btnAdd.setOnClickListener { if (!busy) addToWhatsApp() }

        findViewById<View>(R.id.btn_save).setOnClickListener { toggleSave() }
        findViewById<View>(R.id.btn_share).setOnClickListener { sharePack() }
        findViewById<View>(R.id.btn_download).setOnClickListener { downloadWastickers() }

        loadDetail()
    }

    override fun onResume() {
        super.onResume()
        if (detail != null) refreshAddedState()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun loadDetail() {
        if (lookupKey.isEmpty()) {
            showStatus(getString(R.string.err_load))
            return
        }
        btnAdd.isEnabled = false
        scope.launch {
            try {
                val d = Api.detail(lookupKey)
                detail = d
                identifier = d.pack.id
                bind(d)
                btnAdd.isEnabled = true
                refreshAddedState()
            } catch (e: Exception) {
                showStatus(getString(R.string.err_load))
                btnAdd.isEnabled = true
                btnAdd.text = getString(R.string.pack_retry)
            }
        }
    }

    private fun bind(d: PackDetail) {
        val pack = d.pack
        current = pack
        findViewById<TextView>(R.id.pack_title).text = pack.name
        findViewById<TextView>(R.id.pack_cat).text = pack.categoryName
        findViewById<TextView>(R.id.pack_desc).text = pack.description

        val by = findViewById<TextView>(R.id.pack_by)
        by.text = "${getString(R.string.pack_by)} ${pack.creatorName.ifBlank { "STIX" }}"
        findViewById<TextView>(R.id.creator_avatar).text =
            pack.creatorName.trim().take(1).ifEmpty { "S" }

        val metrics = findViewById<LinearLayout>(R.id.metrics)
        metrics.removeAllViews()
        metrics.addView(metric("${pack.stickerCount}", getString(R.string.pack_stickers)))
        metrics.addView(metric("${pack.installs}", getString(R.string.pack_installs)))

        val cover = findViewById<LinearLayout>(R.id.cover)
        cover.removeAllViews()
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        d.stickers.take(4).forEach { s ->
            val frame = AspectFrame(this)
            frame.ratio = 1f
            frame.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            frame.setPadding(dp(4), dp(4), dp(4), dp(4))
            val iv = ImageView(this)
            iv.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
            frame.addView(iv)
            row.addView(frame)
            ImageLoader.load(iv, Api.imageUrl(s.key))
        }
        cover.addView(row)

        stickerUrls = d.stickers.map { Api.imageUrl(it.key) }
        val list = findViewById<RecyclerView>(R.id.sticker_list)
        list.layoutManager = GridLayoutManager(this, 3)
        list.adapter = StickerAdapter(stickerUrls) { position -> openPager(position) }
        refreshSaveState()
    }

    private fun metric(value: String, label: String): View {
        val wrap = LinearLayout(this)
        wrap.orientation = LinearLayout.HORIZONTAL
        wrap.gravity = Gravity.CENTER_VERTICAL
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.marginEnd = dp(18)
        wrap.layoutParams = lp

        val v = TextView(this)
        v.text = value
        v.setTextColor(getColor(R.color.text))
        v.textSize = 15f
        v.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this, R.font.plex_bold))
        wrap.addView(v)

        val l = TextView(this)
        l.text = " $label"
        l.setTextColor(getColor(R.color.text2))
        l.textSize = 12f
        wrap.addView(l)
        return wrap
    }

    private fun toggleSave() {
        val pack = current ?: return
        val saved = Favorites.toggle(this, pack)
        val cookie = Session.cookie(this)
        if (cookie != null) scope.launch { Api.setFavorite(cookie, pack.id, saved) }
        toast(getString(if (saved) R.string.saved_toast else R.string.removed_toast))
        refreshSaveState()
    }

    private fun refreshSaveState() {
        val pack = current ?: return
        val saved = Favorites.isSaved(this, pack.id)
        val button = findViewById<TextView>(R.id.btn_save)
        button.text = getString(if (saved) R.string.pack_saved else R.string.pack_save)
        button.setTextColor(getColor(if (saved) R.color.violet300 else R.color.text))
    }

    private fun sharePack() {
        val pack = current ?: return
        val url = Api.packPageUrl(pack.slug)
        val send = Intent(Intent.ACTION_SEND)
        send.type = "text/plain"
        send.putExtra(Intent.EXTRA_TEXT, getString(R.string.pack_share_text, url))
        startActivity(Intent.createChooser(send, getString(R.string.pack_share)))
    }

    private fun downloadWastickers() {
        val pack = current ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE), 31)
            return
        }
        val request = DownloadManager.Request(Uri.parse(Api.wastickersUrl(pack.id)))
            .setTitle(pack.name)
            .setDescription(getString(R.string.pack_download))
            .setMimeType("application/octet-stream")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "STIX-${pack.slug}.wastickers")
        (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
        toast(getString(R.string.pack_download_started))
    }

    private fun openPager(startIndex: Int) {
        if (stickerUrls.isEmpty()) return
        val dialog = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.setContentView(R.layout.dialog_pager)
        val pager = dialog.findViewById<ViewPager2>(R.id.pager)
        val counter = dialog.findViewById<TextView>(R.id.pager_counter)
        pager.adapter = PagerAdapter(stickerUrls)
        pager.setCurrentItem(startIndex, false)
        counter.text = "${startIndex + 1} / ${stickerUrls.size}"
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                counter.text = "${position + 1} / ${stickerUrls.size}"
            }
        })
        dialog.findViewById<View>(R.id.pager_close).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun refreshAddedState() {
        val id = identifier ?: return
        val installed = WhatsApp.installedPackages(this)
        val added = installed.any { WhatsApp.isWhitelisted(this, it, id, authority) }
        btnAdd.text = getString(if (added) R.string.pack_added else R.string.pack_add_wa)
        btnAdd.isEnabled = !added && !busy
        btnAdd.alpha = if (added) 0.55f else 1f
    }

    private fun addToWhatsApp() {
        val targets = WhatsApp.installedPackages(this)
        if (targets.isEmpty()) {
            showStatus(getString(R.string.err_no_wa))
            return
        }
        busy = true
        btnAdd.isEnabled = false
        statusBox.visibility = View.VISIBLE
        statusText.text = getString(R.string.pack_loading_sub)
        statusProgress.visibility = View.VISIBLE
        statusProgress.isIndeterminate = false
        statusProgress.max = 100
        statusProgress.progress = 0

        scope.launch {
            try {
                val d = detail ?: Api.detail(lookupKey).also { detail = it; identifier = it.pack.id }
                val installedPack = PackStore.install(this@PackActivity, d) { done, total ->
                    runOnUiThread {
                        statusProgress.progress = if (total > 0) (done * 100) / total else 0
                        statusText.text = "${getString(R.string.pack_loading)} $done/$total"
                    }
                }
                statusProgress.visibility = View.GONE
                statusText.text = getString(R.string.wa_opened)
                val intent = WhatsApp.addIntent(targets.first(), installedPack.identifier, installedPack.name, authority)
                startActivityForResult(intent, REQ_ADD)
            } catch (e: PackInvalidException) {
                showProblems(e.problems)
            } catch (e: Exception) {
                statusProgress.visibility = View.GONE
                showStatus(getString(R.string.err_download))
            } finally {
                busy = false
                refreshAddedState()
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_ADD) {
            refreshAddedState()
            val id = identifier
            val added = id != null && WhatsApp.installedPackages(this).any {
                WhatsApp.isWhitelisted(this, it, id, authority)
            }
            if (!added) showStatus(getString(R.string.wa_not_added))
        }
    }

    private fun showProblems(problems: List<String>) {
        statusProgress.visibility = View.GONE
        statusBox.visibility = View.VISIBLE
        val header = getString(R.string.err_rules)
        statusText.text = (listOf(header) + problems).joinToString("\n")
        statusText.setTextColor(getColor(R.color.danger))
    }

    private fun showStatus(message: String) {
        statusBox.visibility = View.VISIBLE
        statusProgress.visibility = View.GONE
        statusText.setTextColor(getColor(R.color.text2))
        statusText.text = message
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
