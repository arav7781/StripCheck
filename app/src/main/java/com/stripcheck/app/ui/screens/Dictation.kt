package com.stripcheck.app.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.stripcheck.app.AppContainer
import com.stripcheck.app.voice.VoiceRecorder
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

enum class Voice { IDLE, RECORDING, LISTENING, WRITING }

/** Speech to text for one text field: Groq when there is a network and a key, the phone's own recognizer otherwise. */
class Dictation(private val app: AppContainer, private val scope: CoroutineScope, private val onText: (String) -> Unit) {
    var state by mutableStateOf(Voice.IDLE)
        private set
    var failed by mutableStateOf(false)
    private var hindi = false
    private val recorder = VoiceRecorder(app.context, scope)
    val levels = recorder.levels

    fun start(inHindi: Boolean) {
        if (state != Voice.IDLE) return
        failed = false
        hindi = inHindi
        app.speaker.stop()
        if (app.isOnline() && app.keys.key.value.isNotBlank()) {
            if (recorder.start(onLimit = ::finish)) state = Voice.RECORDING else failed = true
        } else if (app.transcriber.canListenOffline()) {
            state = Voice.LISTENING
            app.transcriber.listen(hindi, ::hear)
        } else failed = true
    }

    fun finish() {
        when (state) {
            Voice.RECORDING -> {
                val file = recorder.finish()
                if (file == null) {
                    hear(null)
                    return
                }
                state = Voice.WRITING
                scope.launch {
                    val text = try {
                        app.transcriber.transcribe(file, hindi)
                    } catch (_: IOException) {
                        null
                    } finally {
                        file.delete()
                    }
                    hear(text)
                }
            }
            Voice.LISTENING -> {
                state = Voice.WRITING
                app.transcriber.stopListening()
            }
            else -> Unit
        }
    }

    fun cancel() {
        recorder.cancel()
        app.transcriber.cancelListening()
        state = Voice.IDLE
    }

    private fun hear(text: String?) {
        state = Voice.IDLE
        if (text.isNullOrBlank()) failed = true else onText(text)
    }
}
