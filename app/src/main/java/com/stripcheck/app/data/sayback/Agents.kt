package com.stripcheck.app.data.sayback

import com.stripcheck.app.data.groq.asObject
import com.stripcheck.app.data.groq.jsonIn
import com.stripcheck.app.data.groq.text
import java.io.File
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** What the agents have sent so far. A part is null while its agent works, and stays null when it did not answer. */
data class Notes(val habits: List<Said>? = null, val print: String? = null, val doubts: Set<Habit>? = null) {
    /** Adds one line of the server's answer. A line that makes no sense changes nothing. */
    operator fun plus(line: String): Notes {
        val note = jsonIn(line)?.takeIf { (it["done"] as? JsonPrimitive)?.booleanOrNull == true } ?: return this
        return when (note.text("agent")) {
            "listener" -> copy(
                habits = (note["habits"] as? JsonArray).orEmpty().mapNotNull { element ->
                    val item = element.asObject() ?: return@mapNotNull null
                    Said(habit(item.text("habit")) ?: return@mapNotNull null, item.text("quote").orEmpty(), certain = false)
                },
            )
            "reader" -> copy(print = note["print"].asObject()?.let { "${it.text("name").orEmpty()}\n${it.text("advice").orEmpty()}".trim() })
            "doubter" -> copy(doubts = (note["doubts"] as? JsonArray).orEmpty().mapNotNullTo(mutableSetOf()) { habit((it as? JsonPrimitive)?.contentOrNull) })
            else -> this
        }
    }

    private fun habit(name: String?) = Habit.entries.find { it.name == name }
}

/**
 * Three agents on StripCheck's own server, whose code is in the folder "server". The Listener gets only the words and the Reader only
 * the photo. The Doubter looks for a harmless meaning. The app calls them only when the user has agreed to it.
 */
class Agents(http: OkHttpClient, baseUrl: String) {
    private val base = baseUrl.trimEnd('/')

    // One agent may need some seconds, and the Doubter starts after the others.
    private val http = http.newBuilder().readTimeout(25, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS).build()
    private val awake = MutableStateFlow(false)

    /** True once the server has answered. */
    val ready: StateFlow<Boolean> = awake.asStateFlow()

    /** Asks until the server answers. It sleeps when nobody has used it for two days, and then needs up to a minute. */
    suspend fun wake() {
        while (!awake.value) {
            awake.value = try {
                withContext(Dispatchers.IO) { send(Request.Builder().url("$base/health")) { "true" in jsonIn(it.body.string())?.text("ready").orEmpty() } }
            } catch (_: IOException) {
                false
            }
            if (!awake.value) delay(5000)
        }
    }

    fun rest() {
        awake.value = false
    }

    /** The notes grow with each agent that is done. */
    fun ask(words: String, heard: List<Said>, photo: File?): Flow<Notes> = flow {
        val jpeg = photo?.takeIf { it.length() in 1..MAX_PHOTO }?.readBytes()
        val body = buildJsonObject {
            put("words", words.take(MAX_WORDS))
            put("heard", buildJsonArray { heard.forEach { add(buildJsonObject { put("habit", it.habit.name); put("quote", it.quote.take(200)) }) } })
            if (jpeg != null) put("photo", Base64.getEncoder().encodeToString(jpeg))
        }
        send(post("say-back", body.toString().toRequestBody("application/json".toMediaType()))) { response ->
            val lines = response.body.source()
            var notes = Notes()
            while (true) {
                notes += lines.readUtf8Line() ?: break
                emit(notes)
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun transcribe(recording: File, hindi: Boolean): String {
        val request = post("transcribe?language=${if (hindi) "hi" else "en"}", recording.asRequestBody("audio/mp4".toMediaType()))
        return withContext(Dispatchers.IO) { send(request) { jsonIn(it.body.string())?.text("text") } }.orEmpty().trim()
    }

    private fun post(path: String, body: RequestBody) = Request.Builder().url("$base/v1/$path").post(body)

    private inline fun <T> send(request: Request.Builder, read: (Response) -> T): T =
        http.newCall(request.build()).execute().use { if (it.isSuccessful) read(it) else throw IOException("HTTP ${it.code}") }

    private companion object {
        const val MAX_WORDS = 1200
        const val MAX_PHOTO = 2_000_000L
    }
}
