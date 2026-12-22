package com.stripcheck.app.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/** Reads answers aloud with the phone's voice, in Hindi when the text is Hindi. */
class Speaker(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: Pair<String, String>? = null

    private val _speaking = MutableStateFlow<String?>(null)

    /** The id passed to [toggle] for the text being read, or null. */
    val speaking: StateFlow<String?> = _speaking

    fun toggle(id: String, text: String) {
        if (_speaking.value == id) return stop()
        stop()
        _speaking.value = id
        if (ready) speak(id, text) else {
            waiting = id to text
            if (tts == null) start()
        }
    }

    fun stop() {
        waiting = null
        tts?.stop()
        _speaking.value = null
    }

    private fun start() {
        tts = TextToSpeech(context) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (!ready) {
                tts = null
                _speaking.value = null
                return@TextToSpeech
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) = ended(utteranceId)
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = ended(utteranceId)
                private fun ended(id: String?) {
                    if (_speaking.value == id) _speaking.value = null
                }
            })
            waiting?.let { (id, text) -> speak(id, text) }
            waiting = null
        }
    }

    private fun speak(id: String, text: String) {
        val hindi = text.any { it in '\u0900'..'\u097F' }
        tts?.language = if (hindi) Locale.forLanguageTag("hi-IN") else Locale.forLanguageTag("en-IN")
        val plain = text.replace("*", "").replace(Regex("https?://\\S+"), "")
        tts?.speak(plain, TextToSpeech.QUEUE_FLUSH, null, id)
    }
}
