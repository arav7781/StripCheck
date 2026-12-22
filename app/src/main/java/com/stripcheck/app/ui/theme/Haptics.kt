package com.stripcheck.app.ui.theme

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.staticCompositionLocalOf

/** Short vibrations. Android leaves them out by itself when the phone's touch feedback is off. */
class Haptics(private val view: View?, private val enabled: Boolean) {
    /** Tab switch, segmented control. */
    fun tick() = play(HapticFeedbackConstants.CLOCK_TICK)

    /** Send, chips. */
    fun click() = play(HapticFeedbackConstants.CONTEXT_CLICK, HapticFeedbackConstants.KEYBOARD_TAP)

    /** The camera read a code or a batch. */
    fun confirm() = play(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)

    /** A failed batch is on screen. */
    fun reject() = play(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)

    fun longPress() = play(HapticFeedbackConstants.LONG_PRESS)

    private fun play(constant: Int, fallback: Int? = null) {
        if (!enabled || view == null) return
        if (!view.performHapticFeedback(constant) && fallback != null) view.performHapticFeedback(fallback)
    }
}

val LocalHaptics = staticCompositionLocalOf { Haptics(null, false) }
