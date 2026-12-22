package com.stripcheck.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Walks through every screen and saves pictures, to look at by eye. Fails only when a screen cannot be reached. */
@RunWith(AndroidJUnit4::class)
class ScreenTour {
    @get:Rule val compose = createEmptyComposeRule()
    private val device = Device(compose)
    private val groq = FakeGroq()

    @After
    fun reset() {
        groq.close()
        device.shell("cmd uimode night no")
        device.shell("settings put system font_scale 1.0")
        device.language("en")
        runBlocking { device.container.updates.stopDemo() }
    }

    @Test fun english() = tour("en", "en")

    @Test fun hindi() = tour("hi", "hi")

    @Test fun largestFontHindi() = tour("large-hi", "hi", font = "2.0")

    @Test fun largestFontEnglish() = tour("large-en", "en", font = "2.0", night = true)

    @Test
    fun onboarding() {
        device.prepare(onboarded = false)
        device.launch()
        device.see(R.string.welcome_title)
        device.shot("onboarding-1")
        device.tap(R.string.continue_)
        device.see(R.string.limits_title)
        device.shot("onboarding-2")
        device.tap(R.string.continue_)
        device.see(R.string.ready_title)
        device.shot("onboarding-3")
    }

    /** The logo's lens moves over the tablets while the answer comes in, and rests when it is done. */
    @Test
    fun streamingAnswer() {
        groq.serve(
            groq.toolCall("search_batch", """{\"batch\":\"56002197\"}"""),
            groq.answer(
                "This batch ", "is on the ", "October 2026 ", "state list. ", "It failed ", "the **dissolution** test, ", "so the tablet ", "may not break up ",
                "in the body ", "as it should. ", "Keep taking ", "prescribed medicine ", "until a doctor ", "or pharmacist ", "advises otherwise.", slow = true,
            ),
        )
        device.prepare(key = "test-key")
        device.launch()
        device.tap(R.string.tab_ask)
        device.see(R.string.buddy_hello)
        compose.onNodeWithContentDescription(device.text(R.string.composer_hint)).performTextInput("Check 56002197")
        val send = device.seeIcon(R.string.send)
        // The lens moves until the answer is complete, so waiting for a still page would miss it.
        compose.mainClock.autoAdvance = false
        send.performClick()
        for (i in 1..6) {
            Thread.sleep(500)
            compose.mainClock.advanceTimeBy(300)
            device.shot("chat-streaming-$i", wait = false)
        }
        compose.mainClock.autoAdvance = true
        device.see("advises otherwise", 30_000)
        device.shot("chat-done")
    }

    private fun tour(name: String, language: String, night: Boolean = false, font: String = "1.0") {
        device.shell("cmd uimode night ${if (night) "yes" else "no"}")
        device.shell("settings put system font_scale $font")
        device.prepare()
        runBlocking { device.container.updates.startDemo() }
        device.language(language)
        device.launch()
        device.see(R.string.scan_strip)
        device.shot("$name-home")
        device.tap(R.string.tab_alerts)
        device.see(R.string.load_new_alert)
        device.shot("$name-alerts")
        device.tap(R.string.load_new_alert)
        compose.waitUntil(10_000) { device.notifications().isNotEmpty() }
        device.shot("$name-alerts-warning")
        device.tap(R.string.tab_home)
        device.see(R.string.scan_strip)
        device.shot("$name-home-warning")
        for ((batch, state) in listOf("ITP25001" to "failed", "CT/25/663" to "spurious", "0T-252343" to "possible", "XYZ12345" to "not-listed")) {
            result(batch)
            device.shot("$name-result-$state")
            device.reveal(if (state == "not-listed") R.string.ask_buddy else R.string.testing_lab)
            device.shot("$name-result-$state-end")
            device.tapIcon(R.string.back)
            device.tapIcon(R.string.clear_search)
        }
        device.tapIcon(R.string.tab_scan)
        device.see(R.string.type_instead)
        device.shot("$name-scan")
        device.tap(R.string.type_instead)
        device.see(R.string.check_batch)
        device.shot("$name-details")
        device.tapIcon(R.string.back)
        device.see(R.string.type_instead)
        device.tapIcon(R.string.back)
        device.tap(R.string.tab_family)
        device.see("ITTM5001")
        device.shot("$name-family")
        device.tap(R.string.tab_ask)
        device.see(R.string.buddy_hello)
        device.shot("$name-chat")
        device.tapIcon(R.string.back)
        device.tap(R.string.tab_home)
        device.tapIcon(R.string.settings)
        device.see(R.string.language)
        device.shot("$name-settings")
        device.reveal(R.string.not_official)
        device.shot("$name-settings-end")
    }

    private fun result(batch: String) {
        device.reveal(R.string.scan_strip)
        val search = compose.onNodeWithContentDescription(device.text(R.string.search_label))
        search.performTextInput(batch)
        device.see(R.string.batch_results)
        Thread.sleep(800) // nobody is faster than the keyboard that is still opening
        search.performImeAction()
        device.seeIcon(R.string.read_aloud)
    }
}
