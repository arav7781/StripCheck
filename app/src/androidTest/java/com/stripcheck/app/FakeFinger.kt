package com.stripcheck.app

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.stripcheck.app.ml.PulseSource
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * A made-up fingertip for the emulator. It comes to the camera after a moment and has a pulse of [perMinute], or none that can be read when
 * that is null. Its clock runs [speed] times as fast as the real one, so a walk does not have to wait for half a minute.
 */
class FakeFinger(private val perMinute: Double?, private val speed: Double = 8.0) : PulseSource {
    private val main = Handler(Looper.getMainLooper())
    private val random = Random(5)
    private var on = false

    override fun start(onPicture: (t: Double, r: Double, g: Double, b: Double) -> Unit, onFail: () -> Unit) {
        on = true
        val began = SystemClock.uptimeMillis()
        var picture = 0
        fun next() {
            val now = (SystemClock.uptimeMillis() - began) / 1000.0 * speed
            while (on && picture / 30.0 < now) {
                val t = picture++ / 30.0
                if (t < COMES_AFTER * speed) onPicture(t, 120.0, 110.0, 100.0) else onPicture(t, red(t), 40.0, 30.0)
            }
            if (on) main.postDelayed(::next, 30)
        }
        next()
    }

    private fun red(t: Double): Double {
        if (perMinute == null) return 200 + 3 * random.nextDouble()
        val gap = 60 / perMinute
        val since = (t % gap) / 0.12
        // The small second wave of a real pulse, when the valve of the heart closes.
        val second = (((t % gap) - 0.3) / 0.1).coerceAtLeast(0.0)
        return 200 - 3 * since * exp(1 - since) - 0.7 * second * exp(1 - second) + sin(2 * PI * 0.05 * t) + 0.15 * random.nextDouble()
    }

    override fun stop() {
        on = false
        main.removeCallbacksAndMessages(null)
    }

    private companion object {
        /** In real seconds. */
        const val COMES_AFTER = 1.5
    }
}
