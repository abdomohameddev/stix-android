package dev.codixa.stix.ui

import android.view.View
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/**
 * Motion taken from Edupro's own source (ui/auth/AuthScreen.kt and
 * ui/splash/AnimatedSplashScreen.kt): the splash crossfade uses
 * spring(dampingRatio = 0.80f, stiffness = StiffnessMediumLow) with scaleIn(0.96f),
 * and the auth card enters with slideInVertically(
 * spring(dampingRatio = 0.74f, stiffness = StiffnessLow), initialOffsetY = 56).
 * Compose's stiffness constants map to the same physics values used here.
 */
object Motion {

    const val STIFFNESS_MEDIUM_LOW = 400f
    const val STIFFNESS_LOW = 200f
    const val CARD_DAMPING = 0.74f
    const val SPLASH_DAMPING = 0.80f
    const val SPLASH_SCALE_FROM = 0.96f
    const val CARD_RISE_DP = 56f
    const val SPLASH_HOLD_MS = 250L

    fun springTo(
        view: View,
        property: androidx.dynamicanimation.animation.FloatPropertyCompat<View>,
        target: Float,
        stiffness: Float,
        damping: Float
    ): SpringAnimation {
        val animation = SpringAnimation(view, property, target)
        animation.spring.stiffness = stiffness
        animation.spring.dampingRatio = damping
        animation.start()
        return animation
    }

    /** The auth card's entrance: it rises from 56dp below while fading in. */
    fun enterCard(view: View, density: Float) {
        view.alpha = 0f
        view.translationY = CARD_RISE_DP * density
        view.animate().alpha(1f).setDuration(220).start()
        springTo(view, SpringAnimation.TRANSLATION_Y, 0f, STIFFNESS_LOW, CARD_DAMPING)
    }

    /** The splash's arrival: a 0.96 scale spring into place with the same fade. */
    fun enterSplash(view: View) {
        view.alpha = 0f
        view.scaleX = SPLASH_SCALE_FROM
        view.scaleY = SPLASH_SCALE_FROM
        view.animate().alpha(1f).setDuration(200).start()
        springTo(view, SpringAnimation.SCALE_X, 1f, STIFFNESS_MEDIUM_LOW, SPLASH_DAMPING)
        springTo(view, SpringAnimation.SCALE_Y, 1f, STIFFNESS_MEDIUM_LOW, SPLASH_DAMPING)
    }

    /** Tab changes cross-fade instead of cutting. */
    fun crossFade(view: View) {
        view.alpha = 0.4f
        view.animate().alpha(1f).setDuration(180).start()
    }
}
