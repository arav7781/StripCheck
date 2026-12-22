@file:Suppress("DEPRECATION") // BasicTextField with a plain string, see InputField.

package com.stripcheck.app.ui.screens

import android.Manifest
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.stripcheck.app.AppContainer
import com.stripcheck.app.R
import com.stripcheck.app.data.groq.ChatEvent
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.ui.components.AnswerText
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.AppCard
import com.stripcheck.app.ui.components.AppIcon
import com.stripcheck.app.ui.components.Backdrop
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.ChatBubble
import com.stripcheck.app.ui.components.GlassButton
import com.stripcheck.app.ui.components.IconButton
import com.stripcheck.app.ui.components.Mark
import com.stripcheck.app.ui.components.PageBar
import com.stripcheck.app.ui.components.ResultCard
import com.stripcheck.app.ui.components.Scene
import com.stripcheck.app.ui.components.Waveform
import com.stripcheck.app.ui.components.appear
import com.stripcheck.app.ui.components.clay
import com.stripcheck.app.ui.components.glass
import com.stripcheck.app.ui.components.pressable
import com.stripcheck.app.ui.components.rememberPermission
import com.stripcheck.app.ui.components.shimmer
import com.stripcheck.app.ui.components.systemBottom
import com.stripcheck.app.ui.components.systemTop
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.Palette
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.forText
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.serif
import com.stripcheck.app.ui.theme.subhead

@Composable
fun ChatScreen(
    app: AppContainer, vm: ChatViewModel, onBack: () -> Unit, onResult: (ResultRoute) -> Unit, onCheck: () -> Unit, onCamera: () -> Unit, onKey: () -> Unit,
) {
    val density = LocalDensity.current
    val top = systemTop() + Space.topBar
    val keyboard = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    // The composer floats above the edge of the screen, or above the keyboard when that is open.
    val floor = maxOf(systemBottom() + 12.dp, keyboard + 8.dp)
    var composer by remember { mutableIntStateOf(0) }
    val under = floor + with(density) { composer.toDp() } + 16.dp
    val capture = vm.capture

    Scene(Backdrop.CHAT) {
        if (vm.items.isEmpty() && capture.reading == null) Welcome(vm, onCamera, Modifier.padding(top = top, bottom = under - 16.dp))
        else LazyColumn(
            Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxSize(),
            // Reversed, so the newest text stays in view while it grows.
            reverseLayout = true,
            contentPadding = PaddingValues(Space.screen, top + 8.dp, Space.screen, under),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Top),
        ) {
            capture.reading?.let { photo -> item("reading") { ReadingBubble(photo) } }
            items(vm.items.asReversed(), key = { it.id }) { item ->
                val play = remember { vm.isNew(item) }
                when (item) {
                    is Question -> QuestionView(item, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null).appear(play))
                    is Answer -> AnswerView(vm, item, last = item === vm.items.lastOrNull(), Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null).appear(play), onResult, onCheck, onKey)
                }
            }
        }
        // Messages fade out before they reach the buttons.
        if (vm.items.isNotEmpty()) Box(
            Modifier.fillMaxWidth().height(top + 12.dp)
                .background(Brush.verticalGradient(0f to Palette.ivory, 0.7f to Palette.ivory.copy(alpha = 0.92f), 1f to Palette.ivory.copy(alpha = 0f))),
        )
        PageBar(stringResource(R.string.buddy), onBack) {
            ReadLast(app, vm)
            if (vm.items.isNotEmpty()) GlassButton(R.drawable.ln_plus, stringResource(R.string.new_chat), vm::clear)
        }
        Composer(vm, onCamera, Modifier.align(Alignment.BottomCenter).padding(bottom = floor).onSizeChanged { composer = it.height })
    }
    DetailsOverlay(capture.confirm, capture::close) { items ->
        val photo = capture.confirm?.photo
        capture.close()
        vm.confirmed(items, photo)
    }
}

/** Reads the newest answer aloud, once there is one. */
@Composable
private fun ReadLast(app: AppContainer, vm: ChatViewModel) {
    val answer = vm.items.lastOrNull { it is Answer } as? Answer ?: return
    if (answer.step != Answer.Step.DONE || answer.text.isEmpty()) return
    val speaking by app.speaker.speaking.collectAsStateWithLifecycle()
    val id = "answer-${answer.id}"
    val on = speaking == id
    GlassButton(if (on) R.drawable.ln_stop else R.drawable.ln_speaker, stringResource(if (on) R.string.stop_reading else R.string.read_aloud), { app.speaker.toggle(id, answer.text) })
}

