package com.stripcheck.app.data.groq

import com.stripcheck.app.data.alerts.CheckResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Duration.Companion.seconds

sealed interface ChatEvent {
    data class Token(val text: String) : ChatEvent
    data class ToolStarted(val name: String) : ChatEvent
    data class ToolResult(val json: String, val check: CheckResult?) : ChatEvent

    /** The safety check stopped the answer. [text] replaces everything shown so far. */
    data class Replaced(val text: String) : ChatEvent
    data object Done : ChatEvent
    data class Error(val reason: Reason) : ChatEvent

    enum class Reason { NO_KEY, OFFLINE, BUSY, SERVER }
}

/** One turn of the conversation: streams the answer and runs the tools the model asks for, up to four rounds. */
class ChatEngine(
    private val client: GroqClient,
    private val tools: ToolRunner,
    private val systemPrompt: suspend () -> String,
    private val log: (String) -> Unit = {},
) {
    private val history = mutableListOf<JsonObject>()
    private val seenFields = mutableSetOf<String>()

    fun clear() = history.clear()

    /** [given] are look-ups the app already made from a photo or scan. The model gets them as its own tool results. */
    fun reply(question: String, given: List<Pair<ToolCall, ToolOutput>> = emptyList()): Flow<ChatEvent> = flow {
        remember(message("user", question))
        for ((call, output) in given) {
            rememberTool(call, output)
            emit(ChatEvent.ToolResult(output.json, output.check))
        }
        val system = message("system", systemPrompt())
        try {
            for (round in 1..MAX_ROUNDS) {
                val text = StringBuilder()
                val parser = SseParser { if (seenFields.add(it)) log("Unknown delta field: $it") }
                // In the last round the model must answer with what it has.
                val body = request(system, withTools = round < MAX_ROUNDS)
                withRetry({ text.isEmpty() }) {
                    client.stream(body).takeWhile { !parser.done }.collect { line ->
                        val token = parser.accept(line) ?: return@collect
                        text.append(token)
                        if (SafetyGuard.isUnsafeSoFar(text.toString())) throw UnsafeAnswer()
                        emit(ChatEvent.Token(token))
                    }
                }
                if (SafetyGuard.isUnsafe(text.toString())) throw UnsafeAnswer()

                val calls = parser.toolCalls
                if (calls.isEmpty()) {
                    remember(message("assistant", text.toString()))
                    emit(ChatEvent.Done)
                    return@flow
                }
                for (call in calls) {
                    emit(ChatEvent.ToolStarted(call.name))
                    val output = tools.run(call)
                    rememberTool(call, output)
                    emit(ChatEvent.ToolResult(output.json, output.check))
                }
            }
            emit(ChatEvent.Done)
        } catch (_: UnsafeAnswer) {
            log("Safety guard replaced an answer")
            remember(message("assistant", SafetyGuard.FALLBACK))
            emit(ChatEvent.Replaced(SafetyGuard.FALLBACK))
            emit(ChatEvent.Done)
        } catch (e: GroqException) {
            log("Groq error ${e.code}: ${e.message}")
            emit(
                ChatEvent.Error(
                    when (e.code) {
                        401, 403 -> ChatEvent.Reason.NO_KEY
                        429 -> ChatEvent.Reason.BUSY
                        else -> ChatEvent.Reason.SERVER
                    },
                ),
            )
        } catch (e: java.io.IOException) {
            log("Network error: ${e.message}")
            emit(ChatEvent.Error(ChatEvent.Reason.OFFLINE))
        }
    }

    /** Keeps what the user saw when they pressed Stop, so the next question makes sense. */
    fun rememberStopped(text: String) {
        if (text.isNotBlank()) remember(message("assistant", text))
    }

    /** Tries again twice when Groq is busy, and once when the model wrote a tool call that Groq could not read. */
    private suspend fun withRetry(nothingShown: () -> Boolean, block: suspend () -> Unit) {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: GroqException) {
                val busy = e.code == 429 && attempt < 2
                val badCall = e.code == 400 && "tool_use_failed" in e.message.orEmpty() && attempt < 1
                if (!nothingShown() || !(busy || badCall)) throw e
                if (busy) delay((e.retryAfterSeconds ?: if (attempt == 0) 2.0 else 4.0).coerceIn(0.0, MAX_WAIT).seconds)
                attempt++
            }
        }
    }

    private fun request(system: JsonObject, withTools: Boolean) = buildJsonObject {
        put("model", GroqModels.CHAT)
        put("messages", buildJsonArray { add(system); history.forEach { add(it) } })
        put("stream", true)
        put("reasoning_effort", "medium")
        put("include_reasoning", false)
        put("temperature", 0.3)
        put("max_completion_tokens", 1200)
        put("tools", ToolRunner.DEFINITIONS)
        put("tool_choice", if (withTools) "auto" else "none")
    }

    private fun remember(message: JsonObject) {
        history += message
        // Drop the oldest whole turns. A tool result must never lose the call before it.
        while (history.size > MAX_MESSAGES) {
            val next = history.drop(1).indexOfFirst { it.text("role") == "user" }
            if (next < 0) break
            repeat(next + 1) { history.removeAt(0) }
        }
    }

    private fun rememberTool(call: ToolCall, output: ToolOutput) {
        remember(buildJsonObject {
            put("role", "assistant")
            put("content", JsonNull)
            put("tool_calls", buildJsonArray {
                add(buildJsonObject {
                    put("id", call.id)
                    put("type", "function")
                    put("function", buildJsonObject {
                        put("name", call.name)
                        put("arguments", call.arguments.ifBlank { "{}" })
                    })
                })
            })
        })
        remember(buildJsonObject {
            put("role", "tool")
            put("tool_call_id", call.id)
            put("name", call.name)
            put("content", output.json)
        })
    }

    private fun message(role: String, text: String) = buildJsonObject {
        put("role", role)
        put("content", text)
    }

    private class UnsafeAnswer : Exception()

    private companion object {
        const val MAX_ROUNDS = 4
        const val MAX_MESSAGES = 30
        const val MAX_WAIT = 20.0
    }
}
