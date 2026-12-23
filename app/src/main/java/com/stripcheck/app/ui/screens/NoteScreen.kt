package com.stripcheck.app.ui.screens

import android.Manifest
import android.content.Context
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.stripcheck.app.AppContainer
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.CheckResult
import com.stripcheck.app.data.alerts.medicineName
import com.stripcheck.app.data.db.AlertHit
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.data.match.spelled
import com.stripcheck.app.data.pulse.Pulse
import com.stripcheck.app.data.pulse.PulseReading
import com.stripcheck.app.data.sayback.Question
import com.stripcheck.app.ml.PulseSource
import com.stripcheck.app.nav.NotePage
import com.stripcheck.app.nav.SayBackPage
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.Backdrop
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.CareCard
import com.stripcheck.app.ui.components.GlassButton
import com.stripcheck.app.ui.components.Group
import com.stripcheck.app.ui.components.IconDisc
import com.stripcheck.app.ui.components.ListRow
import com.stripcheck.app.ui.components.NoteCard
import com.stripcheck.app.ui.components.Page
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.components.glass
import com.stripcheck.app.ui.components.paper
import com.stripcheck.app.ui.components.rememberPermission
import com.stripcheck.app.ui.components.share
import com.stripcheck.app.ui.coverageText
import com.stripcheck.app.ui.listTitle
import com.stripcheck.app.ui.stateColor
import com.stripcheck.app.ui.stateIcon
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Palette
import com.stripcheck.app.ui.theme.batchStyle
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.failed
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.forText
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.notListed
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.serif
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.verdict
import com.stripcheck.app.ui.words
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Date
import kotlin.math.ceil

class NoteViewModel(private val app: AppContainer, private val route: NotePage) : ViewModel() {
    enum class Step { PAGE, READY, MEASURING }

    var step by mutableStateOf(Step.PAGE)
        private set

    /** Null without a batch number, and for the moment in which the lists are searched. */
    var check by mutableStateOf<CheckResult?>(null)
        private set
    var look by mutableStateOf(PulseReading.Look())
        private set
    var cameraFailed by mutableStateOf(false)
        private set

    /** An old pulse says nothing about now. */
    val pulse = app.pulse.map { it?.takeIf { pulse -> System.currentTimeMillis() - pulse.at < FRESH_MS } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), app.pulse.value)

    private var camera: PulseSource? = null

    init {
        if (route.batch.isNotBlank()) viewModelScope.launch {
            app.alerts.alerts.collect { check = app.alerts.check(route.query()).let { if (route.compared) it.sameNumberOnly() else it } }
        }
    }

    fun prepare() {
        step = Step.READY
    }

    fun measure() {
        stop()
        val reading = PulseReading()
        look = PulseReading.Look()
        cameraFailed = false
        step = Step.MEASURING
        val source = AppContainer.pulseSource(app.context)
        camera = source
        source.start(
            onPicture = { t, r, g, b ->
                if (camera === source) {
                    look = reading.picture(t, r, g, b)
                    if (look.finished) stop()
                }
            },
            onFail = {
                if (camera === source) {
                    cameraFailed = true
                    camera = null
                }
            },
        )
    }

    private fun stop() {
        camera?.stop()
        camera = null
    }

    /** The flash does not stay on when the app is not on the screen. */
    fun pause() {
        if (camera == null) return
        stop()
        step = Step.READY
    }

    fun close() {
        stop()
        step = Step.PAGE
    }

    fun keep() {
        app.pulse.value = look.pulse?.copy(at = System.currentTimeMillis())
        step = Step.PAGE
    }

    fun remove() {
        app.pulse.value = null
    }

    override fun onCleared() = stop()

    private companion object {
        const val FRESH_MS = 30 * 60_000L
    }
}

