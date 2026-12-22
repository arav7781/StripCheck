package com.stripcheck.app

import com.stripcheck.app.data.alerts.CheckResult
import com.stripcheck.app.data.alerts.CheckedHit
import com.stripcheck.app.data.alerts.Coverage
import com.stripcheck.app.data.alerts.NameSearch
import com.stripcheck.app.data.db.AlertHit
import com.stripcheck.app.data.db.AlertRow
import com.stripcheck.app.data.groq.AlertLookup
import com.stripcheck.app.data.groq.ChatEngine
import com.stripcheck.app.data.groq.ChatEvent
import com.stripcheck.app.data.groq.GroqClient
import com.stripcheck.app.data.groq.SafetyGuard
import com.stripcheck.app.data.groq.ToolCall
import com.stripcheck.app.data.groq.ToolOutput
import com.stripcheck.app.data.groq.ToolRunner
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.data.match.MatchKind
import com.stripcheck.app.data.match.ResultState
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The whole chat turn against a local server that answers like Groq. */
class ChatEngineTest {
    private val server = MockWebServer()
    private val searched = mutableListOf<BatchQuery>()
    private val hit = AlertHit(
        AlertRow(
            id = 7, alertId = 1, product = "Pantoprazole and Domperidone Tablets", brand = "CarePanta D2", batchRaw = "ITP25001",
            batchNorm = "ITP25001", batchSkeleton = "1TP25001", maker = "Inducare", mfg = "2025-06", exp = "2028-05",
            result = "Low content", isSpurious = false, lab = "FDAL Mumbai", state = null,
        ),
        month = "2026-10", kind = "state", title = "CDSCO State NSQ Alert, October 2026", sourceUrl = "https://cdsco.gov.in/",
    )
    private val lookup = object : AlertLookup {
        override suspend fun batch(query: BatchQuery): CheckResult {
            searched += query
            return CheckResult(query, ResultState.FAILED, listOf(CheckedHit(hit, MatchKind.EXACT, 1.0, true)), Coverage(emptyList(), emptyList(), 10))
        }

        override suspend fun names(text: String, from: String?, to: String?) =
            NameSearch(listOf(hit), 1, Coverage(emptyList(), emptyList(), 10))
    }

    private lateinit var engine: ChatEngine

    @Before
    fun start() {
        server.start()
        val client = GroqClient(server.url("/openai/v1").toString()) { "test-key" }
        engine = ChatEngine(client, ToolRunner(lookup), { "system prompt" })
    }

    @After
    fun stop() = server.close()

    private fun stream(vararg chunks: String) = server.enqueue(
        MockResponse.Builder().code(200).addHeader("Content-Type", "text/event-stream")
            .body(chunks.joinToString("") { "data: $it\n\n" } + "data: [DONE]\n\n").build(),
    )

    private fun text(value: String) = """{"choices":[{"delta":{"content":"$value"}}]}"""

    private fun toolCall(id: String = "fc_1") = arrayOf(
        """{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"$id","function":{"name":"search_batch","arguments":"{\"batch\":"}}]}}]}""",
        """{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"\"ITP25001\"}"}}]},"finish_reason":"tool_calls"}]}""",
    )

    private fun fail(code: Int, vararg headers: Pair<String, String>) = server.enqueue(
        MockResponse.Builder().code(code).body("{}").apply { headers.forEach { addHeader(it.first, it.second) } }.build(),
    )

    private fun ask(question: String) = runBlocking { engine.reply(question).toList() }

    private fun request(): JsonObject = Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject

    private fun JsonObject.roles() = getValue("messages").jsonArray.map { it.jsonObject.getValue("role").jsonPrimitive.content }

    @Test
    fun toolCallThenAnswer() {
        stream(*toolCall())
        stream(text("It failed."), text(" Keep taking it."))
        val events = ask("ITP25001?")

        assertEquals(ChatEvent.ToolStarted("search_batch"), events[0])
        assertEquals(ResultState.FAILED, (events[1] as ChatEvent.ToolResult).check?.state)
        assertEquals("It failed. Keep taking it.", events.filterIsInstance<ChatEvent.Token>().joinToString("") { it.text })
        assertEquals(ChatEvent.Done, events.last())
        assertEquals("ITP25001", searched.single().batch)

        val first = request()
        assertEquals("openai/gpt-oss-120b", first.getValue("model").jsonPrimitive.content)
        assertEquals(listOf("system", "user"), first.roles())
        val second = request()
        assertEquals(listOf("system", "user", "assistant", "tool"), second.roles())
        val tool = second.getValue("messages").jsonArray.last().jsonObject
        assertEquals("fc_1", tool.getValue("tool_call_id").jsonPrimitive.content)
        assertTrue(tool.getValue("content").jsonPrimitive.content.contains("CDSCO State NSQ Alert, October 2026"))
    }

    @Test
    fun toolRoundsStopAtFour() {
        repeat(4) { stream(*toolCall("fc_$it")) }
        val events = ask("loop")
        assertEquals(4, server.requestCount)
        assertEquals(ChatEvent.Done, events.last())
        repeat(3) { request() }
        assertEquals("none", request().getValue("tool_choice").jsonPrimitive.content)
    }

    @Test
    fun photoResultGoesInAsAToolResult() {
        stream(text("Listed in October 2026."))
        val call = ToolCall("local_1", "search_batch", """{"batch":"ITP25001"}""")
        val events = runBlocking { engine.reply("My strip", listOf(call to ToolOutput("""{"rows":[]}"""))).toList() }
        assertTrue(events.first() is ChatEvent.ToolResult)
        assertEquals(listOf("system", "user", "assistant", "tool"), request().roles())
    }

    @Test
    fun unsafeAnswerIsReplaced() {
        stream(text("This batch is safe."), text(" Enjoy."))
        val events = ask("Is it safe?")
        assertEquals(SafetyGuard.FALLBACK, events.filterIsInstance<ChatEvent.Replaced>().single().text)
        assertTrue("the claim itself is never shown", events.none { it is ChatEvent.Token })
    }

    @Test
    fun busyIsTriedTwiceMore() {
        fail(429, "retry-after" to "0")
        fail(429, "retry-after" to "0")
        stream(text("Hello"))
        assertEquals(ChatEvent.Done, ask("hi").last())
        assertEquals(3, server.requestCount)
    }

    @Test
    fun errorsAreNamed() {
        fail(401)
        assertEquals(ChatEvent.Error(ChatEvent.Reason.NO_KEY), ask("hi").last())
        repeat(3) { fail(429, "retry-after" to "0") }
        assertEquals(ChatEvent.Error(ChatEvent.Reason.BUSY), ask("hi").last())
        fail(500)
        assertEquals(ChatEvent.Error(ChatEvent.Reason.SERVER), ask("hi").last())
        server.close()
        assertEquals(ChatEvent.Error(ChatEvent.Reason.OFFLINE), ask("hi").last())
    }
}
