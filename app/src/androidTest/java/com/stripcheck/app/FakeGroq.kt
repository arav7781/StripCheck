package com.stripcheck.app

import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import java.util.concurrent.TimeUnit

/** Stands in for Groq and for the agents' server on the port the test build talks to. */
class FakeGroq {
    private var server: MockWebServer? = null

    /** Answers chat requests in this order, and lists the models for the start-up check. */
    fun serve(vararg replies: MockResponse) {
        val queue = ArrayDeque(replies.toList())
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    if (request.url.encodedPath.endsWith("/models")) MockResponse(body = """{"data":[]}""")
                    else if (request.url.encodedPath == "/health") MockResponse(body = """{"ready":true}""")
                    else synchronized(queue) { queue.removeFirstOrNull() } ?: MockResponse(code = 500)
            }
            start(TestRunner.PORT)
        }
    }

    fun close() {
        server?.close()
    }

    /** With [slow] the answer arrives over some seconds, as from the real service. */
    fun answer(vararg parts: String, slow: Boolean = false) =
        sse(*parts.map { """{"choices":[{"delta":{"content":"$it"}}]}""" }.toTypedArray(), """{"choices":[{"delta":{},"finish_reason":"stop"}]}""", slow = slow)

    fun toolCall(name: String, arguments: String) = sse(
        """{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","type":"function","function":{"name":"$name","arguments":"$arguments"}}]}}]}""",
        """{"choices":[{"delta":{},"finish_reason":"tool_calls"}]}""",
    )

    private fun sse(vararg chunks: String, slow: Boolean = false) = MockResponse.Builder()
        .addHeader("Content-Type", "text/event-stream")
        .body(chunks.joinToString("") { "data: $it\n\n" } + "data: [DONE]\n\n")
        .apply { if (slow) throttleBody(80, 400, TimeUnit.MILLISECONDS) }.build()
}