/** One page for the pharmacist: the batch, how the medicine is taken, the pulse if the user wants it on there, and what to ask. */
@Composable
fun NoteScreen(app: AppContainer, route: NotePage, onBack: () -> Unit, onScan: () -> Unit, onSayBack: (SayBackPage) -> Unit) {
    val vm = viewModel(key = route.toString()) { NoteViewModel(app, route) }
    val context = words
    val haptics = LocalHaptics.current
    val pulse by vm.pulse.collectAsStateWithLifecycle()
    val camera = rememberPermission(Manifest.permission.CAMERA, R.string.camera_title, R.string.pulse_camera_reason, R.drawable.ln_camera)
    val paper = vm.step == NoteViewModel.Step.PAGE
    val measuring = vm.step == NoteViewModel.Step.MEASURING
    val list = rememberLazyListState()
    LaunchedEffect(vm.step) { list.scrollToItem(0) }
    LaunchedEffect(vm.look.step) { if (vm.look.finished) haptics.confirm() }
    LifecycleStartEffect(Unit) { onStopOrDispose { vm.pause() } }
    val view = LocalView.current
    DisposableEffect(measuring) {
        view.keepScreenOn = measuring
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(!paper) { vm.close() }

    val questions = buildList {
        if (listed(vm.check) != null) add(Question.REPLACE)
        addAll(route.questions())
        if (pulse != null) add(Question.PULSE)
        add(Question.OTHERS)
    }
    val send = { context.share(context.sharedNote(route, vm.check, pulse, questions)) }
    Page(
        Backdrop.DETAILS, stringResource(if (paper) R.string.note_page else R.string.pulse_title), onBack = { if (paper) onBack() else vm.close() },
        largeTitle = false, list = list,
        actions = { if (paper) GlassButton(R.drawable.ln_share, stringResource(R.string.note_share), send) },
        foot = {
            when (vm.step) {
                NoteViewModel.Step.PAGE ->
                    if (pulse == null) AppButton(stringResource(R.string.pulse_add), vm::prepare, Modifier.fillMaxWidth(), icon = R.drawable.ln_pulse)
                    else AppButton(stringResource(R.string.note_share), send, Modifier.fillMaxWidth(), icon = R.drawable.ln_share)
                NoteViewModel.Step.READY -> AppButton(stringResource(R.string.pulse_start), { camera.ask(vm::measure) }, Modifier.fillMaxWidth(), icon = R.drawable.ln_pulse)
                NoteViewModel.Step.MEASURING -> {
                    if (vm.look.pulse != null) AppButton(stringResource(R.string.pulse_keep), vm::keep, Modifier.fillMaxWidth(), icon = R.drawable.ln_note)
                    if (vm.look.finished || vm.cameraFailed) AppButton(stringResource(R.string.pulse_again), vm::measure, Modifier.fillMaxWidth(), ButtonKind.GLASS, R.drawable.ln_refresh)
                    else AppButton(stringResource(R.string.cancel), vm::close, Modifier.fillMaxWidth(), ButtonKind.GLASS)
                }
            }
        },
    ) {
        when (vm.step) {
            NoteViewModel.Step.PAGE -> {
                item("paper") { Paper(route, vm.check, pulse, questions) }
                if (route.said.isBlank() || route.batch.isBlank() || pulse != null) item("add") {
                    Group {
                        if (route.said.isBlank()) ListRow(
                            stringResource(R.string.note_add_said), subtitle = stringResource(R.string.say_row), icon = R.drawable.ln_mic,
                            onClick = { onSayBack(SayBackPage(route.name, null, route.batch, route.product, route.brand, route.maker, route.compared)) },
                        )
                        if (route.batch.isBlank()) {
                            if (route.said.isBlank()) RowDivider()
                            ListRow(stringResource(R.string.note_add_batch), subtitle = stringResource(R.string.note_add_batch_text), icon = R.drawable.ln_scan, onClick = onScan)
                        }
                        if (pulse != null) {
                            if (route.said.isBlank() || route.batch.isBlank()) RowDivider()
                            ListRow(stringResource(R.string.pulse_remove), icon = R.drawable.ln_trash, onClick = vm::remove, end = null)
                        }
                    }
                }
                item("care") { CareCard() }
                item("private") {
                    Text(stringResource(R.string.note_private), Modifier.fillMaxWidth().padding(horizontal = 6.dp), MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
                }
            }
            NoteViewModel.Step.READY -> {
                item("how") { HowToMeasure() }
                item("urgent") { NoteCard(R.drawable.ln_warning, stringResource(R.string.pulse_urgent), MaterialTheme.colorScheme.failed) }
            }
            NoteViewModel.Step.MEASURING -> item("dial") { Measuring(vm.look, vm.cameraFailed) }
        }
    }
}

/** What the pharmacist sees, in letters that can be read across a counter. */
@Composable
private fun Paper(route: NotePage, check: CheckResult?, pulse: Pulse?, questions: List<Question>) {
    val context = words
    val listed = listed(check)
    Column(Modifier.fillMaxWidth().paper()) {
        Row(Modifier.fillMaxWidth().background(Palette.ink).padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(stringResource(R.string.show_doctor_title), Modifier.weight(1f).semantics { heading() }, Palette.paper, style = MaterialTheme.typography.headline)
            Text(DateFormat.getMediumDateFormat(context).format(Date()), color = Palette.paper.copy(alpha = 0.8f), style = MaterialTheme.typography.footnote)
        }
        Part(stringResource(R.string.field_generic), first = true) {
            val name = route.medicine(check)
            if (name.isNotBlank()) Text(name, style = MaterialTheme.typography.serif)
            if (listed != null) Text(listed.row.maker, color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead)
            if (route.batch.isNotBlank()) Text(stringResource(R.string.batch_is, listed?.row?.batchRaw ?: route.batch), Modifier.padding(top = 2.dp), style = batchStyle(20))
            if (check != null) {
                val state = check.state
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    IconDisc(stateIcon(state), stateColor(state), size = 36.dp, tint = if (state == ResultState.POSSIBLE) Palette.ink else Color.White)
                    Text(stringResource(verdict(check)), Modifier.weight(1f), style = MaterialTheme.typography.headline)
                }
                Text(context.detail(check), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
            }
        }
        if (route.said.isNotBlank()) Part(stringResource(R.string.note_said)) {
            Text("“${route.said}”", style = MaterialTheme.typography.serif.forText(route.said))
            if (route.mark.isNotBlank()) {
                Text(stringResource(R.string.strip_says) + ": “${route.mark}”", style = MaterialTheme.typography.headline)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    IconDisc(R.drawable.ln_warning, Palette.turmeric, size = 36.dp, tint = Palette.ink)
                    Text(stringResource(R.string.clash_title), Modifier.weight(1f), style = MaterialTheme.typography.headline)
                }
            }
        }
        if (pulse != null) Part(stringResource(R.string.note_pulse)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text("${pulse.perMinute}", style = batchStyle(40))
                Text(stringResource(R.string.pulse_unit), Modifier.width(76.dp), style = MaterialTheme.typography.subhead)
                Beat(pulse.wave, Palette.clay, Modifier.weight(1f).height(48.dp))
            }
            Text(
                stringResource(R.string.pulse_source, DateFormat.getTimeFormat(context).format(Date(pulse.at))),
                color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote,
            )
        }
        Part(stringResource(R.string.note_questions)) {
            questions.forEachIndexed { i, question ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    Text("${i + 1}", style = batchStyle(16))
                    Text(stringResource(question.text), Modifier.weight(1f), style = MaterialTheme.typography.body)
                }
            }
        }
    }
}

