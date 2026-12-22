@file:Suppress("DEPRECATION") // BasicTextField with a plain string, see InputField.

package com.stripcheck.app.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.Role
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
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.ChatBubble
import com.stripcheck.app.ui.components.Hairline
import com.stripcheck.app.ui.components.IconButton
import com.stripcheck.app.ui.components.IconDisc
import com.stripcheck.app.ui.components.LocalBottomSpace
import com.stripcheck.app.ui.components.PillButton
import com.stripcheck.app.ui.components.ResultCard
import com.stripcheck.app.ui.components.TypingDots
import com.stripcheck.app.ui.components.Waveform
import com.stripcheck.app.ui.components.appear
import com.stripcheck.app.ui.components.glass
import com.stripcheck.app.ui.components.pressable
import com.stripcheck.app.ui.components.rememberPermission
import com.stripcheck.app.ui.components.shimmer
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.forText
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.raised
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.separator
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.theme.title2
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@Composable
fun ChatScreen(app: AppContainer, vm: ChatViewModel, onResult: (ResultRoute) -> Unit, onCheck: () -> Unit, onCamera: () -> Unit, onKey: () -> Unit) {
    val glass = rememberHazeState()
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + Space.topBar
    val keyboard = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    // The composer stands on the tab bar, or on the keyboard when that is open.
    val floor = maxOf(LocalBottomSpace.current, keyboard)
    var composer by remember { mutableIntStateOf(0) }
    val capture = vm.capture

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (vm.items.isEmpty() && capture.reading == null) {
            Welcome(vm, onCamera, Modifier.hazeSource(glass).padding(top = top, bottom = floor + with(density) { composer.toDp() }))
        } else {
            LazyColumn(
                Modifier.fillMaxSize().hazeSource(glass),
                // Reversed, so the newest text stays in view while it grows.
                reverseLayout = true,
                contentPadding = PaddingValues(Space.screen, top + 8.dp, Space.screen, floor + with(density) { composer.toDp() } + 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.Top),
            ) {
                capture.reading?.let { photo -> item("reading") { ReadingBubble(photo) } }
                items(vm.items.asReversed(), key = { it.id }) { item ->
                    val play = remember { vm.isNew(item) }
                    when (item) {
                        is Question -> QuestionView(item, Modifier.animateItem().appear(play))
                        is Answer -> AnswerView(app, vm, item, Modifier.animateItem().appear(play), onResult, onCheck, onKey)
                    }
                }
            }
        }
        ChatBar(glass, vm, Modifier.align(Alignment.TopCenter))
        Composer(vm, glass, onCamera, Modifier.align(Alignment.BottomCenter).padding(bottom = floor).onSizeChanged { composer = it.height })
    }
    ConfirmSheet(capture.confirm, capture::close) { items ->
        val photo = capture.confirm?.photo
        capture.close()
        vm.confirmed(items, photo)
    }
}

@Composable
private fun ChatBar(glass: HazeState, vm: ChatViewModel, modifier: Modifier) {
    Box(modifier.fillMaxWidth().glass(glass)) {
        Box(Modifier.statusBarsPadding().fillMaxWidth().height(Space.topBar)) {
            Text(stringResource(R.string.saathi), Modifier.align(Alignment.Center).semantics { heading() }, style = MaterialTheme.typography.headline)
            if (vm.items.isNotEmpty()) IconButton(R.drawable.ic_edit, stringResource(R.string.new_chat), vm::clear, Modifier.align(Alignment.CenterEnd).padding(end = 4.dp))
        }
        Hairline(Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun Welcome(vm: ChatViewModel, onCamera: () -> Unit, modifier: Modifier) {
    val haptics = LocalHaptics.current
    val batch = stringResource(R.string.chip_batch)
    val dissolution = stringResource(R.string.chip_dissolution)
    val telmisartan = stringResource(R.string.chip_telmisartan)
    val batchDraft = stringResource(R.string.chip_batch_draft)
    val chips = listOf(
        Triple(R.drawable.ic_search, batch) { vm.type(batchDraft) },
        Triple(R.drawable.ic_photo_camera, stringResource(R.string.chip_photo), onCamera),
        Triple(R.drawable.ic_science, dissolution) { vm.send(dissolution) },
        Triple(R.drawable.ic_medication, telmisartan) { vm.send(telmisartan) },
    )
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen, vertical = 24.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        IconDisc(R.drawable.ic_chat_bubble_fill, MaterialTheme.colorScheme.primary, size = 64.dp)
        Text(stringResource(R.string.saathi_hello), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.title2)
        Text(
            stringResource(R.string.saathi_intro), Modifier.padding(bottom = 12.dp).widthIn(max = 340.dp), MaterialTheme.colorScheme.secondaryText,
            style = MaterialTheme.typography.subhead, textAlign = TextAlign.Center,
        )
        for ((icon, text, action) in chips) Row(
            Modifier.fillMaxWidth().widthIn(max = 480.dp).pressable { haptics.click(); action() }
                .clip(AppShapes.card).background(MaterialTheme.colorScheme.surface).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            AppIcon(icon, null, size = 20.dp, tint = MaterialTheme.colorScheme.primary)
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.body)
        }
    }
}

@Composable
private fun QuestionView(item: Question, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.End) {
        if (item.photo != null) AsyncImage(
            item.photo, stringResource(R.string.strip_photo), Modifier.size(180.dp, 130.dp).clip(AppShapes.bubble), contentScale = ContentScale.Crop,
        )
        ChatBubble(item.text)
    }
}

