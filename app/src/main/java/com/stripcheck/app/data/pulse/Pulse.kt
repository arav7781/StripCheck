package com.stripcheck.app.data.pulse

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Heartbeats a minute, as a fingertip on the camera shows them. An estimate for a pharmacist or doctor to look at, never a medical
 * test. [wave] is a few seconds of it for drawing, from -1 to 1. [at] is when it was taken.
 */
data class Pulse(val perMinute: Int, val wave: List<Float>, val at: Long = 0)

/**
 * Finds the pulse in how red a fingertip looks from picture to picture: with each heartbeat more blood is in the finger, and a little
 * less of the flash's light gets through. The mathematics comes from Healix, an app by the same author. Works without internet.
 */
object PulseFinder {
    private const val RATE = 30.0
    private const val LOW = 0.7 // 42 beats a minute
    private const val HIGH = 3.5 // 210 beats a minute
    private const val STEP = 1.0 / 120

    /** Is the finger on the camera and in the light of the flash? Then the picture is red, with little green and blue. */
    fun covered(r: Double, g: Double, b: Double) = r > 90 && r > 1.8 * g && r > 1.8 * b

    /**
     * [times] in seconds, and how red each picture was. Null unless two ways of counting agree on a steady beat. In simulations,
     * looser limits found a pulse where there was none, and on this page a wrong number is worse than no number.
     */
    fun find(times: DoubleArray, reds: DoubleArray): Pulse? {
        val even = evenly(times, reds)
        if (even.size < RATE * 10) return null
        // More blood lets less light through. Turned around, each beat is a peak.
        val wave = band(DoubleArray(even.size) { -even[it] })
        val (hz, share) = rhythm(wave)
        val gaps = peaks(wave, (RATE / hz * 0.6).toInt().coerceAtLeast(5)).zipWithNext { a, b -> (b - a) / RATE }
        if (gaps.isEmpty()) return null
        val gap = median(gaps)
        val steady = gaps.count { abs(it - gap) < 0.25 * gap }
        val counted = 60 / gap
        val rhythm = 60 * hz
        if (share < 0.3 || abs(counted - rhythm) > 0.08 * rhythm || steady < 10 || steady < 0.8 * gaps.size) return null
        val middle = wave.size / 2
        return Pulse(((counted + rhythm) / 2).roundToInt(), scaled(wave.copyOfRange(middle - 90, middle + 90)))
    }

    /** From -1 to 1. */
    fun scaled(x: DoubleArray): List<Float> {
        val top = x.maxOfOrNull { abs(it) }?.takeIf { it > 1e-9 } ?: 1.0
        return x.map { (it / top).toFloat() }
    }

    /** Cameras do not take pictures at exactly even times. */
    private fun evenly(t: DoubleArray, x: DoubleArray): DoubleArray {
        if (t.size < 2) return DoubleArray(0)
        var j = 0
        return DoubleArray(((t.last() - t.first()) * RATE).toInt() + 1) { i ->
            val at = t[0] + i / RATE
            while (j < t.size - 2 && t[j + 1] < at) j++
            val span = t[j + 1] - t[j]
            val part = if (span <= 0) 0.0 else ((at - t[j]) / span).coerceIn(0.0, 1.0)
            x[j] + part * (x[j + 1] - x[j])
        }
    }

    /** Keeps what is as fast as a pulse can be: the light changes slowly, and noise is quick. */
    private fun band(x: DoubleArray): DoubleArray {
        val mean = x.average()
        return bothWays(bothWays(DoubleArray(x.size) { x[it] - mean }, Filter.above(LOW)), Filter.below(HIGH))
    }

    /** Forwards and then backwards, so that no beat is moved in time. The ends are mirrored to give the filter a start. */
    private fun bothWays(x: DoubleArray, filter: Filter): DoubleArray {
        val pad = min((RATE / LOW).toInt(), x.size - 1)
        val longer = DoubleArray(x.size + 2 * pad) { i ->
            when {
                i < pad -> 2 * x.first() - x[pad - i]
                i < pad + x.size -> x[i - pad]
                else -> 2 * x.last() - x[2 * x.size + pad - 2 - i]
            }
        }
        return filter.run(filter.run(longer).reversedArray()).reversedArray().copyOfRange(pad, pad + x.size)
    }

    /** A filter of the second order, from the Audio EQ Cookbook. */
    private class Filter(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        fun run(x: DoubleArray): DoubleArray {
            var x1 = x.first()
            var x2 = x1
            // It starts as if the first value had been there for ever. Otherwise the wave would begin with a jump.
            var y1 = x1 * (b0 + b1 + b2) / (1 + a1 + a2)
            var y2 = y1
            return DoubleArray(x.size) { i ->
                val y = b0 * x[i] + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
                x2 = x1
                x1 = x[i]
                y2 = y1
                y1 = y
                y
            }
        }

        companion object {
            fun below(hz: Double) = make(hz) { c -> Triple((1 - c) / 2, 1 - c, (1 - c) / 2) }
            fun above(hz: Double) = make(hz) { c -> Triple((1 + c) / 2, -(1 + c), (1 + c) / 2) }

            private fun make(hz: Double, top: (Double) -> Triple<Double, Double, Double>): Filter {
                val w = 2 * PI * hz / RATE
                val alpha = sin(w) / (2 * 0.7071)
                val a0 = 1 + alpha
                val (b0, b1, b2) = top(cos(w))
                return Filter(b0 / a0, b1 / a0, b2 / a0, -2 * cos(w) / a0, (1 - alpha) / a0)
            }
        }
    }