/** The entry of the list that is this very batch. A possible match is not, so there the user's own batch and name stay on the page. */
private fun listed(check: CheckResult?): AlertHit? = check?.takeIf { it.state == ResultState.FAILED || it.state == ResultState.SPURIOUS }?.top?.hit

private fun NotePage.medicine(check: CheckResult?): String = listed(check)?.medicineName ?: name.ifBlank { brand.ifBlank { product } }

/** Under the verdict: the list and the failed test, or which months were searched. */
private fun Context.detail(check: CheckResult): String {
    val hit = check.top?.hit ?: return getString(R.string.not_listed_explained) + "\n" + coverageText(check.coverage)
    val close = if (listed(check) == null) listOf(getString(R.string.close_batch, hit.row.batchRaw), hit.medicineName) else emptyList()
    return (close + listTitle(hit.month, hit.kind) + spelled(hit.row.result)).joinToString("\n")
}

@Composable
private fun Part(label: String, first: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    if (!first) RowDivider(20.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.spacedBy(6.dp)) {
        Text(label, Modifier.semantics { heading() }, MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        content()
    }
}

private val Question.text: Int
    @StringRes get() = when (this) {
        Question.REPLACE -> R.string.q_replace
        Question.HOW -> R.string.q_how
        Question.FORM -> R.string.q_form
        Question.BREAK -> R.string.q_break
        Question.CRUSH -> R.string.q_crush
        Question.CHEW -> R.string.q_chew
        Question.OPEN -> R.string.q_open
        Question.STRENGTH -> R.string.q_strength
        Question.PULSE -> R.string.q_pulse
        Question.OTHERS -> R.string.q_others
    }

/** The page as a message. */
private fun Context.sharedNote(route: NotePage, check: CheckResult?, pulse: Pulse?, questions: List<Question>): String {
    val listed = listed(check)
    val parts = mutableListOf(listOf("StripCheck", getString(R.string.show_doctor_title)))
    parts += listOfNotNull(
        route.medicine(check).ifBlank { null },
        listed?.row?.maker,
        route.batch.ifBlank { null }?.let { getString(R.string.batch_is, listed?.row?.batchRaw ?: it) },
        check?.let { getString(verdict(it)) + "\n" + detail(it) },
        check?.top?.hit?.sourceUrl,
    )
    if (route.said.isNotBlank()) parts += listOfNotNull(
        getString(R.string.note_said) + ": “${route.said}”",
        route.mark.ifBlank { null }?.let { getString(R.string.strip_says) + ": “$it”\n" + getString(R.string.clash_title) },
    )
    if (pulse != null) parts += listOf(
        getString(R.string.note_pulse) + ": ${pulse.perMinute} " + getString(R.string.pulse_unit),
        getString(R.string.pulse_source, DateFormat.getTimeFormat(this).format(Date(pulse.at))),
    )
    parts += listOf(getString(R.string.note_questions)) + questions.mapIndexed { i, question -> "${i + 1}. " + getString(question.text) }
    parts += listOf(getString(R.string.keep_taking))
    return parts.joinToString("\n\n") { it.joinToString("\n") }
}

@Composable
private fun HowToMeasure() {
    Column(Modifier.fillMaxWidth().glass(AppShapes.panel)) {
        FingerOnCamera(Modifier.fillMaxWidth().height(210.dp).clip(AppShapes.panel))
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 20.dp), Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.pulse_heading), Modifier.semantics { heading() }, style = MaterialTheme.typography.serif)
            Text(stringResource(R.string.pulse_how), style = MaterialTheme.typography.body)
            Text(stringResource(R.string.pulse_private), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        }
    }
}

