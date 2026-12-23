package com.stripcheck.app

import com.stripcheck.app.data.pulse.PulseFinder
import com.stripcheck.app.data.pulse.PulseReading
import com.stripcheck.app.data.pulse.PulseReading.Step
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Made-up fingers whose pulse is known. How well it works on a real one can only be found out with a real phone. */
class PulseTest {
    private val random = Random(7)

    /** When a phone's camera takes its pictures: about 30 a second, never quite evenly. */
    private fun times(seconds: Double) =
        generateSequence(0.0) { it + (0.9 + 0.2 * random.nextDouble()) / 30 }.takeWhile { it < seconds }.toList().toDoubleArray()

    /** How red the finger is: with each beat a quick change and a slow way back, and on top of it noise and light that changes slowly. */
    private fun reds(times: DoubleArray, perMinute: Double, noise: Double = 0.3, beat: Double = 3.0): DoubleArray {
        val beats = generateSequence(-1.0) { it + 60 / perMinute + 0.04 * random.nextGaussian() }.takeWhile { it < times.last() }.toList()
        return DoubleArray(times.size) { i ->
            val blood = beats.sumOf { b -> ((times[i] - b) / 0.12).let { if (it > 0 && it < 10) it * exp(1 - it) else 0.0 } }
            200 - beat * blood + 2 * sin(2 * PI * 0.05 * times[i]) + noise * random.nextGaussian()
        }
    }

    @Test
    fun findsThePulse() {
        for (perMinute in listOf(48.0, 62.0, 74.0, 96.0, 130.0)) for (noise in listOf(0.1, 0.3, 1.0)) {
            val times = times(30.0)
            val pulse = PulseFinder.find(times, reds(times, perMinute, noise))
            assertNotNull("$perMinute with noise $noise", pulse)
            assertTrue("$perMinute read as ${pulse!!.perMinute}", abs(pulse.perMinute - perMinute) <= 3)
            assertTrue(pulse.wave.size == 180 && pulse.wave.all { it in -1f..1f })
        }
    }

    @Test
    fun givesNoNumberWithoutAPulse() {
        repeat(60) { round ->
            val times = times(30.0)
            var drift = 0.0
            val moving = if (round % 2 == 0) 0.0 else 0.5 // every second hand does not lie still
            val reds = DoubleArray(times.size) {
                drift += moving * random.nextGaussian()
                200 + drift + random.nextGaussian()
            }
            assertNull("round $round", PulseFinder.find(times, reds))
        }
        val short = times(5.0)
        assertNull(PulseFinder.find(short, reds(short, 70.0)))
        assertNull(PulseFinder.find(DoubleArray(0), DoubleArray(0)))
        val still = times(30.0)
        assertNull(PulseFinder.find(still, DoubleArray(still.size) { 200.0 }))
    }

    @Test
    fun knowsAFinger() {
        assertTrue(PulseFinder.covered(210.0, 40.0, 30.0))
        assertFalse("a room", PulseFinder.covered(120.0, 110.0, 100.0))
        assertFalse("darkness", PulseFinder.covered(30.0, 10.0, 10.0))
    }

    /** Runs a measurement in which the finger lies on the camera whenever [on] says so. */
    private fun measure(seconds: Double, on: (Double) -> Boolean): List<Pair<Double, PulseReading.Look>> {
        val times = times(seconds)
        val reds = reds(times, 74.0)
        val reading = PulseReading()
        return times.indices.map { i -> times[i] to if (on(times[i])) reading.picture(times[i], reds[i], 40.0, 30.0) else reading.picture(times[i], 120.0, 110.0, 100.0) }
    }

    private fun List<Pair<Double, PulseReading.Look>>.steps() = map { it.second.step }.fold(emptyList<Step>()) { all, step -> if (all.lastOrNull() == step) all else all + step }

    @Test
    fun waitsForTheFingerAndReadsForHalfAMinute() {
        val looks = measure(40.0) { it > 2 }
        assertEquals(listOf(Step.COVER, Step.HOLD, Step.READ, Step.FOUND), looks.steps())
        assertEquals(35.0, looks.first { it.second.finished }.first, 0.2)
        assertEquals(74.0, looks.last().second.pulse!!.perMinute.toDouble(), 3.0)
        val middle = looks.first { it.first > 20 }.second
        assertEquals(0.5f, middle.progress, 0.01f)
        assertEquals(150, middle.wave.size)
    }

    @Test
    fun startsAgainWhenTheFingerIsTakenAway() {
        // A finger that slips for a moment does not matter.
        assertEquals(listOf(Step.HOLD, Step.READ, Step.FOUND), measure(40.0) { it < 15 || it > 15.3 }.steps())
        val looks = measure(60.0) { it < 15 || it > 17 }
        assertEquals(listOf(Step.HOLD, Step.READ, Step.COVER, Step.HOLD, Step.READ, Step.FOUND), looks.steps())
        assertEquals(50.0, looks.first { it.second.finished }.first, 0.2)
    }

    @Test
    fun givesUpWhenNoFingerComes() {
        val looks = measure(90.0) { false }
        assertEquals(listOf(Step.COVER, Step.UNCLEAR), looks.steps())
        assertEquals(75.0, looks.first { it.second.finished }.first, 0.2)
    }
}
