package com.stripcheck.app

import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.stripcheck.app.ml.PulseSource
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Not a test: a scripted walk for tools/ci/record_demo.sh to film. Everything on screen is the real app and real CDSCO rows. */
annotation class Recording

@Recording
@RunWith(AndroidJUnit4::class)
class DemoVideo {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val phone = UiDevice.getInstance(instrumentation)
    private val device = Device(createEmptyComposeRule()) // only for its set-up helpers
    private val marks = File(device.app.getExternalFilesDir(null), "marks.txt")
    private var start = 0L

    /** Animations run slowed down while filming and the film is sped up again, so they stay smooth on an emulator. */
    private val slow = InstrumentationRegistry.getArguments().getString("slow", "1").toLong()

    private fun rest(ms: Long) = SystemClock.sleep(ms * slow)

    private fun mark(name: String) = marks.appendText("${SystemClock.elapsedRealtime() - start} $name\n")

    private fun find(selector: BySelector): UiObject2 =
        phone.wait(Until.findObject(selector), 20_000) ?: error("Not on screen: $selector")

    private fun text(id: Int) = By.textContains(device.text(id))

    private fun type(text: String) {
        for (letter in text) {
            device.shell("input text ${if (letter == ' ') "%s" else letter}")
            rest(60)
        }
    }

    private fun search(batch: String) {
        find(By.desc(device.text(R.string.search_label))).click()
        rest(400)
        type(batch)
        rest(900)
        phone.pressEnter()
        find(By.desc(device.text(R.string.read_aloud)))
    }

    private fun backToSearch() {
        find(By.desc(device.text(R.string.back))).click()
        rest(500)
        find(By.desc(device.text(R.string.clear_search))).click()
        rest(300)
    }

    private fun open() =
        device.app.startActivity(Intent(device.app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))

    private fun startFilming() {
        find(text(R.string.scan_strip))
        rest(1500)
        marks.delete()
        start = SystemClock.elapsedRealtime()
        File(marks.parentFile, "ready").writeText("1") // the script starts filming now
        SystemClock.sleep(3000)
    }

    private fun tab(id: Int) = find(By.text(device.text(id))).click()

    @Test
    fun film() {
        device.prepare()
        kotlinx.coroutines.runBlocking { device.container.updates.startDemo() }
        open()
        startFilming()

        mark("home")
        rest(1500)
        search("56002197")
        mark("failed")
        rest(2200)
        phone.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 0.8f, 1200)
        rest(2200)
        backToSearch()

        search("0T-252343")
        mark("possible")
        rest(3000)
        backToSearch()

        mark("family")
        tab(R.string.tab_family)
        rest(2400)
        mark("alerts")
        tab(R.string.tab_alerts)
        rest(1600)
        mark("load")
        find(text(R.string.load_new_alert)).click()
        val warning = By.pkg("com.android.systemui").textContains("I-Sartan")
        find(warning)
        mark("warning")
        rest(2200)
        phone.openNotification() // the banner may have slid away by now
        find(warning).click()
        find(text(R.string.state_failed))
        mark("warned")
        rest(2600)

