package com.stripcheck.app.ui.screens

import android.Manifest
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.stripcheck.app.AppContainer
import com.stripcheck.app.R
import com.stripcheck.app.data.match.TabletForm
import com.stripcheck.app.data.sayback.Finding
import com.stripcheck.app.data.sayback.Habit
import com.stripcheck.app.data.sayback.Notes
import com.stripcheck.app.data.sayback.Print
import com.stripcheck.app.data.sayback.Said
import com.stripcheck.app.data.sayback.SayBack
import com.stripcheck.app.data.sayback.questions
import com.stripcheck.app.nav.NotePage
import com.stripcheck.app.nav.SayBackPage
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.AppIcon
import com.stripcheck.app.ui.components.AppSheet
import com.stripcheck.app.ui.components.Backdrop
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.CareCard
import com.stripcheck.app.ui.components.GlassButton
import com.stripcheck.app.ui.components.Group
import com.stripcheck.app.ui.components.IconDisc
import com.stripcheck.app.ui.components.InputField
import com.stripcheck.app.ui.components.ListRow
import com.stripcheck.app.ui.components.Mark
import com.stripcheck.app.ui.components.Page
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.components.SegmentedControl
import com.stripcheck.app.ui.components.SwitchRow
import com.stripcheck.app.ui.components.Waveform
import com.stripcheck.app.ui.components.clay
import com.stripcheck.app.ui.components.glass
import com.stripcheck.app.ui.components.largeText
import com.stripcheck.app.ui.components.openLink
import com.stripcheck.app.ui.components.pressable
import com.stripcheck.app.ui.components.rememberPermission
import com.stripcheck.app.ui.components.well
import com.stripcheck.app.ui.isHindi
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.Palette
import com.stripcheck.app.ui.theme.batchStyle
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.forText
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.largeTitle
import com.stripcheck.app.ui.theme.notListed
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.serif
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.words
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SayBackViewModel(private val app: AppContainer, private val route: SayBackPage) : ViewModel() {
    enum class Step { TELL, WORKING, ASKING, DONE }

    /** Something only the user can settle. */
    sealed interface Doubt {
        data class Meaning(val said: Said) : Doubt
        data class OnStrip(val mark: String) : Doubt
    }

    /** What one agent found. Null while it works. */
    data class Work(val quote: String? = null)

    var name by mutableStateOf(route.name)
    var spoken by mutableStateOf("")
    var hindi by mutableStateOf(app.words.isHindi)
    var step by mutableStateOf(Step.TELL)
        private set
    var listener by mutableStateOf<Work?>(null)
        private set
    var reader by mutableStateOf<Work?>(null)
        private set
    var doubter by mutableStateOf<Work?>(null)
        private set

    /** False when the app's own word list did the work alone. */
    var withAgents by mutableStateOf(false)
        private set
    var doubts by mutableStateOf<List<Doubt>>(emptyList())
        private set
    var findings by mutableStateOf<List<Finding>>(emptyList())
        private set

    val dictation = Dictation(app, viewModelScope) { spoken = it }

    /** The printed names in the cabinet, to choose from when the page was opened without a strip. */
    val saved = app.db.cabinet().medicines().map { all -> all.map { "${it.product} ${it.brand}".trim() }.filter { it.isNotEmpty() }.distinct().take(5) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Null until the user has been asked. */
    val allowed = app.settings.settings.map { it.agents }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        // Nothing goes to the server before the user has agreed.
        viewModelScope.launch { allowed.collectLatest { if (it == true) app.agents.wake() else app.agents.rest() } }
    }

    private var said = emptyList<Said>()
    private var print = Print(null, null, false, emptyList())
    private var work: Job? = null

    /** [agents] is the answer from the sheet, which may not be in the settings yet. */
    fun compare(agents: Boolean = allowed.value == true) {
        if (spoken.isBlank() || name.isBlank() || step == Step.WORKING) return
        val words = spoken.trim()
        step = Step.WORKING
        listener = null
        reader = null
        doubter = null
        withAgents = false
        work = viewModelScope.launch {
            val own = SayBack.heard(words)
            var notes = Notes()
            coroutineScope {
                val phone = async { route.photo?.let { app.photos.reread(it) }.orEmpty() }
                try {
                    if (agents && agentsReady()) app.agents.ask(words, own, route.photo?.let(::File)).collect {
                        notes = it
                        if (it.habits != null) listener = Work(SayBack.merge(words, it.habits).quotes())
                        if (it.print != null) reader = Work(SayBack.print(name, reader = it.print).mark)
                    }
                } catch (_: IOException) {
                    // What has arrived so far still counts. The word list does the rest.
                }
                print = SayBack.print(name, phone.await(), notes.print.orEmpty())
            }
            withAgents = notes.habits != null
            said = SayBack.doubt(SayBack.merge(words, notes.habits.orEmpty()), notes.doubts.orEmpty())
            listener = Work(said.quotes())
            reader = Work(print.mark)
            doubter = Work(said.filter { !it.certain }.quotes())
            doubts = said.filter { !it.certain }.map { Doubt.Meaning(it) } + listOfNotNull(print.mark?.takeIf { print.unsure && said.isNotEmpty() }?.let { Doubt.OnStrip(it) })
            next()
        }
    }

    /** Waits a moment for a server that is just waking up. */
    private suspend fun agentsReady() =
        app.isOnline() && withTimeoutOrNull(5000) { app.agents.ready.first { it } } == true

    private fun List<Said>.quotes() = takeIf { it.isNotEmpty() }?.joinToString(", ") { it.quote }

    fun allow(agents: Boolean) {
        viewModelScope.launch { app.settings.setAgents(agents) }
    }

    fun answer(yes: Boolean) {
        val doubt = doubts.firstOrNull() ?: return
        when (doubt) {
            is Doubt.Meaning -> said = if (yes) said.map { if (it.habit == doubt.said.habit) it.copy(certain = true) else it } else said.filter { it.habit != doubt.said.habit }
            is Doubt.OnStrip -> print = if (yes) print.copy(unsure = false) else SayBack.print(name)
        }
        // Without a habit left, what the strip says about swallowing it no longer matters.
        doubts = doubts.drop(1).filter { it !is Doubt.OnStrip || said.isNotEmpty() }
        next()
    }

    private fun next() {
        if (doubts.isNotEmpty()) {
            step = Step.ASKING
            return
        }
        findings = SayBack.compare(spoken, said, print)
        step = Step.DONE
    }

    fun again() {
        work?.cancel()
        app.speaker.stop()
        spoken = ""
        step = Step.TELL
    }

    /** Back to the first page with the words still there. */
    fun edit() {
        work?.cancel()
        step = Step.TELL
    }

    /** What was said, and what to ask about it, for the page that the pharmacist sees. */
    fun note() = route.copy(name = name.trim()).note(spoken.trim(), findings.firstNotNullOfOrNull { (it as? Finding.Clash)?.mark }.orEmpty(), findings.questions())

    override fun onCleared() = dictation.cancel()
}

