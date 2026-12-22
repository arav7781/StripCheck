package com.stripcheck.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.ui.AppRoot
import kotlinx.coroutines.flow.MutableStateFlow

/** AppCompatActivity, because AppCompat applies the language chosen in Settings. */
@OptIn(ExperimentalComposeUiApi::class)
class MainActivity : AppCompatActivity() {
    private val link = MutableStateFlow<ResultRoute?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Dark icons on the ivory pages. The scanner switches them to light ones for itself.
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        if (savedInstanceState == null) link.value = resultFrom(intent)

        val reduced = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        // With animations removed, Compose jumps to every end state. The app shows 150 ms crossfades instead,
        // so it then runs its own clock at normal speed and leaves out all movement.
        val clock = if (reduced) window.decorView.createLifecycleAwareWindowRecomposer(NormalSpeed, lifecycle) else null
        setContent(clock) { AppRoot((application as StripCheckApp).container, reduced, link) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        resultFrom(intent)?.let { link.value = it }
    }

    /** stripcheck://result/{batch}?saved={id}, as sent by a warning notification. */
    private fun resultFrom(intent: Intent?): ResultRoute? {
        val uri: Uri = intent?.data ?: return null
        if (uri.scheme != "stripcheck" || uri.host != "result") return null
        val batch = uri.lastPathSegment?.take(40)?.takeIf { it.isNotBlank() } ?: return null
        return ResultRoute(batch = batch, savedId = uri.getQueryParameter("saved")?.toLongOrNull() ?: 0)
    }

    private object NormalSpeed : MotionDurationScale {
        override val scaleFactor = 1f
    }
}
