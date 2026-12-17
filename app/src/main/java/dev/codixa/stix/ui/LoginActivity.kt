package dev.codixa.stix.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.viewpager2.widget.ViewPager2
import dev.codixa.stix.R
import androidx.browser.customtabs.CustomTabsIntent
import dev.codixa.stix.net.Api
import dev.codixa.stix.net.Session

class LoginActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        val logo = findViewById<ImageView>(R.id.logo)
        val card = findViewById<View>(R.id.login_card)
        val title = findViewById<TextView>(R.id.title)
        val tagline = findViewById<TextView>(R.id.tagline)
        val google = findViewById<View>(R.id.btn_google)
        val skip = findViewById<View>(R.id.btn_skip)
        val note = findViewById<TextView>(R.id.login_note)

        // Edupro's splash -> auth motion: the emblem springs from 0.96 and the card
        // rises 56dp into place after a 250ms hold. Same springs, same order.
        logo.postDelayed({
            Motion.enterSplash(logo)
            Motion.enterCard(card, resources.displayMetrics.density)
            listOf(title, tagline, google, skip, note).forEachIndexed { index, view ->
                view.alpha = 0f
                view.animate().alpha(1f).setStartDelay(120L * index).setDuration(260).start()
            }
        }, Motion.SPLASH_HOLD_MS)

        val pager = findViewById<ViewPager2>(R.id.onboarding)
        val slides = listOf(
            "استيكرات مصرية" to "باكات من ناس زيك، جاهزة تتضاف لواتساب.",
            "إضافة بضغطة" to "اختار الباك، التطبيق ينزّله وواتساب يسألك تأكيد.",
            "احفظ اللي يعجبك" to "سجّل دخول عشان محفوظاتك تفضل معاك على أي جهاز."
        )
        pager.adapter = OnboardingAdapter(slides)
        val dots = listOf(
            findViewById<View>(R.id.dot1),
            findViewById<View>(R.id.dot2),
            findViewById<View>(R.id.dot3)
        )
        fun paintDots(active: Int) {
            // the container already flows right to left, so index order matches page order
            dots.forEachIndexed { index, dot ->
                dot.setBackgroundResource(if (index == active) R.drawable.bg_dot_on else R.drawable.bg_dot_off)
            }
        }
        paintDots(0)
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) = paintDots(position)
        })

        google.setOnClickListener { startGoogleSignIn() }
        skip.setOnClickListener {
            Session.setSkippedLogin(this, true)
            openMain()
        }
    }

    /** Google runs in the user's browser; the platform sends the result to stix://auth. */
    private fun startGoogleSignIn() {
        val url = Uri.parse("${Api.BASE}/api/auth/google?redirect=stix%3A%2F%2Fauth")
        try {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(this, url)
        } catch (e: ActivityNotFoundException) {
            val intent = Intent(Intent.ACTION_VIEW, url)
            try {
                startActivity(intent)
            } catch (e2: ActivityNotFoundException) {
                findViewById<TextView>(R.id.login_note).text = getString(R.string.auth_no_browser)
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