@Composable
private fun Welcome(vm: ChatViewModel, onCamera: () -> Unit, modifier: Modifier) {
    val haptics = LocalHaptics.current
    val batch = stringResource(R.string.chip_batch)
    val dissolution = stringResource(R.string.chip_dissolution)
    val telmisartan = stringResource(R.string.chip_telmisartan)
    val batchDraft = stringResource(R.string.chip_batch_draft)
    val breakDraft = stringResource(R.string.chip_break_draft)
    val chips = listOf(
        Triple(R.drawable.ln_search, batch) { vm.type(batchDraft) },
        Triple(R.drawable.ln_camera, stringResource(R.string.chip_photo), onCamera),
        Triple(R.drawable.ln_care, stringResource(R.string.chip_break)) { vm.type(breakDraft) },
        Triple(R.drawable.ln_flask, dissolution) { vm.send(dissolution) },
        Triple(R.drawable.ln_calendar, telmisartan) { vm.send(telmisartan) },
    )
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen, vertical = 20.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Mark(size = 72.dp)
        Text(stringResource(R.string.buddy_hello), Modifier.padding(top = 6.dp).semantics { heading() }, style = MaterialTheme.typography.serif, textAlign = TextAlign.Center)
        Text(
            stringResource(R.string.buddy_intro), Modifier.padding(bottom = 12.dp).widthIn(max = 340.dp), MaterialTheme.colorScheme.secondaryText,
            style = MaterialTheme.typography.subhead, textAlign = TextAlign.Center,
        )
        for ((icon, text, action) in chips) Row(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().pressable { haptics.click(); action() }.glass().heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 12.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            AppIcon(icon, null)
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.headline)
        }
    }
}

@Composable
private fun QuestionView(item: Question, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.End) {
        if (item.photo != null) AsyncImage(
            item.photo, stringResource(R.string.strip_photo), Modifier.size(180.dp, 130.dp).clip(AppShapes.question), contentScale = ContentScale.Crop,
        )
        ChatBubble(item.text)
    }
}

@Composable
private fun ReadingBubble(photo: Uri) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.End) {
        AsyncImage(photo, null, Modifier.size(180.dp, 130.dp).clip(AppShapes.question).shimmer(), contentScale = ContentScale.Crop)
        Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Text(stringResource(R.string.reading_strip), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
            Mark(size = 30.dp, busy = true)
        }
    }
}

/** The answer on glass, and under the newest one the logo, whose lens moves for as long as the answer is on its way. */
@Composable
private fun AnswerView(
    vm: ChatViewModel, item: Answer, last: Boolean, modifier: Modifier, onResult: (ResultRoute) -> Unit, onCheck: () -> Unit, onKey: () -> Unit,
) {
    val done = item.step == Answer.Step.DONE
    // The badge and the source link come from the table, so they do not depend on the model's wording.
    val cards = if (done || item.text.isNotEmpty()) item.checks.filter { it.state != ResultState.NOT_LISTED || item.error != null } else emptyList()
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        if (item.text.isNotEmpty() || cards.isNotEmpty()) Column(
            // Compose cuts off the shadow of a shape with uneven corners, so the shadow has even ones.
            Modifier.padding(end = 24.dp).fillMaxWidth().glass(AppShapes.answer, shadow = AppShapes.card).padding(14.dp), Arrangement.spacedBy(12.dp),
        ) {
            for (check in cards) ResultCard(check, { onResult(ResultRoute(check.query.batch, check.query.product, check.query.brand, check.query.maker)) })
            if (item.text.isNotEmpty()) AnswerText(item.text, streaming = item.step == Answer.Step.WRITING, Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
        }
        item.error?.let { Problem(it, { vm.retry(item) }, onCheck, onKey) }
        if (last && item.error == null) {
            val status = when (item.step) {
                Answer.Step.CHECKING -> stringResource(R.string.checking_alerts)
                Answer.Step.WAITING, Answer.Step.WRITING -> stringResource(R.string.buddy_typing)
                Answer.Step.DONE -> null
            }
            Row(
                Modifier.padding(start = 6.dp).semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                    if (status != null) contentDescription = status
                },
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Mark(size = 34.dp, busy = !done)
                if (item.step == Answer.Step.CHECKING) Text(
                    status.orEmpty(), Modifier.clearAndSetSemantics {}, MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead,
                )
            }
        }
    }
}

@Composable
private fun Problem(reason: ChatEvent.Reason, onRetry: () -> Unit, onCheck: () -> Unit, onKey: () -> Unit) {
    val (icon, text) = when (reason) {
        ChatEvent.Reason.OFFLINE -> R.drawable.ln_offline to R.string.chat_offline
        ChatEvent.Reason.NO_KEY -> R.drawable.ln_key to R.string.chat_no_key
        ChatEvent.Reason.BUSY -> R.drawable.ln_clock to R.string.chat_busy
        ChatEvent.Reason.SERVER -> R.drawable.ln_warning to R.string.chat_server
    }
    AppCard {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            AppIcon(icon, null)
            Text(stringResource(text), Modifier.weight(1f), style = MaterialTheme.typography.body)
        }
        Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
            if (reason == ChatEvent.Reason.NO_KEY) AppButton(stringResource(R.string.add_key), onKey, Modifier.fillMaxWidth(), icon = R.drawable.ln_key)
            else AppButton(stringResource(R.string.try_again), onRetry, Modifier.fillMaxWidth(), icon = R.drawable.ln_refresh)
            AppButton(stringResource(R.string.check_offline), onCheck, Modifier.fillMaxWidth(), ButtonKind.PLAIN)
        }
    }
}

