package com.stripcheck.app.ui.screens

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stripcheck.app.AppContainer
import com.stripcheck.app.BuildConfig
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.CheckResult
import com.stripcheck.app.data.groq.ChatEngine
import com.stripcheck.app.data.groq.ChatEvent
import com.stripcheck.app.data.groq.Prompts
import com.stripcheck.app.data.groq.ToolCall
import com.stripcheck.app.data.groq.ToolOutput
import com.stripcheck.app.data.groq.ToolRunner
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.ml.StripFields
import com.stripcheck.app.nav.query
import com.stripcheck.app.ui.isHindi
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.voice.VoiceRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate

sealed interface ChatItem {
    val id: Int
}

data class Question(override val id: Int, val text: String, val photo: String?) : ChatItem

class Answer(override val id: Int) : ChatItem {
    enum class Step { WAITING, CHECKING, WRITING, DONE }

    var text by mutableStateOf("")
    var step by mutableStateOf(Step.WAITING)
    var error by mutableStateOf<ChatEvent.Reason?>(null)

    /** Look-ups behind this answer. Their cards come from the table, not from the model's words. */
    val checks = mutableStateListOf<CheckResult>()
}

enum class Voice { IDLE, RECORDING, LISTENING, WRITING }

/** Kept by the activity, so the conversation survives rotation and tab changes. */
class ChatViewModel(private val app: AppContainer) : ViewModel() {
    val capture = StripCapture(app.photos, viewModelScope)
    val items = mutableStateListOf<ChatItem>()
    var draft by mutableStateOf("")
        private set

    /** True for the moment between hearing a voice note and sending it. */
    var heard by mutableStateOf(false)
        private set
    var voice by mutableStateOf(Voice.IDLE)
        private set
    var voiceFailed by mutableStateOf(false)
        private set
    var answering by mutableStateOf(false)
        private set

    private val recorder = VoiceRecorder(app.context, viewModelScope)
    val levels = recorder.levels

    private val engine = ChatEngine(
        app.groq, app.tools,
        { Prompts.system(if (app.words.isHindi) "Hindi (Devanagari)" else "English", LocalDate.now(), app.alerts.coverageNow().describe()) },
        { if (BuildConfig.DEBUG) android.util.Log.d("StripCheck", it) },
    )
    private var reply: Job? = null
    private var autoSend: Job? = null
    private var nextId = 0
    private val shown = mutableSetOf<Int>()

    init {
        viewModelScope.launch {
            app.askSaathi.collect { query ->
                if (query != null) {
                    app.askSaathi.value = null
                    askAbout(listOf(query), null)
                }
            }
        }
    }

    /** True the first time a message is drawn, so it plays its entrance only once. */
    fun isNew(item: ChatItem) = shown.add(item.id)

    fun type(text: String) {
        keepEditing()
        draft = text
        voiceFailed = false
    }

    /** The user tapped the field: do not send what was heard by itself. */
    fun keepEditing() {
        autoSend?.cancel()
        heard = false
    }

    fun sendDraft() = send(draft)

    fun send(text: String) {
        val question = text.trim()
        if (question.isEmpty() || answering) return
        keepEditing()
        draft = ""
        ask(question, null, emptyList())
    }

    /** The user confirmed what a photo shows. The app looks the batches up itself and hands the results to the model. */
    fun confirmed(items: List<StripFields>, photo: String?) = askAbout(items.map { it.query() }, photo)

    private fun askAbout(queries: List<BatchQuery>, photo: String?) {
        val names = queries.joinToString("\n") { q ->
            listOf(q.brand.ifBlank { q.product }, app.words.getString(R.string.batch_is, q.batch)).filter { it.isNotBlank() }.joinToString(", ")
        }
        ask(app.words.getString(R.string.check_this, names), photo, queries)
    }

    private fun ask(text: String, photo: String?, queries: List<BatchQuery>) {
        val before = reply
        items += Question(nextId++, text, photo)
        val answer = Answer(nextId++).also { items += it }
        answering = true
        reply = viewModelScope.launch {
            before?.join()
            answering = true
            stream(answer, text, queries)
            answering = false
        }
    }