/** The back of a phone, and a fingertip that comes to lie on its camera and flash. */
@Composable
private fun FingerOnCamera(modifier: Modifier) {
    val reduced = LocalReducedMotion.current
    val loop = rememberInfiniteTransition(label = "finger")
    val moving by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "finger")
    val on = if (reduced) 1f else (moving * 1.5f).coerceAtMost(1f) // it rests there for a while
    Canvas(modifier) {
        val dp = 1.dp.toPx()
        val left = size.width / 2 - 104 * dp
        drawRoundRect(Palette.ink, Offset(left, 34 * dp), Size(208 * dp, 420 * dp), CornerRadius(36 * dp))
        drawRoundRect(Color.White.copy(alpha = 0.10f), Offset(left + 18 * dp, 52 * dp), Size(112 * dp, 62 * dp), CornerRadius(26 * dp))
        val lens = Offset(left + 48 * dp, 83 * dp)
        val flash = Offset(left + 99 * dp, 83 * dp)
        drawCircle(Color.Black, 21 * dp, lens)
        drawCircle(Color.White.copy(alpha = 0.28f), 21 * dp, lens, style = Stroke(2.5f * dp))
        drawCircle(Color(0xFF3B5B86), 8 * dp, lens)
        drawCircle(Palette.lamp, 9 * dp, flash)
        // Lying across both, it glows red as a finger in front of a lamp does.
        val tip = Offset(left + 74 * dp + (1 - on) * 120 * dp, 84 * dp + (1 - on) * 74 * dp)
        rotate(-52f, tip) {
            drawRoundRect(
                Brush.verticalGradient(listOf(Color(0xFFF0B49A), Color(0xFFDD9273)), startY = tip.y - 40 * dp, endY = tip.y + 240 * dp),
                Offset(tip.x - 42 * dp, tip.y - 44 * dp), Size(84 * dp, 320 * dp), CornerRadius(42 * dp),
            )
        }
        drawCircle(Brush.radialGradient(listOf(Palette.crimson.copy(alpha = 0.75f * on), Color.Transparent), tip, 60 * dp), 60 * dp, tip)
    }
}