@Composable
private fun ReadingBubble(photo: Uri) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.End) {
        AsyncImage(photo, null, Modifier.size(180.dp, 130.dp).clip(AppShapes.bubble).shimmer(), contentScale = ContentScale.Crop)
        Text(
            stringResource(R.string.reading_strip), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote,
        )
    }
}

@Composable
private fun AnswerView(
    app: AppContainer, vm: ChatViewModel, item: Answer, modifier: Modifier, onResult: (ResultRoute) -> Unit, onCheck: () -> Unit, onKey: () -> Unit,
) {
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        if (item.text.isNotEmpty()) AnswerText(item.text, streaming = item.step == Answer.Step.WRITING)
        when {
            item.step == Answer.Step.CHECKING -> Row(
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.checking_alerts), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead)
            }
            item.step == Answer.Step.WAITING -> TypingDots()
        }
        // The badge and the source link come from the table, so they do not depend on the model's wording.
        if (item.step == Answer.Step.DONE || item.text.isNotEmpty()) for (check in item.checks) {
            if (check.state == ResultState.NOT_LISTED && item.error == null) continue
            ResultCard(check, { onResult(ResultRoute(check.query.batch, check.query.product, check.query.brand, check.query.maker)) })
        }
        item.error?.let { Problem(it, { vm.retry(item) }, onCheck, onKey) }
        if (item.step == Answer.Step.DONE && item.text.isNotEmpty()) {
            val speaking by app.speaker.speaking.collectAsStateWithLifecycle()
            val id = "answer-${item.id}"
            IconButton(
                if (speaking == id) R.drawable.ic_stop_circle_fill else R.drawable.ic_volume_up,
                stringResource(if (speaking == id) R.string.stop_reading else R.string.read_aloud),
                { app.speaker.toggle(id, item.text) }, tint = MaterialTheme.colorScheme.secondaryText, size = 20.dp,
            )
        }
    }
}

@Composable
private fun Problem(reason: ChatEvent.Reason, onRetry: () -> Unit, onCheck: () -> Unit, onKey: () -> Unit) {
    val (icon, text) = when (reason) {
        ChatEvent.Reason.OFFLINE -> R.drawable.ic_wifi_off to R.string.chat_offline
        ChatEvent.Reason.NO_KEY -> R.drawable.ic_key to R.string.chat_no_key
        ChatEvent.Reason.BUSY -> R.drawable.ic_history to R.string.chat_busy
        ChatEvent.Reason.SERVER -> R.drawable.ic_warning to R.string.chat_server
    }
    AppCard {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            AppIcon(icon, null, size = 20.dp, tint = MaterialTheme.colorScheme.secondaryText)
            Text(stringResource(text), Modifier.weight(1f), style = MaterialTheme.typography.subhead)
        }
        Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
            if (reason == ChatEvent.Reason.NO_KEY) AppButton(stringResource(R.string.add_key), onKey, Modifier.fillMaxWidth(), ButtonKind.TINTED)
            else AppButton(stringResource(R.string.try_again), onRetry, Modifier.fillMaxWidth(), ButtonKind.TINTED, R.drawable.ic_refresh)
            AppButton(stringResource(R.string.check_offline), onCheck, Modifier.fillMaxWidth(), ButtonKind.PLAIN)
        }
    }
}