    private suspend fun stream(answer: Answer, text: String, queries: List<BatchQuery>) = coroutineScope {
        val pending = StringBuilder()
        fun flush() {
            if (pending.isEmpty()) return
            answer.text += pending
            answer.step = Answer.Step.WRITING
            pending.clear()
        }
        val ticker = launch {
            while (true) {
                delay(Motion.STREAM_BATCH_MS)
                flush()
            }
        }
        try {
            engine.reply(text, queries.mapIndexed { i, query -> lookUp(i, query) }).collect { event ->
                when (event) {
                    is ChatEvent.Token -> pending.append(event.text)
                    is ChatEvent.ToolStarted -> { flush(); answer.step = Answer.Step.CHECKING }
                    is ChatEvent.ToolResult -> { event.check?.let { answer.checks += it }; answer.step = Answer.Step.WAITING }
                    is ChatEvent.Replaced -> { pending.clear(); answer.text = event.text }
                    is ChatEvent.Error -> answer.error = event.reason
                    ChatEvent.Done -> Unit
                }
            }
        } catch (e: CancellationException) {
            flush()
            engine.rememberStopped(answer.text)
            throw e
        } finally {
            flush()
            ticker.cancel()
            answer.step = Answer.Step.DONE
        }
    }

    private suspend fun lookUp(index: Int, query: BatchQuery): Pair<ToolCall, ToolOutput> {
        val result = app.alerts.check(query)
        val arguments = buildJsonObject {
            put("batch", query.batch)
            put("product", query.brand.ifBlank { query.product })
            put("maker", query.maker)
        }
        return ToolCall("app_${nextId}_$index", ToolRunner.SEARCH_BATCH, arguments.toString()) to ToolOutput(ToolRunner.describe(result).toString(), result)
    }

    fun stop() {
        reply?.cancel()
        answering = false
    }

    fun retry(answer: Answer) {
        val question = items.getOrNull(items.indexOf(answer) - 1) as? Question ?: return
        val queries = answer.checks.map { it.query }
        items.remove(answer)
        items.remove(question)
        ask(question.text, question.photo, queries)
    }

    fun clear() {
        stop()
        engine.clear()
        items.clear()
        app.speaker.stop()
    }

    fun attach(photo: Uri) = capture.read(photo)

    // Voice

    fun startVoice() {
        if (voice != Voice.IDLE || answering) return
        keepEditing()
        voiceFailed = false
        app.speaker.stop()
        if (app.isOnline() && app.keys.key.value.isNotBlank()) {
            if (recorder.start(onLimit = ::finishVoice)) voice = Voice.RECORDING else voiceFailed = true
        } else if (app.transcriber.canListenOffline()) {
            voice = Voice.LISTENING
            app.transcriber.listen(app.words.isHindi, ::hear)
        } else voiceFailed = true
    }

    fun finishVoice() {
        when (voice) {
            Voice.RECORDING -> {
                val file = recorder.finish()
                if (file == null) {
                    voice = Voice.IDLE
                    voiceFailed = true
                    return
                }
                voice = Voice.WRITING
                viewModelScope.launch {
                    val text = try {
                        app.transcriber.transcribe(file, app.words.isHindi)
                    } catch (e: java.io.IOException) {
                        null
                    } finally {
                        file.delete()
                    }
                    hear(text)
                }
            }
            Voice.LISTENING -> {
                voice = Voice.WRITING
                app.transcriber.stopListening()
            }
            else -> Unit
        }
    }

    fun cancelVoice() {
        recorder.cancel()
        app.transcriber.cancelListening()
        voice = Voice.IDLE
    }

    private fun hear(text: String?) {
        voice = Voice.IDLE
        if (text.isNullOrBlank()) {
            voiceFailed = true
            return
        }
        draft = text
        heard = true
        autoSend = viewModelScope.launch {
            delay(1500)
            heard = false
            send(draft)
        }
    }

    override fun onCleared() {
        cancelVoice()
        app.speaker.stop()
    }
}