/** "Say it back": the person says how they take a medicine, and the app compares that with the print on the strip. */
@Composable
fun SayBackScreen(app: AppContainer, route: SayBackPage, onBack: () -> Unit, onScan: () -> Unit, onNote: (NotePage) -> Unit) {
    val vm = viewModel(key = route.toString()) { SayBackViewModel(app, route) }
    val speaking by app.speaker.speaking.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val allowed by vm.allowed.collectAsStateWithLifecycle()
    var asking by rememberSaveable { mutableStateOf(false) }
    val aloud = spokenFindings(vm.findings)
    DisposableEffect(Unit) { onDispose { app.speaker.stop() } }
    // Every step starts at the top, where its question or its result is.
    val list = rememberLazyListState()
    LaunchedEffect(vm.step) { list.scrollToItem(0) }
    val telling = vm.step == SayBackViewModel.Step.TELL
    val done = vm.step == SayBackViewModel.Step.DONE
    Page(
        Backdrop.DETAILS, stringResource(R.string.say_title), onBack = { if (telling) onBack() else vm.edit() }, largeTitle = false, list = list,
        actions = {
            if (done) {
                val on = speaking == SPOKEN_BACK
                GlassButton(
                    if (on) R.drawable.ln_stop else R.drawable.ln_speaker, stringResource(if (on) R.string.stop_reading else R.string.read_aloud),
                    { app.speaker.toggle(SPOKEN_BACK, aloud) },
                )
            }
        },
        foot = {
            if (telling) AppButton(stringResource(R.string.say_compare), { if (allowed == null && app.isOnline()) asking = true else vm.compare() }, Modifier.fillMaxWidth(), enabled = vm.spoken.isNotBlank() && vm.name.isNotBlank())
            else if (done) {
                AppButton(stringResource(R.string.note_make), { onNote(vm.note()) }, Modifier.fillMaxWidth(), icon = R.drawable.ln_note)
                AppButton(stringResource(R.string.say_again), vm::again, Modifier.fillMaxWidth(), ButtonKind.GLASS, R.drawable.ln_mic)
            }
        },
    ) {
        if (telling) {
            item("title") {
                Column(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.say_heading), Modifier.semantics { heading() }, style = MaterialTheme.typography.largeTitle)
                    Text(stringResource(R.string.say_intro), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead)
                }
            }
            item("words") { Tell(vm) }
            item("strip") {
                Column(Modifier.fillMaxWidth().glass(AppShapes.panel).padding(horizontal = 16.dp, vertical = 18.dp), Arrangement.spacedBy(12.dp)) {
                    InputField(
                        vm.name, { vm.name = it }, stringResource(R.string.say_strip), hint = stringResource(R.string.say_strip_hint), lines = 3,
                        keyboard = KeyboardOptions(KeyboardCapitalization.Words, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    )
                    if (vm.name.isBlank()) AppButton(stringResource(R.string.scan_strip), onScan, Modifier.fillMaxWidth(), ButtonKind.GLASS, R.drawable.ln_scan)
                }
            }
            if (vm.name.isBlank() && saved.isNotEmpty()) item("saved") {
                Group(stringResource(R.string.say_saved)) {
                    saved.forEachIndexed { i, name ->
                        if (i > 0) RowDivider()
                        ListRow(name, icon = R.drawable.ln_family, onClick = { vm.name = name })
                    }
                }
            }
        } else {
            if (vm.step == SayBackViewModel.Step.ASKING) vm.doubts.firstOrNull()?.let { doubt -> item("doubt-$doubt") { Ask(doubt, vm::answer) } }
            if (done) {
                if (vm.findings.isEmpty()) item("none") { NothingFound(vm.spoken) }
                vm.findings.forEachIndexed { i, finding -> item("finding-$i") { FindingCard(finding) } }
                item("care") { CareCard() }
            }
        }
        item("agents") { AgentsCard(vm, allowed == true) }
    }
    AppSheet(asking, { asking = false }, stringResource(R.string.agents_ask_title)) {
        val answer = { yes: Boolean ->
            asking = false
            vm.allow(yes)
            vm.compare(yes)
        }
        Text(stringResource(R.string.agents_ask_text), style = MaterialTheme.typography.body)
        AppButton(stringResource(R.string.agents_yes), { answer(true) }, Modifier.fillMaxWidth())
        AppButton(stringResource(R.string.agents_no), { answer(false) }, Modifier.fillMaxWidth(), ButtonKind.GLASS)
    }
}

