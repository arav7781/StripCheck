package com.stripcheck.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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

    @After
    fun reset() {
        device.shell("cmd uimode night no")
        device.shell("settings put system font_scale 1.0")
        device.language("en")
        runBlocking { device.container.updates.stopDemo() }
    }

    @Test fun lightEnglish() = tour("light-en", "en")

    @Test fun darkHindi() = tour("dark-hi", "hi", night = true)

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

    private fun tour(name: String, language: String, night: Boolean = false, font: String = "1.0") {
        device.shell("cmd uimode night ${if (night) "yes" else "no"}")
        device.shell("settings put system font_scale $font")
        device.prepare()
        runBlocking { device.container.updates.startDemo() }
        device.language(language)
        device.launch()
        device.see(R.string.scan_card_title)
        device.shot("$name-home")
        device.reveal(R.string.all_alerts)
        device.tap(R.string.all_alerts)
        device.tap(R.string.load_new_alert)
        compose.waitUntil(10_000) { device.notifications().isNotEmpty() }
        device.shot("$name-alerts")
        device.tapIcon(R.string.back)
        device.see("I-Sartan 40")
        device.shot("$name-home-warning")
        for ((batch, state) in listOf("ITP25001" to "failed", "CT/25/663" to "spurious", "0T-252343" to "possible", "XYZ12345" to "not-listed")) {
            result(batch)
            device.shot("$name-result-$state")
            if (state == "failed") {
                device.reveal(R.string.ask_saathi)
                device.shot("$name-result-$state-end")
            }
            device.tapIcon(R.string.back)
            device.tapIcon(R.string.clear_search)
        }
        device.tap(R.string.tab_scan)
        device.see(R.string.type_instead)
        device.shot("$name-scan")
        device.tap(R.string.type_instead)
        device.see(R.string.check_batch)
        device.shot("$name-details")
        device.tapIcon(R.string.close)
        device.tap(R.string.tab_saathi)
        device.see(R.string.saathi_hello)
        device.shot("$name-saathi")
        device.tap(R.string.tab_cabinet)
        device.see("ITTM5001")
        device.shot("$name-cabinet")
        device.tap(R.string.tab_settings)
        device.see(R.string.language)
        device.shot("$name-settings")
    }

    private fun result(batch: String) {
        device.reveal(R.string.scan_card_title)
        val search = compose.onNodeWithContentDescription(device.text(R.string.search_label))
        search.performTextInput(batch)
        device.see(R.string.batch_results)
        search.performImeAction()
        device.seeIcon(R.string.read_aloud)
    }
}
