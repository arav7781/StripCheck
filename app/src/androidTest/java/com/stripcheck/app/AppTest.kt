package com.stripcheck.app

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
import com.stripcheck.app.data.groq.SafetyGuard
import com.stripcheck.app.data.match.BatchQuery
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The guide's test checklist, as far as it can run without a real phone, camera or Groq key. */
@RunWith(AndroidJUnit4::class)
class AppTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val device = Device(compose)
    private var server: MockWebServer? = null

    @After
    fun close() {
        server?.close()
        device.language("en")
        runBlocking { device.container.updates.stopDemo() }
    }

    private fun searchHome(text: String) {
        compose.onNodeWithContentDescription(device.text(R.string.search_label)).performTextInput(text)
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
        device.see(R.string.scan_card_title).assertIsDisplayed()
    }

    @Test
    fun misreadBatchIsAPossibleMatch() {
        device.prepare()
        device.launch()
        searchHome("0T-252343")
        device.see("OT-252343")
        compose.onNodeWithContentDescription(device.text(R.string.search_label)).performImeAction()
        device.see(R.string.state_possible).assertIsDisplayed()
        device.see("OT-252343")
        device.see("0T-252343")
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
        device.see(R.string.not_listed_explained)
        device.reveal("Central laboratories: ")
        compose.onAllNodesWithText("safe", substring = true, ignoreCase = true).assertCountEquals(0)
    }

    @Test
    fun newAlertWarnsAboutMaasMedicine() {
        device.prepare()
        runBlocking { device.container.updates.startDemo() }
        device.launch()
        device.reveal(R.string.all_alerts)
        device.tap(R.string.all_alerts)
        val started = System.currentTimeMillis()
        device.tap(R.string.load_new_alert)
        compose.waitUntil(10_000) { device.notifications().isNotEmpty() }
        println("Notification after ${System.currentTimeMillis() - started} ms")
        val warning = device.notifications().single().notification
        val text = warning.extras.getString("android.text").orEmpty()
        assertTrue(text, text.startsWith("Maa’s I-Sartan 40 batch is in CDSCO’s October 2026 state alert."))

        // Tapping the notification opens the result.
        warning.contentIntent.send()
        device.see(R.string.state_failed).assertIsDisplayed()
        device.see("I-Sartan 40")
        device.tapIcon(R.string.back)
        device.tapIcon(R.string.back)
        device.see("Maa’s I-Sartan 40 batch is in CDSCO’s October 2026 state alert.").assertIsDisplayed()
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
        device.tap(R.string.tab_cabinet)
        device.see("56002197").performTouchInput { swipeLeft() }
        device.tap(R.string.undo)
        device.see("56002197").performTouchInput { longClick() }
        device.tap(R.string.delete)
        device.see(R.string.cabinet_empty)
        assertEquals(0, runBlocking { device.container.db.cabinet().medicinesNow().size })
    }

    @Test
    fun chatStreamsAnswerWithTheAppsOwnResultCard() {
        serve(
            toolCall("search_batch", """{\"batch\":\"56002197\"}"""),
            answer("This batch ", "failed the **dissolution** test.", " Keep taking prescribed medicine until a doctor or pharmacist advises otherwise."),
        )
        device.prepare(key = "test-key")
        device.launch()
        device.tap(R.string.tab_saathi)
        compose.onNodeWithContentDescription(device.text(R.string.composer_hint)).performTextInput("Check 56002197")
        device.tapIcon(R.string.send)
        device.see("failed the dissolution test").assertIsDisplayed()
        device.see(R.string.badge_failed)
        device.see("Source: CDSCO, October 2026")
    }

    @Test
    fun unsafeAnswerIsReplaced() {
        serve(answer("Yes, this medicine ", "is safe to take."))
        device.prepare(key = "test-key")
        device.launch()
        device.tap(R.string.tab_saathi)
        compose.onNodeWithContentDescription(device.text(R.string.composer_hint)).performTextInput("Can I take it?")
        device.tapIcon(R.string.send)
        device.see(SafetyGuard.FALLBACK.take(40))
        compose.onAllNodesWithText("is safe to take", substring = true).assertCountEquals(0)
    }

    @Test
    fun chatWithoutAServerSaysChecksStillWork() {
        device.prepare(key = "test-key") // nothing listens on the port
        device.launch()
        device.tap(R.string.tab_saathi)
        device.tap(R.string.chip_dissolution)
        device.see(R.string.chat_offline).assertIsDisplayed()
        device.tap(R.string.check_offline)
        device.see(R.string.scan_card_title)
    }

    @Test
    fun chatWithoutAKeyOpensTheKeyForm() {
        device.prepare()
        serve(MockResponse(code = 401))
        device.launch()
        device.tap(R.string.tab_saathi)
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
        device.see("स्ट्रिप स्कैन करें").assertIsDisplayed()
        device.tap("दवा बॉक्स")
        device.see("माँ")
        device.tap("सेटिंग")
        device.see("भाषा")
        device.tap("साथी")
        device.see("किसी बैच के बारे में पूछें")
    }

    @Test
    fun rotationKeepsTheConversation() {
        serve(answer("Dissolution means the tablet breaks up in the body."))
        device.prepare(key = "test-key")
        device.launch()
        device.tap(R.string.tab_saathi)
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

    /** Answers chat requests in this order, and lists the models for the start-up check. */
    private fun serve(vararg replies: MockResponse) {
        val queue = ArrayDeque(replies.toList())
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    if (request.url.encodedPath.endsWith("/models")) MockResponse(body = """{"data":[]}""")
                    else synchronized(queue) { queue.removeFirstOrNull() } ?: MockResponse(code = 500)
            }
            start(TestRunner.PORT)
        }
    }

    private fun sse(vararg chunks: String) = MockResponse.Builder()
        .addHeader("Content-Type", "text/event-stream")
        .body(chunks.joinToString("") { "data: $it\n\n" } + "data: [DONE]\n\n").build()

    private fun answer(vararg parts: String) =
        sse(*parts.map { """{"choices":[{"delta":{"content":"$it"}}]}""" }.toTypedArray(), """{"choices":[{"delta":{},"finish_reason":"stop"}]}""")

    private fun toolCall(name: String, arguments: String) = sse(
        """{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","type":"function","function":{"name":"$name","arguments":"$arguments"}}]}}]}""",
        """{"choices":[{"delta":{},"finish_reason":"tool_calls"}]}""",
    )
}
