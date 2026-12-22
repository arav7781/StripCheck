package com.stripcheck.app.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.staticCompositionLocalOf

/** Every curve and duration in the app. */
object Motion {
    /** The curve iOS uses for pushes and sheets. */
    val ios = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    fun <T> default(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.82f, stiffness = 380f)

    const val PRESSED_SCALE = 0.97f
    const val PRESSED_ALPHA = 0.85f
    fun <T> press(): FiniteAnimationSpec<T> = tween(90)
    fun <T> release(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.7f, stiffness = 600f)

    const val PUSH_MS = 350
    const val PUSH_DIM = 0.08f
    const val TAB_MS = 200
    const val SHEET_MS = 450
    const val SCRIM_MS = 250
    const val SCRIM_ALPHA = 0.30f

    /** Stands in for all movement when the phone's animations are off. */
    const val REDUCED_MS = 150

    const val TITLE_COLLAPSE_DP = 52
    const val TAB_ICON_SCALE = 0.9f

    fun <T> message(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.8f, stiffness = 500f)
    const val MESSAGE_RISE_DP = 8
    const val MESSAGE_SCALE = 0.96f

    // The lens of the logo while an answer is on its way.
    const val LENS_MOVE_MS = 420
    const val LENS_REST_MS = 240L
    const val LENS_HOME_MS = 520

    const val STREAM_BATCH_MS = 33L
    const val STREAM_FADE_MS = 120
    const val CARET_MS = 530
    const val SHIMMER_MS = 1400

    fun <T> badge(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.55f, stiffness = 400f)
    const val BADGE_SCALE = 0.8f
    const val SHAKE_MS = 300
    const val SHAKE_DP = 6

    const val BRACKET_PULSE_MS = 1600
    const val BRACKET_SCALE = 1.04f
    const val BRACKET_SNAP_MS = 200

    // Screen changes. A new screen covers the old one; going back is the reverse.
    fun pushIn(reduced: Boolean): EnterTransition =
        if (reduced) fadeIn(tween(REDUCED_MS)) else slideInHorizontally(tween(PUSH_MS, easing = ios)) { it }

    fun pushOut(reduced: Boolean): ExitTransition =
        if (reduced) hold(REDUCED_MS) else {
            slideOutHorizontally(tween(PUSH_MS, easing = ios)) { -it / 4 } + fadeOut(tween(PUSH_MS, easing = ios), 1f - PUSH_DIM)
        }

    fun popIn(reduced: Boolean): EnterTransition =
        if (reduced) EnterTransition.None else {
            slideInHorizontally(tween(PUSH_MS, easing = ios)) { -it / 4 } + fadeIn(tween(PUSH_MS, easing = ios), 1f - PUSH_DIM)
        }

    fun popOut(reduced: Boolean): ExitTransition =
        if (reduced) fadeOut(tween(REDUCED_MS)) else slideOutHorizontally(tween(PUSH_MS, easing = ios)) { it }

    private fun tabMs(reduced: Boolean) = if (reduced) REDUCED_MS else TAB_MS
    fun tabIn(reduced: Boolean): EnterTransition = fadeIn(tween(tabMs(reduced)))
    fun tabOut(reduced: Boolean): ExitTransition = hold(tabMs(reduced))
    fun tabPopOut(reduced: Boolean): ExitTransition = fadeOut(tween(tabMs(reduced)))

    /** Keeps the old screen fully visible under the new one, so the black backdrop never shows through a crossfade. */
    private fun hold(ms: Int): ExitTransition = fadeOut(snap(ms))
}

/** True when the phone's animations are off. Movement is then replaced by short crossfades. */
val LocalReducedMotion = staticCompositionLocalOf { false }