private const val SPOKEN_BACK = "sayback"

/** The microphone, and under it what was heard. The user reads it before anything is compared. */
@Composable
private fun Tell(vm: SayBackViewModel) {
    val haptics = LocalHaptics.current
    val levels by vm.dictation.levels.collectAsStateWithLifecycle()
    val mic = rememberPermission(Manifest.permission.RECORD_AUDIO, R.string.mic_title, R.string.say_mic_reason, R.drawable.ln_mic)
    val state = vm.dictation.state
    val on = state == Voice.RECORDING || state == Voice.LISTENING
    val label = stringResource(if (on) R.string.say_stop else R.string.say_start)
    Column(Modifier.fillMaxWidth().glass(AppShapes.panel).padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        SegmentedControl(listOf(true to stringResource(R.string.language_hi), false to stringResource(R.string.language_en)), vm.hindi, { vm.hindi = it }, Modifier.fillMaxWidth())
        if (state == Voice.WRITING) Mark(size = 84.dp, busy = true)
        else Box(
            Modifier.size(84.dp).semantics { contentDescription = label }.pressable {
                haptics.click()
                if (on) vm.dictation.finish() else mic.ask { vm.dictation.start(vm.hindi) }
            }.clay(),
            Alignment.Center,
        ) { AppIcon(if (on) R.drawable.ln_stop else R.drawable.ln_mic, null, size = 36.dp, tint = Palette.ink) }
        if (state == Voice.RECORDING) Waveform(levels, Palette.rust, Modifier.fillMaxWidth().height(32.dp))
        Text(
            stringResource(if (vm.dictation.failed) R.string.say_failed else if (state == Voice.WRITING) R.string.writing_voice else if (on) R.string.say_stop else R.string.say_start),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead,
        )
        InputField(
            vm.spoken, { vm.spoken = it }, stringResource(R.string.say_words), hint = stringResource(R.string.say_words_hint), lines = 5,
            style = MaterialTheme.typography.body.forText(vm.spoken), note = if (vm.spoken.isBlank()) null else stringResource(R.string.say_check_words),
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
    }
}

@Composable
private fun Ask(doubt: SayBackViewModel.Doubt, onAnswer: (Boolean) -> Unit) {
    val (quote, question, why) = when (doubt) {
        is SayBackViewModel.Doubt.Meaning -> Triple(
            doubt.said.quote,
            stringResource(
                when (doubt.said.habit) {
                    Habit.BREAK -> R.string.ask_break
                    Habit.CRUSH -> R.string.ask_crush
                    Habit.CHEW -> R.string.ask_chew
                    Habit.OPEN -> R.string.ask_open
                },
            ),
            stringResource(R.string.ask_why),
        )
        is SayBackViewModel.Doubt.OnStrip -> Triple(null, stringResource(R.string.ask_mark, doubt.mark), stringResource(R.string.ask_mark_why))
    }
    Column(Modifier.fillMaxWidth().glass(AppShapes.panel).padding(18.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(12.dp)) {
        if (quote != null) Quote(stringResource(R.string.you_said), quote, MaterialTheme.typography.serif, Modifier.fillMaxWidth())
        Text(question, Modifier.semantics { heading() }, style = MaterialTheme.typography.serif)
        Text(why, color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            AppButton(stringResource(R.string.yes), { onAnswer(true) }, Modifier.weight(1f), ButtonKind.GLASS)
            AppButton(stringResource(R.string.no), { onAnswer(false) }, Modifier.weight(1f), ButtonKind.GLASS)
        }
    }
}

/** Someone's exact words, or the exact print. */
@Composable
private fun Quote(label: String, text: String, style: TextStyle, modifier: Modifier) {
    Column(modifier.well(AppShapes.field).heightIn(min = 92.dp).padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(4.dp)) {
        Text(label, color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        Text("“$text”", style = style.forText(text))
    }
}

@Composable
private fun FindingCard(finding: Finding) {
    val context = words
    val (title, text) = finding.words()
    val pair = when (finding) {
        is Finding.Clash -> finding.said.quote to finding.mark
        is Finding.OtherStrength -> finding.said to finding.printed
        is Finding.AskFirst -> null
    }
    val source = when (finding) {
        is Finding.Clash -> finding.form.takeIf { it == TabletForm.SLOW || it == TabletForm.COATED }
        is Finding.AskFirst -> finding.form ?: TabletForm.ASK
        is Finding.OtherStrength -> null
    }
    Column(Modifier.fillMaxWidth().glass(AppShapes.panel).padding(18.dp), Arrangement.spacedBy(12.dp)) {
        if (pair != null) {
            val said = @Composable { m: Modifier -> Quote(stringResource(R.string.you_said), pair.first, MaterialTheme.typography.serif, m) }
            val print = @Composable { m: Modifier -> Quote(stringResource(R.string.strip_says), pair.second, if (pair.second.length <= 8) batchStyle(28) else MaterialTheme.typography.headline, m) }
            // "Prolonged-release" would be cut in the middle of the word in the narrow half.
            if (largeText || pair.second.split(' ').any { it.length > 9 }) {
                said(Modifier.fillMaxWidth())
                print(Modifier.fillMaxWidth())
            } else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                said(Modifier.weight(1.35f))
                print(Modifier.weight(1f))
            }
        } else if (finding is Finding.AskFirst) Quote(stringResource(R.string.you_said), finding.said.quote, MaterialTheme.typography.serif, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            IconDisc(R.drawable.ln_warning, Palette.turmeric, tint = Palette.ink)
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.serif)
        }
        Text(text, style = MaterialTheme.typography.body)
        if (source != null) AppButton(
            stringResource(if (source == TabletForm.ASK) R.string.source_fda else R.string.source_nhs), { context.openLink(source.source) }, kind = ButtonKind.PLAIN, icon = R.drawable.ln_open,
        )
    }
}

/** Title and advice of a finding. All of it is fixed text: no agent's words are shown. */
@Composable
private fun Finding.words(): Pair<String, String> = when (this) {
    is Finding.Clash -> stringResource(R.string.clash_title) to
        stringResource(
            when (form) {
                TabletForm.SLOW -> R.string.whole_slow
                TabletForm.COATED -> R.string.whole_coated
                else -> R.string.whole_printed
            },
        ) + " " + stringResource(R.string.clash_next)
    is Finding.AskFirst -> {
        val (title, text) = when {
            said.habit == Habit.OPEN || (said.habit == Habit.BREAK && form == TabletForm.CAPSULE) -> R.string.capsule_title to R.string.capsule_text
            said.habit == Habit.BREAK -> R.string.half_title to R.string.half_text
            said.habit == Habit.CRUSH -> R.string.crush_title to R.string.crush_text
            else -> R.string.chew_title to R.string.chew_text
        }
        stringResource(title) to stringResource(text)
    }
    is Finding.OtherStrength -> stringResource(R.string.strength_other_title) to stringResource(R.string.strength_other_text, said, printed)
}

@Composable
private fun spokenFindings(findings: List<Finding>): String {
    val parts = if (findings.isEmpty()) listOf(stringResource(R.string.say_none_title) to stringResource(R.string.say_none_text)) else findings.map { it.words() }
    return parts.joinToString(" ") { "${it.first}. ${it.second}" } + " " + stringResource(R.string.keep_taking)
}

/** Blue with an info icon, like every result that found nothing. Never a tick. */
@Composable
private fun NothingFound(spoken: String) {
    Column(Modifier.fillMaxWidth().glass(AppShapes.panel).padding(18.dp), Arrangement.spacedBy(12.dp)) {
        Quote(stringResource(R.string.you_said), spoken.trim(), MaterialTheme.typography.headline, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            IconDisc(R.drawable.ln_info, MaterialTheme.colorScheme.notListed)
            Text(stringResource(R.string.say_none_title), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.serif)
        }
        Text(stringResource(R.string.say_none_text), style = MaterialTheme.typography.body)
    }
}

/** Who gets to see what, and what each one found. */
@Composable
private fun AgentsCard(vm: SayBackViewModel, allowed: Boolean) {
    val started = vm.step != SayBackViewModel.Step.TELL
    val finished = vm.step == SayBackViewModel.Step.ASKING || vm.step == SayBackViewModel.Step.DONE
    Group(stringResource(R.string.agents_title), note = if (finished && !vm.withAgents) stringResource(R.string.agents_off) else null) {
        AgentRow(
            R.drawable.ln_mic, R.string.agent_listener, R.string.agent_listener_task, started, vm.listener,
            vm.listener?.quote?.let { stringResource(R.string.agent_heard, it) } ?: stringResource(R.string.agent_heard_none),
        )
        RowDivider()
        AgentRow(
            R.drawable.ln_scan, R.string.agent_reader, R.string.agent_reader_task, started, vm.reader,
            vm.reader?.quote?.let { stringResource(R.string.agent_read, it) } ?: stringResource(R.string.agent_read_none),
        )
        RowDivider()
        AgentRow(
            R.drawable.ln_search, R.string.agent_doubter, R.string.agent_doubter_task, started, vm.doubter,
            stringResource(if (vm.doubter?.quote != null) R.string.agent_doubts else R.string.agent_doubts_none),
        )
        RowDivider()
        ListRow(stringResource(R.string.agent_rules), subtitle = stringResource(R.string.agent_rules_task), icon = R.drawable.ln_tune)
        if (!started) {
            RowDivider()
            SwitchRow(stringResource(R.string.agents_switch), stringResource(R.string.agents_switch_text), allowed, onChange = vm::allow)
        }
    }
}

@Composable
private fun AgentRow(@DrawableRes icon: Int, name: Int, task: Int, started: Boolean, work: SayBackViewModel.Work?, found: String) = ListRow(
    stringResource(name), subtitle = stringResource(task) + if (started && work != null) "\n$found" else "", icon = icon,
    trailing = if (started && work == null) ({ Mark(size = 28.dp, busy = true) }) else null,
)
