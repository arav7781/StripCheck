package com.stripcheck.app.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Records a voice note while the button is held. [levels] feeds the waveform, one value (0 to 1) every 50 ms. */
class VoiceRecorder(private val context: Context, private val scope: CoroutineScope) {
    private var recorder: MediaRecorder? = null
    private var meter: Job? = null
    private var startedAt = 0L
    private val file get() = File(context.cacheDir, "voice.m4a")

    private val _levels = MutableStateFlow<List<Float>>(emptyList())
    val levels: StateFlow<List<Float>> = _levels

    /** Returns false when the microphone is not available. [onLimit] runs after 60 seconds. */
    fun start(onLimit: () -> Unit): Boolean {
        cancel()
        val next = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        val ready = runCatching {
            next.setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            next.setAudioChannels(1)
            next.setAudioSamplingRate(16_000)
            next.setAudioEncodingBitRate(64_000)
            next.setOutputFile(file.path)
            next.prepare()
            next.start()
        }.isSuccess
        if (!ready) {
            next.release()
            return false
        }
        recorder = next
        startedAt = System.currentTimeMillis()
        meter = scope.launch {
            while (true) {
                delay(50)
                val level = runCatching { next.maxAmplitude }.getOrDefault(0) / 32767f
                _levels.value = (_levels.value + kotlin.math.sqrt(level)).takeLast(MAX_BARS)
                if (System.currentTimeMillis() - startedAt >= LIMIT_MS) {
                    onLimit()
                    break
                }
            }
        }
        return true
    }

    /** The recording, or null when the button was only tapped. */
    fun finish(): File? {
        val long = System.currentTimeMillis() - startedAt >= MIN_MS
        val stopped = stop()
        return file.takeIf { long && stopped && it.length() > 0 }
    }

    fun cancel() {
        if (recorder != null) stop()
        file.delete()
    }

    private fun stop(): Boolean {
        meter?.cancel()
        _levels.value = emptyList()
        val current = recorder ?: return false
        recorder = null
        return runCatching { current.stop() }.isSuccess.also { current.release() }
    }

    private companion object {
        const val LIMIT_MS = 60_000L
        const val MIN_MS = 500L
        const val MAX_BARS = 48
    }
}
