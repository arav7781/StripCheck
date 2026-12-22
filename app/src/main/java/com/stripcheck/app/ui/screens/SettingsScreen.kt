package com.stripcheck.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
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
import com.stripcheck.app.ui.components.AppIcon
import com.stripcheck.app.ui.components.AppSheet
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.Group
import com.stripcheck.app.ui.components.IPC_HELPLINE
import com.stripcheck.app.ui.components.InputField
import com.stripcheck.app.ui.components.ListRow
import com.stripcheck.app.ui.components.Page
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.components.SegmentedControl
import com.stripcheck.app.ui.components.dial
import com.stripcheck.app.ui.coverageText
import com.stripcheck.app.ui.isHindi
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.failed
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.words
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(app: AppContainer, openKey: Boolean, onKeyOpened: () -> Unit, onAlerts: () -> Unit) {
    val settings by app.settings.settings.collectAsStateWithLifecycle(Settings())
    val coverage by app.alerts.coverage.collectAsStateWithLifecycle(Coverage(emptyList(), emptyList(), 0))
    val key by app.keys.key.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = words
    var editKey by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openKey) {
        if (openKey) {
            editKey = true
            onKeyOpened()
        }
    }
    Page(stringResource(R.string.tab_settings)) {
        item("language") { Group(stringResource(R.string.language)) { LanguagePicker(Modifier.padding(12.dp).fillMaxWidth()) } }
        item("saathi") {
            Group(stringResource(R.string.saathi), note = stringResource(R.string.key_note)) {
                ListRow(
                    stringResource(R.string.groq_key), subtitle = stringResource(if (key.isBlank()) R.string.key_missing else R.string.key_present),
                    icon = R.drawable.ic_key, onClick = { editKey = true },
                )
            }
        }
        item("feel") {
            Group {
                SwitchRow(R.drawable.ic_vibration, stringResource(R.string.haptics), null, settings.haptics) { on -> app.scope.launch { app.settings.setHaptics(on) } }
            }
        }
        item("data") {
            Group(stringResource(R.string.about_data)) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.about_data_text), style = MaterialTheme.typography.subhead)
                    Text(stringResource(R.string.sampling_note), style = MaterialTheme.typography.subhead)
                    Text(context.coverageText(coverage), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
                }
                RowDivider()
                ListRow(stringResource(R.string.alerts_title), subtitle = stringResource(R.string.rows_count, coverage.rows), icon = R.drawable.ic_calendar_month, onClick = onAlerts)
            }
        }
        item("help") {
            Group(stringResource(R.string.help), note = stringResource(R.string.emergency_note)) {
                ListRow(stringResource(R.string.call_helpline), subtitle = stringResource(R.string.helpline_number), icon = R.drawable.ic_call, onClick = { context.dial(IPC_HELPLINE) }, chevron = false)
            }
        }
        item("demo") {
            Group(note = stringResource(R.string.demo_note)) {
                SwitchRow(R.drawable.ic_science, stringResource(R.string.demo_mode), null, settings.demoMode) { on ->
                    app.scope.launch { if (on) app.updates.startDemo() else app.updates.stopDemo() }
                }
            }
        }
        item("version") {
            Text(
                stringResource(R.string.version, BuildConfig.VERSION_NAME) + "\n" + stringResource(R.string.not_official),
                Modifier.padding(horizontal = 32.dp, vertical = 8.dp), MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote,
            )
        }
    }
    AppSheet(editKey, { editKey = false }, stringResource(R.string.groq_key)) {
        KeyForm(app) { editKey = false }
        if (key.isNotBlank() && key != BuildConfig.GROQ_API_KEY) {
            AppButton(stringResource(R.string.clear_key), { scope.launch { app.keys.clear() }; editKey = false }, Modifier.fillMaxWidth(), ButtonKind.DESTRUCTIVE, R.drawable.ic_delete)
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

@Composable
private fun SwitchRow(icon: Int, title: String, subtitle: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = LocalHaptics.current
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { haptics.tick(); onChange(it) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        AppIcon(icon, null, size = 20.dp, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.body)
            if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        }
        Switch(on, null)
    }
}

private enum class KeyTest { NONE, BUSY, WORKS, REFUSED, UNREACHABLE }

/** Paste, test and keep the Groq key. Used in onboarding and Settings. */
@Composable
fun KeyForm(app: AppContainer, onSaved: () -> Unit) {
    val context = words
    val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf("") }
    var test by remember { mutableStateOf(KeyTest.NONE) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InputField(
            typed, { typed = it; test = KeyTest.NONE }, stringResource(R.string.paste_key), secret = true, hint = "gsk_",
            keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        )
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            AppButton(stringResource(R.string.paste), { context.pasted()?.let { typed = it; test = KeyTest.NONE } }, Modifier.weight(1f), ButtonKind.TINTED, R.drawable.ic_content_paste)
            AppButton(stringResource(R.string.test_key), {
                test = KeyTest.BUSY
                scope.launch {
                    test = try {
                        app.groq.models(typed.trim())
                        app.keys.save(typed)
                        app.photos.checkVisionModel()
                        KeyTest.WORKS
                    } catch (e: GroqException) {
                        if (e.code == 401 || e.code == 403) KeyTest.REFUSED else KeyTest.UNREACHABLE
                    } catch (e: java.io.IOException) {
                        KeyTest.UNREACHABLE
                    }
                }
            }, Modifier.weight(1f), enabled = typed.isNotBlank(), busy = test == KeyTest.BUSY)
        }
        val message = when (test) {
            KeyTest.WORKS -> R.string.key_works
            KeyTest.REFUSED -> R.string.key_refused
            KeyTest.UNREACHABLE -> R.string.key_unreachable
            else -> null
        }
        if (message != null) Row(
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            val works = test == KeyTest.WORKS
            val color = if (works) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.failed
            AppIcon(if (works) R.drawable.ic_check else R.drawable.ic_error, null, size = 20.dp, tint = color)
            Text(stringResource(message), style = MaterialTheme.typography.subhead)
        }
        if (test == KeyTest.WORKS) AppButton(stringResource(R.string.done), onSaved, Modifier.fillMaxWidth())
        if (test == KeyTest.UNREACHABLE) AppButton(stringResource(R.string.save_anyway), { app.keys.save(typed); onSaved() }, Modifier.fillMaxWidth(), ButtonKind.TINTED)
    }
}

private fun Context.pasted(): String? =
    getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