private val ComposerShape = RoundedCornerShape(33.dp)

@Composable
private fun Composer(vm: ChatViewModel, onCamera: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHaptics.current
    val levels by vm.levels.collectAsStateWithLifecycle()
    val busy = vm.voice != Voice.IDLE
    val touches = remember { MutableInteractionSource() }
    val focused by touches.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) vm.keepEditing() }

    Column(modifier.padding(horizontal = 16.dp).widthIn(max = 640.dp).fillMaxWidth()) {
        AnimatedVisibility(vm.voiceFailed || vm.capture.failed) {
            Text(
                stringResource(if (vm.capture.failed) R.string.photo_failed else R.string.voice_failed),
                Modifier.padding(horizontal = 8.dp).padding(bottom = 8.dp).glass(AppShapes.field).padding(horizontal = 16.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.footnote,
            )
        }
        Row(Modifier.fillMaxWidth().glass(ComposerShape).heightIn(min = 66.dp).padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
            if (!busy) IconButton(R.drawable.ln_camera, stringResource(R.string.take_photo), onCamera, size = 24.dp)
            Box(Modifier.weight(1f).heightIn(min = 50.dp).padding(horizontal = 8.dp, vertical = 10.dp), Alignment.CenterStart) {
                when (vm.voice) {
                    Voice.RECORDING -> Row(Modifier.fillMaxWidth().padding(start = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Text(stringResource(R.string.slide_to_cancel), color = colors.secondaryText, style = MaterialTheme.typography.footnote)
                        Waveform(levels, Palette.rust, Modifier.weight(1f).height(28.dp))
                    }
                    Voice.LISTENING -> Text(stringResource(R.string.listening), Modifier.padding(start = 8.dp), colors.secondaryText, style = MaterialTheme.typography.body)
                    Voice.WRITING -> Row(Modifier.padding(start = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Mark(size = 28.dp, busy = true)
                        Text(stringResource(R.string.writing_voice), color = colors.secondaryText, style = MaterialTheme.typography.body)
                    }
                    Voice.IDLE -> {
                        val hint = stringResource(R.string.composer_hint)
                        BasicTextField(
                            vm.draft, vm::type, Modifier.fillMaxWidth().semantics { contentDescription = hint },
                            textStyle = MaterialTheme.typography.body.forText(vm.draft).copy(color = if (vm.heard) Palette.rust else colors.onSurface), maxLines = 5,
                            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { haptics.click(); vm.sendDraft() }),
                            interactionSource = touches, cursorBrush = SolidColor(Palette.rust),
                            decorationBox = { input ->
                                if (vm.draft.isEmpty()) Text(hint, color = Palette.hint, style = MaterialTheme.typography.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                input()
                            },
                        )
                    }
                }
            }
            when {
                vm.answering -> RoundButton(R.drawable.ln_stop, stringResource(R.string.stop_answer)) { vm.stop() }
                vm.draft.isNotBlank() && !busy -> RoundButton(R.drawable.ln_up, stringResource(R.string.send)) { haptics.click(); vm.sendDraft() }
                else -> MicButton(vm)
            }
        }
    }
}

@Composable
private fun RoundButton(icon: Int, label: String, onClick: () -> Unit) {
    Box(Modifier.size(50.dp).pressable(onClick = onClick).clay(), Alignment.Center) { AppIcon(icon, label, size = 24.dp, tint = Palette.ink) }
}

/** Hold to record, release to send, slide left to cancel. With a screen reader, one tap starts and one tap ends. */
@Composable
private fun MicButton(vm: ChatViewModel) {
    val haptics = LocalHaptics.current
    val mic = rememberPermission(Manifest.permission.RECORD_AUDIO, R.string.mic_title, R.string.mic_reason, R.drawable.ln_mic)
    val ask by rememberUpdatedState(mic)
    val on = vm.voice == Voice.RECORDING || vm.voice == Voice.LISTENING
    val label = stringResource(if (on) R.string.finish_recording else R.string.hold_to_talk)
    Box(
        Modifier.size(50.dp).semantics {
            role = Role.Button
            contentDescription = label
            onClick {
                if (vm.voice == Voice.IDLE) ask.ask { vm.startVoice() } else vm.finishVoice()
                true
            }
        }.pointerInput(Unit) {
            val cancelAt = 90.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                if (!ask.granted) {
                    ask.ask {}
                    return@awaitEachGesture
                }
                haptics.click()
                vm.startVoice()
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (down.position.x - change.position.x > cancelAt) {
                        haptics.tick()
                        vm.cancelVoice()
                        break
                    }
                    if (!change.pressed) {
                        vm.finishVoice()
                        break
                    }
                }
            }
        },
        Alignment.Center,
    ) {
        Box(Modifier.requiredSize(if (on) 58.dp else 50.dp).clay(), Alignment.Center) { AppIcon(R.drawable.ln_mic, null, size = 24.dp, tint = Palette.ink) }
    }
}
