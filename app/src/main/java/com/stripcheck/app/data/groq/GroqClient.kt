package com.stripcheck.app.data.groq

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class GroqException(val code: Int, message: String, val retryAfterSeconds: Double? = null) : IOException(message)

/** Groq's OpenAI-compatible API. The key is asked for on every call, so a new one works at once. */
class GroqClient(
    private val baseUrl: String = "https://api.groq.com/openai/v1",
    private val key: () -> String,
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** The raw lines of a streamed reply. Stopping the collector cancels the request. */
    fun stream(body: JsonObject): Flow<String> = callbackFlow {
        val call = http.newCall(post("chat/completions", body.toString().toRequestBody(JSON)))
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                close(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val problem = runCatching {
                    response.use {
                        if (!it.isSuccessful) throw it.failure()
                        val source = it.body.source()
                        while (true) {
                            val line = source.readUtf8Line() ?: break
                            if (trySendBlocking(line).isFailure) break
                        }
                    }
                }.exceptionOrNull()
                close(problem)
            }
        })
        awaitClose { call.cancel() }
    }

    /** One complete, non-streamed answer. */
    suspend fun complete(body: JsonObject, timeoutSeconds: Long): String {
        val client = http.newBuilder().callTimeout(timeoutSeconds, TimeUnit.SECONDS).build()
        val reply = client.newCall(post("chat/completions", body.toString().toRequestBody(JSON))).await()
        val choice = (Json.parseToJsonElement(reply).asObject()?.get("choices") as? JsonArray)?.firstOrNull().asObject()
        return choice?.get("message").asObject()?.text("content").orEmpty()
    }

    /** The IDs of the models this key can use. Also serves as the key test. */
    suspend fun models(withKey: String = key()): Set<String> {
        val request = Request.Builder().url("$baseUrl/models").header("Authorization", "Bearer $withKey").build()
        val reply = http.newBuilder().callTimeout(15, TimeUnit.SECONDS).build().newCall(request).await()
        val data = Json.parseToJsonElement(reply).asObject()?.get("data") as? JsonArray
        return data.orEmpty().mapNotNull { it.asObject()?.text("id") }.toSet()
    }

    /** [language] is "hi" or "en". */
    suspend fun transcribe(audio: File, language: String): String {
        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("model", GroqModels.SPEECH)
            .addFormDataPart("language", language)
            .addFormDataPart("response_format", "json")
            .addFormDataPart("file", "voice.m4a", audio.asRequestBody("audio/mp4".toMediaType()))
            .build()
        val reply = http.newCall(post("audio/transcriptions", form)).await()
        return Json.parseToJsonElement(reply).asObject()?.text("text").orEmpty().trim()
    }

    private fun post(path: String, body: RequestBody) = Request.Builder()
        .url("$baseUrl/$path").header("Authorization", "Bearer ${key()}").post(body).build()

    private suspend fun Call.await(): String = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { cancel() }
            enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching { response.use { if (it.isSuccessful) it.body.string() else throw it.failure() } }
                    if (continuation.isActive) result.fold(continuation::resume, continuation::resumeWithException)
                }
            })
        }
    }

    private fun Response.failure() =
        GroqException(code, runCatching { body.string() }.getOrDefault("").take(500), header("retry-after")?.toDoubleOrNull())

    private companion object {
        val JSON = "application/json".toMediaType()
    }
}