        mark("hindi")
        device.language("hi")
        rest(3000)
        mark("end")
        rest(500)
    }

    /** "Say it back" with the real agents. An emulator hears nothing, so the words are put in as the server wrote them down from a voice. */
    @Test
    fun sayItBack() {
        AppContainer.agentsUrl = BuildConfig.AGENTS_URL
        device.prepare(agents = true)
        open()
        startFilming()

        picture("home")
        rest(1200)
        find(text(R.string.say_title)).click()
        find(text(R.string.say_heading))
        rest(500)
        picture("page")
        fill(1, "Nifedipine Prolonged-release Tablets IP 30 mg")
        picture("strip")
        find(By.desc(device.text(R.string.say_start))).click()
        repeat(4) { rest(400); picture("mic-$it") }
        // The emulator hears nothing, so the words are put in on a fresh page.
        phone.pressBack()
        find(text(R.string.say_title)).click()
        find(text(R.string.say_heading))
        rest(500)
        fill(1, "Nifedipine Prolonged-release Tablets IP 30 mg")
        fill(0, "मैं BP की गोली आधी तोड़ कर लेती हूँ.")
        picture("heard")
        find(text(R.string.say_compare)).click()
        repeat(5) { picture("asked-$it"); SystemClock.sleep(150) }
        find(text(R.string.clash_title))
        rest(700)
        picture("clash")
        phone.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 1f, 1200)
        rest(700)
        picture("agents")
        mark("end")
    }

    /**
     * A failed batch without any network, then "Say it back" with the real agents, the pulse and the page for the pharmacist.
     * The finger on the camera is made up: an emulator has none. Its pulse is 74.
     */
    @Test
    fun page() {
        AppContainer.agentsUrl = BuildConfig.AGENTS_URL
        val finger = SteadyFinger(74.0)
        AppContainer.pulseSource = { finger }
        device.prepare(agents = true)
        flightMode(true)
        open()
        startFilming()

        picture("home")
        find(By.desc(device.text(R.string.search_label))).click()
        rest(500)
        "56002197".forEachIndexed { i, letter ->
            type(letter.toString())
            rest(500)
            picture("type-${i + 1}")
        }
        phone.pressEnter()
        find(By.desc(device.text(R.string.read_aloud)))
        rest(700)
        picture("failed")
        flightMode(false)

        // The same strip: "Gastro-resistant" is part of its name on the list.
        for (i in 1..8) {
            if (phone.hasObject(text(R.string.say_title))) break
            phone.findObject(By.scrollable(true)).scroll(Direction.DOWN, 0.4f, 1200)
        }
        phone.findObject(By.scrollable(true)).scroll(Direction.DOWN, 0.2f, 1200) // out from under the buttons
        find(text(R.string.say_title)).click()
        find(text(R.string.say_heading))
        rest(500)
        picture("say")
        fill(0, "I break it in half. Every night.")
        picture("said")
        find(text(R.string.say_compare)).click()
        repeat(6) { picture("agents-$it"); SystemClock.sleep(120) }
        find(text(R.string.clash_title))
        rest(700)
        picture("clash")
        phone.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 1f, 1200)
        rest(700)
        picture("clash-end")

        find(text(R.string.note_make)).click()
        find(text(R.string.show_doctor_title))
        rest(700)
        picture("page-1")
        find(text(R.string.pulse_add)).click()
        find(text(R.string.pulse_heading))
        repeat(12) { frame("how", it); SystemClock.sleep(150) }
        find(text(R.string.pulse_start)).click()
        rest(500)
        frame("pulse", 0)
        // Two pictures of the camera for each frame of the film, so the wave moves as fast as it really does.
        finger.skipTo(3.0)
        for (i in 1..400) {
            if (i == 60) finger.skipTo(17.0)
            if (i == 190) finger.skipTo(29.0)
            finger.give(2)
            instrumentation.waitForIdleSync()
            frame("pulse", i)
            if (finger.stopped) break
        }
        rest(700)
        picture("pulse-found")
        find(text(R.string.pulse_keep)).click()
        rest(900)
        picture("page-2")
        device.shell("wm size 1080x3400") // the whole page at once
        SystemClock.sleep(5000)
        find(text(R.string.note_questions))
        picture("page-long")
        device.shell("wm size reset")
        mark("end")
    }

    private fun flightMode(on: Boolean) {
        device.shell("cmd connectivity airplane-mode ${if (on) "enable" else "disable"}")
        device.shell("am broadcast -a com.android.systemui.demo -e command network -e airplane ${if (on) "show" else "hide"} -e wifi ${if (on) "hide" else "show"} -e level 4")
        if (on) return SystemClock.sleep(2000)
        val network = device.app.getSystemService(ConnectivityManager::class.java)
        repeat(60) {
            if (network.getNetworkCapabilities(network.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) return
            SystemClock.sleep(500)
        }
    }

    /** A made-up fingertip that gives its pictures only when it is asked to. */
    private inner class SteadyFinger(private val perMinute: Double) : PulseSource {
        private var receive: ((Double, Double, Double, Double) -> Unit)? = null
        private val random = Random(5)
        private var n = 0
        val stopped get() = receive == null && n > 0

        override fun start(onPicture: (t: Double, r: Double, g: Double, b: Double) -> Unit, onFail: () -> Unit) {
            receive = onPicture
            n = 0
        }

        override fun stop() {
            receive = null
        }

        fun give(pictures: Int) = instrumentation.runOnMainSync {
            repeat(pictures) { (n++ / 48.0).let { t -> receive?.invoke(t, red(t), 40.0, 30.0) } }
        }

        fun skipTo(second: Double) = give((second * 48).toInt() - n)

        /** With each beat a quick change and a slow way back, and the small second wave when the valve of the heart closes. */
        private fun red(t: Double): Double {
            val gap = 60 / perMinute
            val since = (t % gap) / 0.12
            val second = ((t % gap - 0.3) / 0.1).coerceAtLeast(0.0)
            return 200 - 3 * since * exp(1 - since) - 0.7 * second * exp(1 - second) + sin(2 * PI * 0.05 * t) + 0.12 * random.nextDouble()
        }
    }

    /** One frame of a moving part. */
    private fun frame(name: String, i: Int) {
        val image = instrumentation.uiAutomation.takeScreenshot() ?: return
        File(marks.parentFile, "%s-%03d.jpg".format(name, i)).outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    }

    /** The label has the same words as the field, so the fields are found by what they are. */
    private fun fill(field: Int, words: String) {
        find(By.clazz("android.widget.EditText"))
        phone.findObjects(By.clazz("android.widget.EditText"))[field].text = words
        find(By.textContains(words))
        rest(500)
    }

    /** A sharp picture of this moment, next to the film. */
    private fun picture(name: String) {
        mark(name)
        phone.takeScreenshot(File(marks.parentFile, "$name.png"))
    }
}