    /** The strongest beat, in beats a second, and how much of the whole wave it makes up, from 0 to 1. */
    private fun rhythm(x: DoubleArray): Pair<Double, Double> {
        val soft = DoubleArray(x.size) { x[it] * (0.5 - 0.5 * cos(2 * PI * it / (x.size - 1))) }
        val power = DoubleArray(((HIGH - LOW) / STEP).toInt() + 1) { i ->
            val w = 2 * PI * (LOW + i * STEP) / RATE
            var re = 0.0
            var im = 0.0
            for (k in soft.indices) {
                re += soft[k] * cos(w * k)
                im -= soft[k] * sin(w * k)
            }
            re * re + im * im
        }
        val top = power.indices.maxBy { power[it] }
        val near = (0.1 / STEP).toInt()
        val share = power.slice((top - near).coerceAtLeast(0)..(top + near).coerceAtMost(power.size - 1)).sum() / power.sum().coerceAtLeast(1e-12)
        return LOW + (top + if (top in 1..power.size - 2) between(power[top - 1], power[top], power[top + 1]) else 0.0) * STEP to share
    }

    /** Where the peaks are, at least [apart] pictures from each other. */
    private fun peaks(x: DoubleArray, apart: Int): List<Double> {
        val at = ArrayList<Int>()
        for (i in 1 until x.size - 1) if (x[i] > 0 && x[i] > x[i - 1] && x[i] >= x[i + 1]) {
            if (at.isEmpty() || i - at.last() >= apart) at += i
            else if (x[i] > x[at.last()]) at[at.size - 1] = i
        }
        return at.map { it + between(x[it - 1], x[it], x[it + 1]) }
    }

    /** The top of a curve through three points, as a distance from the middle one. */
    private fun between(a: Double, b: Double, c: Double): Double {
        val bend = a - 2 * b + c
        return if (bend == 0.0) 0.0 else (0.5 * (a - c) / bend).coerceIn(-0.5, 0.5)
    }

    private fun median(x: List<Double>): Double {
        val sorted = x.sorted()
        return (sorted[(x.size - 1) / 2] + sorted[x.size / 2]) / 2
    }
}

/** One measurement, picture by picture. It goes by the camera's clock, never by the phone's. */
class PulseReading {
    enum class Step { COVER, HOLD, READ, FOUND, UNCLEAR }

    /** What to show now. [progress] goes from 0 to 1, and [wave] holds the last seconds, from -1 to 1. */
    data class Look(val step: Step = Step.COVER, val progress: Float = 0f, val wave: List<Float> = emptyList(), val pulse: Pulse? = null) {
        val finished get() = step == Step.FOUND || step == Step.UNCLEAR
    }

    private val times = ArrayList<Double>()
    private val reds = ArrayList<Double>()
    private var look = Look()
    private var first = Double.NaN
    private var since = Double.NaN
    private var last = Double.NaN

    /** [t] in seconds. The other three are the average colour of the picture, from 0 to 255. */
    fun picture(t: Double, r: Double, g: Double, b: Double): Look {
        if (look.finished) return look
        if (first.isNaN()) first = t
        look = when {
            PulseFinder.covered(r, g, b) -> {
                if (since.isNaN()) since = t
                last = t
                read(t, r)
            }
            // A finger may slip for a moment.
            !last.isNaN() && t - last < SLIP -> look
            else -> {
                times.clear()
                reds.clear()
                since = Double.NaN
                last = Double.NaN
                // The flash does not stay on for ever.
                Look(if (t - first > PATIENCE) Step.UNCLEAR else Step.COVER)
            }
        }
        return look
    }

    private fun read(t: Double, r: Double): Look {
        val seconds = t - since - SETTLE
        if (seconds < 0) return Look(Step.HOLD)
        times += t
        reds += r
        if (seconds < LENGTH) return Look(Step.READ, (seconds / LENGTH).toFloat(), recent())
        val pulse = PulseFinder.find(times.toDoubleArray(), reds.toDoubleArray())
        return Look(if (pulse == null) Step.UNCLEAR else Step.FOUND, 1f, recent(), pulse)
    }

    /** The last five seconds without the slow drift, for drawing. Shorter at first, with a flat line before it. */
    private fun recent(): List<Float> {
        val from = (reds.size - SHOWN).coerceAtLeast(0)
        val wave = DoubleArray(reds.size - from) { i ->
            val at = from + i
            val near = (at - DRIFT).coerceAtLeast(0)..(at + DRIFT).coerceAtMost(reds.size - 1)
            near.sumOf { reds[it] } / near.count() - reds[at]
        }
        return List(SHOWN - wave.size) { 0f } + PulseFinder.scaled(wave)
    }

    companion object {
        /** The camera needs a moment to get used to the light. */
        const val SETTLE = 3.0
        const val LENGTH = 30.0
        private const val SLIP = 0.4
        private const val PATIENCE = 75.0
        private const val SHOWN = 150
        private const val DRIFT = 15
    }
}