/** The beat as the camera sees it, in a ring that closes in half a minute. */
@Composable
private fun Measuring(look: PulseReading.Look, cameraFailed: Boolean) {
    val pulse = look.pulse
    val unclear = cameraFailed || look.step == PulseReading.Step.UNCLEAR
    Column(Modifier.fillMaxWidth().glass(AppShapes.panel).padding(horizontal = 20.dp, vertical = 26.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(248.dp), Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(7.dp)) {
                drawCircle(Palette.paper)
                drawCircle(Palette.shade.copy(alpha = 0.14f), style = Stroke(12.dp.toPx()))
                drawArc(Palette.clay, -90f, 360f * (if (unclear) 0f else look.progress), false, style = Stroke(12.dp.toPx(), cap = StrokeCap.Round))
            }
            if (unclear) IconDisc(R.drawable.ln_info, MaterialTheme.colorScheme.notListed, size = 76.dp)
            else if (pulse != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${pulse.perMinute}", style = batchStyle(68))
                Text(stringResource(R.string.pulse_unit), style = MaterialTheme.typography.subhead)
            } else if (look.step == PulseReading.Step.READ) {
                Beat(look.wave, Palette.rust, Modifier.fillMaxWidth().height(92.dp).padding(horizontal = 30.dp))
                Text(
                    stringResource(R.string.pulse_seconds, ceil(PulseReading.LENGTH * (1 - look.progress)).toInt()),
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 34.dp), style = batchStyle(18),
                )
            } else FingerOnCamera(Modifier.size(210.dp).clip(AppShapes.pill))
        }
        if (pulse != null) Beat(pulse.wave, Palette.clay, Modifier.fillMaxWidth().height(56.dp))
        Text(
            stringResource(
                when {
                    cameraFailed -> R.string.pulse_no_camera
                    unclear -> R.string.pulse_unclear
                    pulse != null -> R.string.pulse_done
                    look.step == PulseReading.Step.COVER -> R.string.pulse_cover
                    else -> R.string.pulse_still
                },
            ),
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.serif, textAlign = TextAlign.Center,
        )
        if (unclear || pulse != null) Text(
            stringResource(if (cameraFailed) R.string.pulse_no_camera_text else if (unclear) R.string.pulse_unclear_text else R.string.pulse_done_text),
            Modifier.fillMaxWidth(), style = MaterialTheme.typography.body, textAlign = TextAlign.Center,
        )
    }
}

/** A line through [wave], whose values go from -1 to 1. */
@Composable
private fun Beat(wave: List<Float>, color: Color, modifier: Modifier) = Canvas(modifier) {
    if (wave.size < 2) return@Canvas
    val line = Path()
    wave.forEachIndexed { i, value ->
        val x = size.width * i / (wave.size - 1)
        val y = size.height * (0.5f - 0.44f * value)
        if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
    }
    drawPath(line, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}
