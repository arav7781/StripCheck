package com.stripcheck.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.stripcheck.app.data.groq.GroqClient
import com.stripcheck.app.data.sayback.Agents
import java.io.File

/** Speech to text: Whisper with the user's Groq key or on StripCheck's server, the phone's own recognizer otherwise. */
class Transcriber(private val context: Context, private val groq: GroqClient, private val agents: Agents, private val hasKey: () -> Boolean) {
    private var recognizer: SpeechRecognizer? = null

    suspend fun transcribe(audio: File, hindi: Boolean): String =
        if (hasKey()) groq.transcribe(audio, if (hindi) "hi" else "en") else agents.transcribe(audio, hindi)

    fun canTranscribe() = hasKey() || agents.ready.value

    fun canListenOffline() = SpeechRecognizer.isRecognitionAvailable(context)

    /** Listens with the phone's recognizer. [onText] gets null when nothing was understood. Call on the main thread. */
    fun listen(hindi: Boolean, onText: (String?) -> Unit) {
        cancelListening()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) = finish(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
                override fun onError(error: Int) = finish(null)
                private fun finish(text: String?) {
                    cancelListening()
                    onText(text)
                }
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (hindi) "hi-IN" else "en-IN")
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true),
            )
        }
    }

    fun stopListening() {
        recognizer?.stopListening()
    }

    fun cancelListening() {
        recognizer?.destroy()
        recognizer = null
    }
}
