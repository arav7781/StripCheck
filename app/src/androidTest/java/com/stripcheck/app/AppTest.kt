package com.stripcheck.app

import android.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stripcheck.app.data.db.Member
import com.stripcheck.app.data.db.SavedMedicine
import com.stripcheck.app.data.groq.SafetyGuard
import com.stripcheck.app.data.match.BatchNormalizer
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.ml.PulseSource
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The guide's test checklist, as far as it can run without a real phone, camera or Groq key. */
@RunWith(AndroidJUnit4::class)
class AppTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val device = Device(compose)
    private val groq = FakeGroq()

    @After
    fun close() {
        groq.close()
        device.language("en")
        runBlocking { device.container.updates.stopDemo() }
    }

    private fun searchHome(text: String) {
        device.seeIcon(R.string.search_label).performTextInput(text)
    }

    @Test
    fun onboardingLeadsToHome() {
        device.prepare(onboarded = false)
        device.launch()
        device.see(R.string.welcome_title).assertIsDisplayed()
        device.tap(R.string.continue_)
        device.see(R.string.limits_title)
        device.tap(R.string.continue_)
        device.see(R.string.ready_title)
        device.tap(R.string.start)
        device.see(R.string.scan_strip).assertIsDisplayed()
    }

    @Test
    fun misreadBatchIsAPossibleMatch() {
        device.prepare()
        device.launch()
        searchHome("0T-252343")
        device.see("OT-252343")
        compose.onNodeWithContentDescription(device.text(R.string.search_label)).performImeAction()
        device.see(R.string.state_possible_one).assertIsDisplayed()
        // The strip says O, as the list does: now it is the listed batch.
        device.reveal(R.string.which_one)
        device.tap(device.text(R.string.char_letter, "O"))
        device.see(R.string.state_failed).assertIsDisplayed()
    }

    @Test
    fun failedBatchShowsReasonSourceAndNextSteps() {
        device.prepare()
        device.launch()
        searchHome("56002197")
        compose.onNodeWithContentDescription(device.text(R.string.search_label)).performImeAction()
        device.see(R.string.state_failed).assertIsDisplayed()
        device.reveal(R.string.reason_dissolution)
        device.reveal("October 2026")
        device.reveal(R.string.keep_taking).assertIsDisplayed()
    }

    @Test
    fun unknownBatchIsNotCalledSafe() {
        device.prepare()
        device.launch()
        searchHome("XYZ12345")
        compose.onNodeWithContentDescription(device.text(R.string.search_label)).performImeAction()
        device.see(R.string.state_not_listed).assertIsDisplayed()
        device.reveal("Central laboratories: ")
        device.reveal(R.string.not_listed_explained)
        compose.onAllNodesWithText("safe", substring = true, ignoreCase = true).assertCountEquals(0)
    }

    @Test
    fun newListWarnsAboutMomsMedicine() {
        device.prepare()
        runBlocking { device.container.updates.startDemo() }
        device.launch()
        device.tap(R.string.tab_alerts)
        val started = System.currentTimeMillis()
        device.tap(R.string.load_new_alert)
        compose.waitUntil(10_000) { device.notifications().isNotEmpty() }
        println("Notification after ${System.currentTimeMillis() - started} ms")
        val warning = device.notifications().single().notification
        val text = warning.extras.getString("android.text").orEmpty()
        assertTrue(text, text.startsWith("Mom’s I-Sartan 40 batch is in CDSCO’s October 2026 state alert."))

        // Tapping the notification opens the result.
        warning.contentIntent.send()
        device.see(R.string.state_failed).assertIsDisplayed()
        device.see("I-Sartan 40")
        device.tapIcon(R.string.back)
        device.see("Mom’s medicine is on this list").assertIsDisplayed()
        device.tap(R.string.tab_home)
        device.see("1 of Mom’s medicines is listed").assertIsDisplayed()
    }

    @Test
    fun namesOnANewAlertCanBeSearched() = runBlocking {
        device.prepare()
        device.container.updates.startDemo()
        val alerts = device.container.alerts
        assertEquals(0, alerts.searchNames("CarePanta D2").total)
        device.container.updates.loadNew()
        assertEquals(1, alerts.searchNames("CarePanta D2").total)
        device.container.updates.startDemo() // takes the list out again
        assertEquals(0, alerts.searchNames("CarePanta D2").total)
    }

    @Test
    fun saysWhatToCheckBeforeTakingIt() {
        device.prepare()
        runBlocking {
            val cabinet = device.container.db.cabinet()
            val me = cabinet.membersNow().first { it.relation == Member.SELF }.id
            for ((brand, product, batch) in listOf(
                Triple("Brand One", "Pantoprazole Gastro-resistant Tablets IP 40 mg", "ZZQX71093"),
                Triple("Brand Two", "Pantoprazole and Domperidone Capsules", "ZZQX71094"),
            )) cabinet.insert(
                SavedMedicine(
                    memberId = me, product = product, brand = brand, maker = "", batchRaw = batch, batchNorm = BatchNormalizer.norm(batch),
                    batchSkeleton = BatchNormalizer.skeleton(batch), exp = "2025-01", photoPath = null, addedAt = 1, status = "NOT_LISTED",
                    matchedRowId = null, lastCheckedMonth = null,
                ),
            )
        }
        for (language in listOf("hi", "en")) {
            device.language(language)
            if (language == "hi") device.launch()
            device.tap(R.string.tab_family)
            device.reveal(device.text(R.string.twice_title))
            device.see("pantoprazole")
            device.shot("$language-family-twice")
        }
        device.tap("ZZQX71093")
        device.reveal(R.string.expired_title)
        device.shot("before-expired")
        device.reveal(R.string.whole_title)
        device.reveal(device.text(R.string.strength_is, "40 mg"))
        device.shot("before-strength")
    }

    private fun sayBack(words: String, name: String) {
        device.reveal(R.string.say_title)
        device.tap(R.string.say_title)
        device.see(R.string.say_heading)
        compose.onNodeWithContentDescription(device.text(R.string.say_words)).performTextInput(words)
        device.reveal(R.string.say_strip)
        val strip = compose.onNodeWithContentDescription(device.text(R.string.say_strip))
        strip.performTextInput(name)
        strip.performImeAction() // "Done" closes the keyboard, and the button comes back
        device.tap(R.string.say_compare)
    }

    @Test
    fun sayBackWorksWithoutTheAgents() {
        device.prepare()
        for (language in listOf("hi", "en")) {
            device.language(language)
            if (language == "hi") device.launch()
            // A short mark and a long one: they are laid out differently.
            sayBack("main aadhi goli leti hoon", if (language == "hi") "Diclofenac Tablets 100 mg SR" else "Nifedipine Prolonged-release Tablets IP 30 mg")
            device.see(R.string.clash_title).assertIsDisplayed()
            device.shot("$language-sayback-clash")
            device.reveal(R.string.agents_off)
            device.shot("$language-sayback-agents")
            device.tapIcon(R.string.back)
            device.see(R.string.say_heading)
            device.shot("$language-sayback")
            device.tapIcon(R.string.back)
        }
    }

    @Test
    fun sayBackAsksWhenTheDoubterDoubts() {
        // The Listener hears a habit that the word list does not know, and the Doubter wonders about it.
        groq.serve(
            MockResponse(
                body = """
                    {"agent":"listener","done":true,"habits":[{"habit":"BREAK","quote":"nibble a bit"}]}
                    {"agent":"doubter","done":true,"doubts":["BREAK"]}
                """.trimIndent(),
            ),
        )
        device.prepare(agents = null)
        device.launch()
        sayBack("I nibble a bit in the morning", "Diclofenac Tablets 100 mg SR")
        // Nothing has left the phone yet: the app asks first.
        device.see(R.string.agents_ask_title)
        device.shot("sayback-consent")
        device.tap(R.string.agents_yes)
        device.see(R.string.ask_break).assertIsDisplayed()
        device.shot("sayback-question")
        device.tap(device.text(R.string.no))
        device.see(R.string.say_none_title).assertIsDisplayed()
        device.shot("sayback-none")
        compose.onAllNodesWithText(device.text(R.string.clash_title)).assertCountEquals(0)
    }

    /** From "Add my pulse" to the number on the page. */
    private fun addPulse(name: String) {
        device.tap(R.string.pulse_add)
        device.see(R.string.pulse_heading)
        device.shot("$name-pulse-how")
        device.tap(R.string.pulse_start)
        device.see(R.string.pulse_cover)
        device.see(R.string.pulse_still)
        Thread.sleep(1800)
        device.shot("$name-pulse-reading", wait = false)
        device.see(device.text(R.string.pulse_done), 20_000)
        device.see("74")
        device.shot("$name-pulse")
        device.tap(R.string.pulse_keep)
        device.see(R.string.note_pulse)
    }

    @Test
    fun pageForThePharmacistHoldsBatchAndPulse() {
        AppContainer.pulseSource = { FakeFinger(74.0) }
        device.prepare()
        device.launch()
        searchHome("56002197")
        compose.onNodeWithContentDescription(device.text(R.string.search_label)).performImeAction()
        device.see(R.string.state_failed)
        device.tap(R.string.show_doctor)
        device.see(R.string.show_doctor_title).assertIsDisplayed()
        device.see("56002197")
        device.see(R.string.state_failed)
        device.shot("page-failed")
        addPulse("en")
        device.reveal(R.string.q_replace)
        device.see(R.string.q_pulse)
        device.shot("page-failed-pulse")
        device.reveal(R.string.pulse_remove)
        device.tap(R.string.pulse_remove)
        device.see(R.string.pulse_add) // the button at the bottom is back
        compose.onAllNodesWithText(device.text(R.string.q_pulse)).assertCountEquals(0)
    }

    @Test
    fun pageForThePharmacistHoldsWhatWasSaid() {
        AppContainer.pulseSource = { FakeFinger(74.0) }
        device.prepare()
        for (language in listOf("hi", "en")) {
            device.language(language)
            if (language == "hi") device.launch()
            sayBack(if (language == "hi") "मैं रात को आधी गोली लेती हूँ" else "I break it in half every night", "Nifedipine Prolonged-release Tablets IP 30 mg")
            device.see(R.string.clash_title)
            device.tap(R.string.note_make)
            device.see(R.string.note_said).assertIsDisplayed()
            device.see(R.string.clash_title)
            device.see(R.string.q_how)
            device.shot("$language-page")
            if (language == "hi") addPulse("hi")
            device.reveal(R.string.note_private)
            device.shot("$language-page-end")
            repeat(3) { device.tapIcon(R.string.back) }
        }
    }

    @Test
    fun unclearPulseGivesNoNumber() {
        AppContainer.pulseSource = { FakeFinger(null) }
        device.prepare()
        device.launch()
        searchHome("XYZ12345")
        compose.onNodeWithContentDescription(device.text(R.string.search_label)).performImeAction()
        device.reveal(R.string.note_make)
        device.tap(R.string.note_make)
        device.see(R.string.state_not_listed).assertIsDisplayed()
        device.shot("page-not-listed")
        device.tap(R.string.pulse_add)
        device.tap(R.string.pulse_start)
        device.see(device.text(R.string.pulse_unclear), 20_000).assertIsDisplayed()
        device.shot("pulse-unclear")
        compose.onAllNodesWithText(device.text(R.string.pulse_keep)).assertCountEquals(0)
        AppContainer.pulseSource = { NoCamera }
        device.tap(R.string.pulse_again)
        device.see(R.string.pulse_no_camera).assertIsDisplayed()
        device.shot("pulse-no-camera")
        device.tapIcon(R.string.back)
        device.see(R.string.note_questions)
    }

    private object NoCamera : PulseSource {
        override fun start(onPicture: (t: Double, r: Double, g: Double, b: Double) -> Unit, onFail: () -> Unit) = onFail()
        override fun stop() = Unit
    }

    @Test
    fun savedMedicineCanBeSwipedAwayAndPutBack() {
        device.prepare()
        device.launch()
        searchHome("56002197")
        compose.onNodeWithContentDescription(device.text(R.string.search_label)).performImeAction()
        device.reveal(R.string.save_to_cabinet)
        device.tap(R.string.save_to_cabinet)
        device.tap(R.string.relation_self)
        device.reveal("Saved for Me")
        device.tapIcon(R.string.back)
        device.tap(R.string.tab_family)
        device.see("56002197").performTouchInput { swipeLeft() }
        // At once, faster than a finger: the database may still be busy with the delete. Then the list gets a moment to settle.
        device.tap(R.string.undo)
        Thread.sleep(1500)
        device.see("56002197").assertIsDisplayed().performTouchInput { longClick() }
        device.see(R.string.see_details)
        assertNotEquals("There is a black bar behind the clock while a sheet is open", Color.BLACK, device.behindClock())
        device.shot("family-sheet")
        device.tap(R.string.delete)
        device.see(R.string.cabinet_empty)
        assertEquals(0, runBlocking { device.container.db.cabinet().medicinesNow().size })
    }

    @Test
    fun chatStreamsAnswerWithTheAppsOwnResultCard() {
        groq.serve(
            groq.toolCall("search_batch", """{\"batch\":\"56002197\"}"""),
            groq.answer("This batch ", "failed the **dissolution** test.", " Keep taking prescribed medicine until a doctor or pharmacist advises otherwise."),
        )
        device.prepare(key = "test-key")
        device.launch()
        device.tap(R.string.tab_ask)
        compose.onNodeWithContentDescription(device.text(R.string.composer_hint)).performTextInput("Check 56002197")
        device.tapIcon(R.string.send)
        device.see("failed the dissolution test").assertIsDisplayed()
        device.see(R.string.badge_failed)
        device.see("Source: CDSCO, October 2026")
    }

    @Test
    fun unsafeAnswerIsReplaced() {
        groq.serve(groq.answer("Yes, this medicine ", "is safe to take."))
        device.prepare(key = "test-key")
        device.launch()
        device.tap(R.string.tab_ask)
        compose.onNodeWithContentDescription(device.text(R.string.composer_hint)).performTextInput("Can I take it?")
        device.tapIcon(R.string.send)
        device.see(SafetyGuard.FALLBACK.take(40))
        compose.onAllNodesWithText("is safe to take", substring = true).assertCountEquals(0)
    }

    @Test
    fun chatWithoutAServerSaysChecksStillWork() {
        device.prepare(key = "test-key") // nothing listens on the port
        device.launch()
        device.tap(R.string.tab_ask)
        device.tap(R.string.chip_dissolution)
        device.see(R.string.chat_offline).assertIsDisplayed()
        device.tap(R.string.check_offline)
        device.see(R.string.scan_strip)
    }

    @Test
    fun chatWithoutAKeyOpensTheKeyForm() {
        device.prepare()
        groq.serve(MockResponse(code = 401))
        device.launch()
        device.tap(R.string.tab_ask)
        device.tap(R.string.chip_dissolution)
        device.tap(R.string.add_key)
        device.see(R.string.test_key)
    }

    @Test
    fun hindiReachesEveryTab() {
        device.prepare()
        runBlocking { device.container.updates.startDemo() }
        device.language("hi")
        device.launch()
        device.see("पत्ता स्कैन करें").assertIsDisplayed()
        device.tap("परिवार")
        device.see("माँ")
        device.tap("अलर्ट")
        device.see("सभी सूचियाँ")
        device.tap("पूछें")
        device.see("किसी बैच के बारे में पूछें")
        device.tapIcon(R.string.back)
        device.tap("होम")
        device.tapIcon(R.string.settings)
        device.see("भाषा")
    }

    @Test
    fun rotationKeepsTheConversation() {
        groq.serve(groq.answer("Dissolution means the tablet breaks up in the body."))
        device.prepare(key = "test-key")
        device.launch()
        device.tap(R.string.tab_ask)
        device.tap(R.string.chip_dissolution)
        device.see("Dissolution means the tablet")
        device.scenario.recreate()
        device.see("Dissolution means the tablet").assertIsDisplayed()
    }

    @Test
    fun matchingIsFastOnTheDevice() = runBlocking {
        device.prepare()
        val alerts = device.container.alerts
        alerts.check(BatchQuery("WARMUP1"))
        val random = java.util.Random(7)
        val times = (1..200).map {
            val batch = (1..8).map { "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"[random.nextInt(36)] }.joinToString("")
            val start = System.nanoTime()
            alerts.check(BatchQuery(batch))
            (System.nanoTime() - start) / 1e6
        }.sorted()
        println("Batch check, database included: median ${times[100]} ms, slowest ${times.last()} ms")
        assertTrue("median ${times[100]} ms", times[100] < 50)
        assertTrue(device.container.db.cabinet().membersNow().any { it.relation == Member.SELF })
    }
}
