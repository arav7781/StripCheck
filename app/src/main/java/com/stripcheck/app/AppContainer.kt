package com.stripcheck.app

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.ContextCompat
import com.stripcheck.app.data.alerts.AlertRepository
import com.stripcheck.app.data.alerts.AlertUpdateWorker
import com.stripcheck.app.data.alerts.AlertUpdates
import com.stripcheck.app.data.alerts.AlertWatch
import com.stripcheck.app.data.alerts.CheckResult
import com.stripcheck.app.data.alerts.DataSource
import com.stripcheck.app.data.alerts.NameSearch
import com.stripcheck.app.data.db.AppDatabase
import com.stripcheck.app.data.groq.AlertLookup
import com.stripcheck.app.data.groq.GroqClient
import com.stripcheck.app.data.groq.ToolRunner
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.data.pulse.Pulse
import com.stripcheck.app.data.sayback.Agents
import com.stripcheck.app.data.settings.KeyStore
import com.stripcheck.app.data.settings.SettingsStore
import com.stripcheck.app.ml.PhotoReader
import com.stripcheck.app.ml.PulseCamera
import com.stripcheck.app.ml.PulseSource
import com.stripcheck.app.voice.Speaker
import com.stripcheck.app.voice.Transcriber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/** The app's long-lived objects, made once and passed by hand. */
class AppContainer(private val app: Application) {
    val context: Context get() = app
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsStore(app)
    val keys = KeyStore(app)
    val db by lazy { AppDatabase.open(app) }
    val alerts by lazy { AlertRepository(app, db) }
    val notifier = Notifier(app)
    val groq by lazy { GroqClient(groqUrl) { keys.key.value } }
    val photos by lazy { PhotoReader(app, groq, { keys.key.value.isNotBlank() }, ::isOnline) }
    val agents by lazy { Agents(http, agentsUrl) }
    val transcriber by lazy { Transcriber(app, groq, agents) { keys.key.value.isNotBlank() } }
    val speaker = Speaker(app)
    val watch by lazy { AlertWatch(alerts, db.cabinet(), notifier::warn) }
    val updates by lazy { AlertUpdates(alerts, watch, DataSource(http), db.cabinet(), settings) }
    val tools by lazy {
        ToolRunner(object : AlertLookup {
            override suspend fun batch(query: BatchQuery): CheckResult = alerts.check(query)
            override suspend fun names(text: String, from: String?, to: String?): NameSearch = alerts.searchNames(text, from, to)
        })
    }

    /** Text in the language chosen in the app, for places without a screen. */
    val words: Context get() = ContextCompat.getContextForLanguage(app)
    val mainExecutor: Executor get() = ContextCompat.getMainExecutor(app)

    /** Turns the daily look for new lists on or off. */
    fun setWatch(on: Boolean) {
        scope.launch {
            settings.setWatch(on)
            AlertUpdateWorker.schedule(app, on)
        }
    }

    /** A checked medicine that the Result screen passed to the chat ("Ask Batch Buddy"). */
    val askBuddy = MutableStateFlow<BatchQuery?>(null)

    /** The last pulse, for the page that is shown to the pharmacist. It is only kept in memory. */
    val pulse = MutableStateFlow<Pulse?>(null)

    private val http = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build()
    private val network = app.getSystemService(ConnectivityManager::class.java)

    fun isOnline(): Boolean = network.getNetworkCapabilities(network.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

    companion object {
        /** Tests point these at a local server before the app starts. */
        var groqUrl = "https://api.groq.com/openai/v1"
        var agentsUrl = BuildConfig.AGENTS_URL

        /** An emulator has no flash and nobody's finger, so the tests bring one. */
        var pulseSource: (Context) -> PulseSource = { PulseCamera(it) }
    }
}
