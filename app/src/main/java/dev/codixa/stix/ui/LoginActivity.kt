package dev.codixa.stix.ui

import android.animation.ObjectAnimator
import android.content.ActivityNotFoundException
import android.net.Uri
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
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
        val title = findViewById<TextView>(R.id.title)
        val tagline = findViewById<TextView>(R.id.tagline)
        val google = findViewById<View>(R.id.btn_google)
        val skip = findViewById<View>(R.id.btn_skip)
        val note = findViewById<TextView>(R.id.login_note)

        listOf(title, tagline, google, skip, note).forEach {
            it.alpha = 0f
            it.translationY = 26f
        }
        logo.alpha = 0f
        logo.scaleX = 0.72f
        logo.scaleY = 0.72f
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(560).setInterpolator(DecelerateInterpolator()).start()

        fun enter(view: View, delay: Long) {
            view.animate().alpha(1f).translationY(0f)
                .setStartDelay(delay).setDuration(460)
                .setInterpolator(DecelerateInterpolator()).start()
        }
        enter(title, 130)
        enter(tagline, 230)
        enter(google, 360)
        enter(skip, 450)
        enter(note, 560)

        ObjectAnimator.ofFloat(logo, "translationY", 0f, -9f).apply {
            duration = 2400
            repeatMode = ObjectAnimator.REVERSE
            repeatCount = ObjectAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        val pager = findViewById<ViewPager2>(R.id.onboarding)
        val slides = listOf(
            "استيكرات مصرية" to "باكات من ناس زيك، جاهزة تتضاف لواتساب.",
            "إضافة بضغطة" to "اختار الباك، التطبيق ينزّله وواتساب يسألك تأكيد.",
            "احفظ اللي يعجبك" to "سجّل دخول عشان محفوظاتك تفضل معاك على أي جهاز."
        )
        pager.adapter = OnboardingAdapter(slides)
        val dots = findViewById<LinearLayout>(R.id.dots)
        fun paintDots(active: Int) {
            dots.removeAllViews()
            repeat(slides.size) { i ->
                val dot = View(this)
                val lp = LinearLayout.LayoutParams(dp(8), dp(8))
                lp.marginEnd = dp(6)
                dot.layoutParams = lp
                dot.setBackgroundResource(if (i == active) R.drawable.bg_dot_on else R.drawable.bg_dot_off)
                dot.alpha = if (i == active) 1f else 0.8f
                dots.addView(dot)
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
