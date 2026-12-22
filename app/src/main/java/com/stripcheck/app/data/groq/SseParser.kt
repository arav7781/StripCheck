package com.stripcheck.app.data.groq

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

data class ToolCall(val id: String, val name: String, val arguments: String)

/** Reads one streamed chat reply, line by line. Tool calls arrive in pieces and are put together by index. */
class SseParser(private val onUnknownField: (String) -> Unit = {}) {
    private class Pieces(var id: String = "", var name: String = "", val arguments: StringBuilder = StringBuilder())

    private val pieces = sortedMapOf<Int, Pieces>()

    var finishReason: String? = null
        private set
    var done = false
        private set

    val toolCalls: List<ToolCall> get() = pieces.values.map { ToolCall(it.id, it.name, it.arguments.toString()) }

    /** The visible text in [line], or null when it carries none. */
    fun accept(line: String): String? {
        if (done || !line.startsWith("data:")) return null
        val data = line.removePrefix("data:").trim()
        if (data == "[DONE]") {
            done = true
            return null
        }
        val chunk = runCatching { Json.parseToJsonElement(data) }.getOrNull().asObject() ?: return null
        chunk["error"].asObject()?.let { throw GroqException(500, it.text("message") ?: "stream error") }

        val choice = (chunk["choices"] as? JsonArray)?.firstOrNull().asObject() ?: return null
        choice.text("finish_reason")?.let { finishReason = it }
        val delta = choice["delta"].asObject() ?: return null
        delta.keys.filterNot { it in KNOWN }.forEach(onUnknownField)

        for (call in (delta["tool_calls"] as? JsonArray).orEmpty()) {
            val part = call.asObject() ?: continue
            val piece = pieces.getOrPut(part["index"]?.jsonPrimitive?.intOrNull ?: 0) { Pieces() }
            part.text("id")?.let { piece.id = it }
            val function = part["function"].asObject() ?: continue
            function.text("name")?.let { piece.name = it }
            function.text("arguments")?.let { piece.arguments.append(it) }
        }
        return delta.text("content")?.takeIf { it.isNotEmpty() }
    }

    private companion object {
        /** The model's reasoning is never shown. */
        val KNOWN = setOf("role", "content", "tool_calls", "reasoning", "channel")
    }
}

internal fun JsonElement?.asObject(): JsonObject? = this as? JsonObject

internal fun JsonObject.text(name: String): String? =
    get(name)?.takeUnless { it is JsonNull }?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

/** The object in a model's reply: from the first { to the last }, whatever is written around it. */
internal fun jsonIn(reply: String): JsonObject? {
    val start = reply.indexOf('{')
    val end = reply.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    return runCatching { Json.parseToJsonElement(reply.substring(start, end + 1)) }.getOrNull().asObject()
}
