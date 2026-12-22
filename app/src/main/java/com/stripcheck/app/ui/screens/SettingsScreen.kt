package com.stripcheck.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stripcheck.app.AppContainer
import com.stripcheck.app.BuildConfig
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.Coverage
import com.stripcheck.app.data.groq.GroqException
import com.stripcheck.app.data.settings.Settings
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.AppCard
import com.stripcheck.app.ui.components.AppIcon
import com.stripcheck.app.ui.components.Backdrop
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.Group
import com.stripcheck.app.ui.components.IPC_HELPLINE
import com.stripcheck.app.ui.components.InputField
import com.stripcheck.app.ui.components.ListRow
import com.stripcheck.app.ui.components.Page
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.components.SegmentedControl
import com.stripcheck.app.ui.components.SwitchRow
import com.stripcheck.app.ui.components.dial
import com.stripcheck.app.ui.components.glass
import com.stripcheck.app.ui.components.pressable
import com.stripcheck.app.ui.coverageText
import com.stripcheck.app.ui.isHindi
import com.stripcheck.app.ui.language
import com.stripcheck.app.ui.theme.failed
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.serif
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.words
import kotlinx.coroutines.launch
import java.text.NumberFormat

/** Where the key card is in the list below, for [showKey]. */
private const val KEY_CARD = 3

@Composable
fun SettingsScreen(app: AppContainer, showKey: Boolean, onBack: () -> Unit, onAlerts: () -> Unit) {
    val settings by app.settings.settings.collectAsStateWithLifecycle(Settings())
    val coverage by app.alerts.coverage.collectAsStateWithLifecycle(Coverage(emptyList(), emptyList(), 0))
    val notify = rememberNotifications()
    val context = words
    val list = rememberLazyListState()
    LaunchedEffect(showKey) { if (showKey) list.animateScrollToItem(KEY_CARD) }
    Page(Backdrop.SETTINGS, stringResource(R.string.settings), onBack = onBack, list = list) {
        item("language") {
            AppCard {
                Text(stringResource(R.string.language), Modifier.padding(bottom = 10.dp).semantics { heading() }, style = MaterialTheme.typography.headline)
                LanguagePicker(Modifier.fillMaxWidth())
            }
        }
        item("switches") {
            AppCard(padding = 0.dp) {
                SwitchRow(stringResource(R.string.daily_watch), stringResource(R.string.daily_watch_text), settings.watch) { on ->
                    app.setWatch(on)
                    if (on) notify {}
                }
                SwitchRow(stringResource(R.string.demo_mode), stringResource(R.string.demo_note), settings.demoMode) { on ->
                    app.scope.launch { if (on) app.updates.startDemo() else app.updates.stopDemo() }
                }
                SwitchRow(stringResource(R.string.haptics), null, settings.haptics) { on -> app.scope.launch { app.settings.setHaptics(on) } }
            }
        }
        item("key") { AppCard { KeyForm(app) } }
        item("lists") {
            Row(
                Modifier.fillMaxWidth().pressable(onClick = onAlerts).glass().padding(horizontal = 18.dp, vertical = 14.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.lists_on_phone), style = MaterialTheme.typography.headline)
                    Text(context.coverageText(coverage), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
                }
                Text(stringResource(R.string.rows_total, NumberFormat.getIntegerInstance(context.language).format(coverage.rows)), style = MaterialTheme.typography.serif)
            }
        }
        item("help") {
            Group(note = stringResource(R.string.emergency_note)) {
                ListRow(
                    stringResource(R.string.call_helpline), subtitle = stringResource(R.string.helpline_number), icon = R.drawable.ln_phone,
                    onClick = { context.dial(IPC_HELPLINE) }, end = null,
                )
            }
        }
        item("about") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
                for (line in listOf(stringResource(R.string.not_official), stringResource(R.string.about_data_text), stringResource(R.string.version, BuildConfig.VERSION_NAME))) {
                    Text(line, color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
                }
            }
        }
    }
}

@Composable
fun LanguagePicker(modifier: Modifier = Modifier) {
    val hindi = words.isHindi
    // Each language is written in its own script, so it can be found from the other one.
    SegmentedControl(listOf("en" to stringResource(R.string.language_en), "hi" to stringResource(R.string.language_hi)), if (hindi) "hi" else "en", {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(it))
    }, modifier)
}

private enum class KeyTest { NONE, BUSY, WORKS, REFUSED, UNREACHABLE }

/** Paste, test and keep the Groq key. Used in onboarding and Settings. */
@Composable
fun KeyForm(app: AppContainer) {
    val context = words
    val scope = rememberCoroutineScope()
    val key by app.keys.key.collectAsStateWithLifecycle()
    var typed by remember { mutableStateOf("") }
    var test by remember { mutableStateOf(KeyTest.NONE) }
    var change by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.groq_key), Modifier.semantics { heading() }, style = MaterialTheme.typography.headline)
        if (key.isNotBlank() && !change) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                AppIcon(R.drawable.ln_check, null, size = 20.dp)
                Text(stringResource(if (test == KeyTest.WORKS) R.string.key_works else R.string.key_present), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.subhead)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                AppButton(stringResource(R.string.change_key), { change = true; typed = ""; test = KeyTest.NONE }, Modifier.weight(1f), ButtonKind.GLASS, R.drawable.ln_pen)
                if (key != BuildConfig.GROQ_API_KEY) AppButton(stringResource(R.string.clear_key), { app.keys.clear() }, Modifier.weight(1f), ButtonKind.DELETE)
            }
        } else {
            InputField(
                typed, { typed = it; test = KeyTest.NONE }, stringResource(R.string.paste_key), secret = true, hint = stringResource(R.string.paste_key), showLabel = false,
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            )
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                AppButton(stringResource(R.string.paste), { context.pasted()?.let { typed = it; test = KeyTest.NONE } }, Modifier.weight(1f), ButtonKind.GLASS, R.drawable.ln_paste)
                AppButton(stringResource(R.string.test_key), {
                    test = KeyTest.BUSY
                    scope.launch {
                        test = try {
                            app.groq.models(typed.trim())
                            app.keys.save(typed)
                            app.photos.checkVisionModel()
                            change = false
                            KeyTest.WORKS
                        } catch (e: GroqException) {
                            if (e.code == 401 || e.code == 403) KeyTest.REFUSED else KeyTest.UNREACHABLE
                        } catch (e: java.io.IOException) {
                            KeyTest.UNREACHABLE
                        }
                    }
                }, Modifier.weight(1f), ButtonKind.GLASS, enabled = typed.isNotBlank(), busy = test == KeyTest.BUSY)
            }
            val problem = when (test) {
                KeyTest.REFUSED -> R.string.key_refused
                KeyTest.UNREACHABLE -> R.string.key_unreachable
                else -> null
            }
            if (problem != null) Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                AppIcon(R.drawable.ln_failed, null, size = 20.dp, tint = MaterialTheme.colorScheme.failed)
                Text(stringResource(problem), style = MaterialTheme.typography.subhead)
            }
            if (test == KeyTest.UNREACHABLE) AppButton(stringResource(R.string.save_anyway), { app.keys.save(typed); change = false }, Modifier.fillMaxWidth(), ButtonKind.GLASS)
        }
        Text(stringResource(R.string.key_note), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
    }
}

private fun Context.pasted(): String? =
    getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