@Composable
private fun Composer(vm: ChatViewModel, glass: HazeState, onCamera: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHaptics.current
    val levels by vm.levels.collectAsStateWithLifecycle()
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::attach) }
    val busy = vm.voice != Voice.IDLE
    val touches = remember { MutableInteractionSource() }
    val focused by touches.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) vm.keepEditing() }
    val field by animateColorAsState(if (vm.heard) colors.primaryContainer else colors.raised, label = "heard")

    Column(modifier.fillMaxWidth().glass(glass)) {
        Hairline()
        AnimatedVisibility(vm.voiceFailed || vm.capture.failed) {
            Text(
                stringResource(if (vm.capture.failed) R.string.photo_failed else R.string.voice_failed),
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                colors.secondaryText, style = MaterialTheme.typography.footnote,
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.Bottom) {
            if (!busy) {
                IconButton(R.drawable.ic_add, stringResource(R.string.attach_photo), { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                IconButton(R.drawable.ic_photo_camera, stringResource(R.string.take_photo), onCamera)
            }
            Box(
                Modifier.weight(1f).padding(horizontal = 4.dp).heightIn(min = 48.dp).clip(AppShapes.composer).background(field)
                    .border(0.5.dp, colors.separator, AppShapes.composer).padding(horizontal = 16.dp, vertical = 10.dp),
                Alignment.CenterStart,
            ) {
                when (vm.voice) {
                    Voice.RECORDING -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Text(stringResource(R.string.slide_to_cancel), color = colors.secondaryText, style = MaterialTheme.typography.footnote)
                        Waveform(levels, colors.primary, Modifier.weight(1f).height(28.dp))
                    }
                    Voice.LISTENING -> Text(stringResource(R.string.listening), color = colors.secondaryText, style = MaterialTheme.typography.body)
                    Voice.WRITING -> Text(stringResource(R.string.writing_voice), color = colors.secondaryText, style = MaterialTheme.typography.body)
                    Voice.IDLE -> {
                        val hint = stringResource(R.string.composer_hint)
                        BasicTextField(
                            vm.draft, vm::type, Modifier.fillMaxWidth().semantics { contentDescription = hint },
                            textStyle = MaterialTheme.typography.body.forText(vm.draft).copy(color = colors.onSurface), maxLines = 5,
                            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { haptics.click(); vm.sendDraft() }),
                            interactionSource = touches, cursorBrush = SolidColor(colors.primary),
                            decorationBox = { input ->
                                if (vm.draft.isEmpty()) Text(hint, color = colors.secondaryText, style = MaterialTheme.typography.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                input()
                            },
                        )
                    }
                }
            }
            when {
                vm.answering -> RoundButton(R.drawable.ic_stop_fill, stringResource(R.string.stop_answer)) { vm.stop() }
                vm.draft.isNotBlank() && !busy -> RoundButton(R.drawable.ic_arrow_upward, stringResource(R.string.send)) { haptics.click(); vm.sendDraft() }
                else -> MicButton(vm)
            }
        }
    }
}

@Composable
private fun RoundButton(icon: Int, label: String, onClick: () -> Unit) {
    Box(Modifier.size(Space.touch).pressable(onClick = onClick), Alignment.Center) {
        Box(Modifier.size(38.dp).clip(AppShapes.pill).background(MaterialTheme.colorScheme.primary), Alignment.Center) {
            AppIcon(icon, label, size = 22.dp, tint = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

/** Hold to record, release to send, slide left to cancel. With a screen reader, one tap starts and one tap ends. */
@Composable
private fun MicButton(vm: ChatViewModel) {
    val haptics = LocalHaptics.current
    val mic = rememberPermission(Manifest.permission.RECORD_AUDIO, R.string.mic_title, R.string.mic_reason, R.drawable.ic_mic)
    val ask by rememberUpdatedState(mic)
    val on = vm.voice == Voice.RECORDING || vm.voice == Voice.LISTENING
    val label = stringResource(if (on) R.string.finish_recording else R.string.hold_to_talk)
    Box(
        Modifier.size(Space.touch).semantics {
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
        Box(
            Modifier.size(if (on) 46.dp else 38.dp).clip(AppShapes.pill)
                .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer),
            Alignment.Center,
        ) { AppIcon(if (on) R.drawable.ic_mic_fill else R.drawable.ic_mic, null, size = 22.dp, tint = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary) }
    }
}
