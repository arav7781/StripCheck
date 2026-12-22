package com.stripcheck.app

import com.stripcheck.app.data.groq.GroqException
import com.stripcheck.app.data.groq.SseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Streams in the shape Groq sends them. */
class SseParserTest {
    private fun SseParser.feed(stream: String) = stream.trimIndent().lines().mapNotNull(::accept)

    @Test
    fun textArrivesInPieces() {
        val unknown = mutableListOf<String>()
        val parser = SseParser { unknown += it }
        val tokens = parser.feed(
            """
            data: {"id":"c1","choices":[{"index":0,"delta":{"role":"assistant","content":""},"finish_reason":null}]}

            data: {"id":"c1","choices":[{"index":0,"delta":{"reasoning":"The user asks"},"finish_reason":null}]}
            : keep-alive
            data: {"id":"c1","choices":[{"index":0,"delta":{"content":"यह बैच"},"finish_reason":null}]}
            data: {"id":"c1","choices":[{"index":0,"delta":{"content":" सूची में है।","mood":"new"},"finish_reason":null}]}
            data: {"id":"c1","choices":[{"index":0,"delta":{},"finish_reason":"stop"}],"x_groq":{"usage":{"total_tokens":9}}}
            data: [DONE]
            data: {"choices":[{"delta":{"content":"after the end"}}]}
            """,
        )
        assertEquals(listOf("यह बैच", " सूची में है।"), tokens)
        assertEquals("stop", parser.finishReason)
        assertTrue(parser.done)
        assertTrue(parser.toolCalls.isEmpty())
        assertEquals("reasoning is known and hidden, anything else is reported", listOf("mood"), unknown)
    }

    @Test
    fun toolCallSplitAcrossChunks() {
        val parser = SseParser()
        val tokens = parser.feed(
            """
            data: {"choices":[{"delta":{"role":"assistant","content":null},"finish_reason":null}]}
            data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"fc_1","type":"function","function":{"name":"search_batch","arguments":""}}]},"finish_reason":null}]}
            data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"{\"batch\":\"ITP"}}]},"finish_reason":null}]}
            data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"25001\",\"product\":"}}]},"finish_reason":null}]}
            data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"\"CarePanta D2\"}"}}]},"finish_reason":null}]}
            data: {"choices":[{"delta":{},"finish_reason":"tool_calls"}]}
            data: [DONE]
            """,
        )
        assertTrue(tokens.isEmpty())
        assertEquals("tool_calls", parser.finishReason)
        val call = parser.toolCalls.single()
        assertEquals("fc_1", call.id)
        assertEquals("search_batch", call.name)
        assertEquals("""{"batch":"ITP25001","product":"CarePanta D2"}""", call.arguments)
    }

    @Test
    fun brokenLinesAreSkipped() {
        val parser = SseParser()
        assertEquals(listOf("ok"), parser.feed("data: {\"choices\":[{\ndata: {\"choices\":[]}\nevent: x\ndata: {\"choices\":[{\"delta\":{\"content\":\"ok\"}}]}"))
    }

    @Test
    fun errorInsideTheStream() {
        val problem = runCatching { SseParser().accept("""data: {"error":{"message":"over capacity"}}""") }.exceptionOrNull()
        assertTrue(problem is GroqException)
    }
}
