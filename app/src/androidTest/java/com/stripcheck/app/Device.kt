package com.stripcheck.app

import android.Manifest
import android.app.LocaleManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.LocaleList
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.stripcheck.app.data.db.Member
import kotlinx.coroutines.runBlocking
import java.io.File

/** Puts the installed app into a known state and drives it as a user would. */
class Device(val compose: ComposeTestRule) {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    val app: Context = instrumentation.targetContext.applicationContext
    val container = (app as StripCheckApp).container
    lateinit var scenario: ActivityScenario<MainActivity>

    fun text(id: Int, vararg args: Any): String = ContextCompat.getContextForLanguage(app).getString(id, *args)

    fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }

    fun prepare(onboarded: Boolean = true, key: String = "", agents: Boolean? = false) = runBlocking {
        for (permission in listOfNotNull(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null)) {
            instrumentation.uiAutomation.grantRuntimePermission(app.packageName, permission)
        }
        // On the first launch after an install, AppCompat copies its own (empty) language setting over the system's.
        // Marking that as done keeps a language that a test sets before the first launch.
        app.packageManager.setComponentEnabledSetting(
            ComponentName(app, "androidx.appcompat.app.AppLocalesMetadataHolderService"),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP,
        )
        container.alerts.ensureSeeded()
        container.updates.stopDemo()
        val cabinet = container.db.cabinet()
        cabinet.medicinesNow().forEach { cabinet.delete(it.id) }
        cabinet.membersNow().filter { it.relation != Member.SELF }.forEach { cabinet.deleteMember(it) }
        container.settings.setOnboarded(onboarded)
        container.settings.setAgents(agents)
        container.pulse.value = null
        if (key.isEmpty()) container.keys.clear() else container.keys.save(key)
        app.getSystemService(NotificationManager::class.java).cancelAll()
    }

    fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    /** "hi" or "en". Recreates the open activity, as the Settings switch does. */
    fun language(tag: String) {
        // AppCompat can only pass the language on while an activity is open. The system service always can.
        if (Build.VERSION.SDK_INT >= 33) app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
        else instrumentation.runOnMainSync { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag)) }
        Thread.sleep(1200)
    }

    fun see(text: String, wait: Long = 10_000): SemanticsNodeInteraction {
        compose.waitUntil(wait) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
        return compose.onAllNodesWithText(text, substring = true).onFirst()
    }

    fun see(id: Int, vararg args: Any) = see(text(id, *args))

    /** Scrolls the page until [text] is on screen. Lists only hold the rows near the visible part. */
    fun reveal(text: String): SemanticsNodeInteraction {
        compose.waitUntil(10_000) {
            runCatching { list().performScrollToNode(hasText(text, substring = true)) }.isSuccess
        }
        // It counts as visible under the buttons at the bottom of a page, too. Those would then get the tap.
        val page = list().fetchSemanticsNode().boundsInRoot
        if (see(text).fetchSemanticsNode().boundsInRoot.bottom > page.top + page.height * 0.7f) {
            list().performTouchInput { swipe(center, center.copy(y = center.y - height * 0.35f), 600) }
            compose.waitForIdle()
        }
        return see(text)
    }

    private fun list() = compose.onAllNodes(hasScrollToNodeAction()).onFirst()

    fun reveal(id: Int) = reveal(text(id))

    /** Taps the button or row that says exactly [text], else the first one that contains it. */
    fun tap(text: String) {
        fun nodes(part: Boolean) = compose.onAllNodes(hasText(text, substring = part) and hasClickAction())
        compose.waitUntil(10_000) { nodes(true).fetchSemanticsNodes().isNotEmpty() }
        nodes(nodes(false).fetchSemanticsNodes().isEmpty()).onFirst().performClick()
        compose.waitForIdle()
    }

    fun tap(id: Int) = tap(text(id))

    fun seeIcon(id: Int): SemanticsNodeInteraction {
        val label = text(id)
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }
        return compose.onAllNodesWithContentDescription(label).onFirst()
    }

    fun tapIcon(id: Int) {
        seeIcon(id).performClick()
        compose.waitForIdle()
    }

    /** The colour at the top edge of the screen, where the clock is. */
    fun behindClock(): Int {
        compose.waitForIdle()
        Thread.sleep(700)
        val image = instrumentation.uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
        return image.getPixel(image.width / 2, 4)
    }

    fun notifications() = app.getSystemService(NotificationManager::class.java).activeNotifications.toList()

    /** Saves the whole screen, system bars included. CI collects the folder. */
    fun shot(name: String, wait: Boolean = true) {
        if (wait) {
            compose.waitForIdle()
            Thread.sleep(700)
        }
        val folder = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }
        val image: Bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Log.i("StripCheck", "Picture $name")
    }
}
