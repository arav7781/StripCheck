package com.stripcheck.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.stripcheck.app.R
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.forText
import com.stripcheck.app.ui.theme.secondaryText

/** A new message fades in, rises and grows into place. [play] is false for messages that were seen before. */
@Composable
fun Modifier.appear(play: Boolean): Modifier {
    val reduced = LocalReducedMotion.current
    val shown = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, if (reduced) tween(Motion.REDUCED_MS) else Motion.message()) }
    return graphicsLayer {
        alpha = shown.value.coerceIn(0f, 1f)
        if (!reduced) {
            translationY = (1f - shown.value) * Motion.MESSAGE_RISE_DP.dp.toPx()
            val scale = Motion.MESSAGE_SCALE + (1f - Motion.MESSAGE_SCALE) * shown.value
            scaleX = scale
            scaleY = scale
        }
    }
}

@Composable
fun ChatBubble(text: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(start = 48.dp), Arrangement.End) {
        Text(
            text, Modifier.clip(AppShapes.bubble).background(colors.primary).padding(horizontal = 16.dp, vertical = 10.dp),
            colors.onPrimary, style = MaterialTheme.typography.body.forText(text),
        )
    }
}

@Composable
fun TypingDots(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.secondaryText
    val reduced = LocalReducedMotion.current
    val label = stringResource(R.string.saathi_typing)
    val loop = rememberInfiniteTransition(label = "typing")
    val time by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(Motion.TYPING_MS, easing = LinearEasing)), label = "typing")
    Row(modifier.padding(vertical = 10.dp).clearAndSetSemantics { contentDescription = label }, Arrangement.spacedBy(5.dp)) {
        repeat(3) { dot ->
            Box(
                Modifier.size(7.dp).graphicsLayer {
                    val at = (time - dot * Motion.TYPING_STAGGER_MS / Motion.TYPING_MS.toFloat() + 1f) % 1f
                    // Up and down during the first half of the loop, then rest.
                    val lift = if (at < 0.5f) kotlin.math.sin(at * 2 * Math.PI).toFloat() else 0f
                    alpha = 0.3f + 0.7f * lift
                    translationY = if (reduced) 0f else -3.dp.toPx() * lift
                }.clip(CircleShape).background(color),
            )
        }
    }
}

/** A light band that keeps sweeping over a photo while it is being read. */
@Composable
fun Modifier.shimmer(): Modifier {
    if (LocalReducedMotion.current) return this
    val loop = rememberInfiniteTransition(label = "shimmer")
    val at by loop.animateFloat(-1f, 2f, infiniteRepeatable(tween(Motion.SHIMMER_MS, easing = LinearEasing)), label = "shimmer")
    return drawWithContent {
        drawContent()
        val x = size.width * at
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.45f), Color.Transparent),
                Offset(x - size.width * 0.4f, 0f), Offset(x + size.width * 0.4f, size.height * 0.3f),
            ),
        )
    }
}

/** Pieces of the answer that arrived together, so each can fade in on its own. */
private class Arrivals(var seen: Int) {
    val batches = mutableListOf<Batch>()

    class Batch(val start: Int, val born: Long)
}

/** The assistant's answer. While [streaming], every new piece fades in and a soft caret blinks at the end. */
@Composable
fun AnswerText(text: String, streaming: Boolean, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val answer = remember(text, accent) { markdown(text, accent) }
    val arrivals = remember { Arrivals(if (streaming) 0 else answer.length) }
    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(streaming) {
        while (streaming) withFrameMillis { now = it }
    }
    if (streaming && answer.length > arrivals.seen) {
        arrivals.batches += Arrivals.Batch(arrivals.seen, now)
        arrivals.seen = answer.length
    }
    arrivals.batches.removeAll { now - it.born >= Motion.STREAM_FADE_MS }
    val fading = if (streaming) arrivals.batches.toList() else emptyList()
    val shown = if (fading.isEmpty()) answer else buildAnnotatedString {
        append(answer)
        fading.forEachIndexed { i, batch ->
            val end = (fading.getOrNull(i + 1)?.start ?: answer.length).coerceAtMost(answer.length)
            val start = batch.start.coerceAtMost(end)
            addStyle(SpanStyle(ink.copy(alpha = ((now - batch.born) / Motion.STREAM_FADE_MS.toFloat()).coerceIn(0f, 1f))), start, end)
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val blink = rememberInfiniteTransition(label = "caret")
    val caret by blink.animateFloat(1f, 0.15f, infiniteRepeatable(tween(Motion.CARET_MS), RepeatMode.Reverse), label = "caret")
    SelectionContainer(modifier) {
        Text(
            shown,
            Modifier.fillMaxWidth().widthIn(max = 640.dp).drawWithContent {
                drawContent()
                val result = layout
                if (streaming && result != null) {
                    val end = result.getCursorRect(result.layoutInput.text.length)
                    drawRoundRect(accent, Offset(end.left + 3.dp.toPx(), end.top + end.height * 0.15f), Size(3.dp.toPx(), end.height * 0.7f), CornerRadius(2.dp.toPx()), alpha = caret)
                }
            },
            ink, style = MaterialTheme.typography.body.forText(text), onTextLayout = { layout = it },
        )
    }
}

private val TOKENS = Regex("""\*\*(.+?)\*\*|\[([^\]]+)]\((https?://[^)\s]+)\)|(https?://[^\s)]+)""")

/** Bold, links and plain numbered lines: all the assistant is asked to use. */
internal fun markdown(answer: String, accent: Color): AnnotatedString = buildAnnotatedString {
    // While the answer is still arriving, a bold part may not be closed yet.
    val text = if (Regex("""\*\*""").findAll(answer).count() % 2 == 0) answer else answer.replaceRange(answer.lastIndexOf("**"), answer.lastIndexOf("**") + 2, "")
    val link = TextLinkStyles(SpanStyle(color = accent))
    var from = 0
    for (token in TOKENS.findAll(text)) {
        append(text.substring(from, token.range.first))
        val (bold, title, target, bare) = token.destructured
        when {
            bold.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(bold) }
            target.isNotEmpty() -> withLink(LinkAnnotation.Url(target, link)) { append(title) }
            else -> withLink(LinkAnnotation.Url(bare.trimEnd('.', ',', '।'), link)) { append(bare) }
        }
        from = token.range.last + 1
    }
    append(text.substring(from))
}

/** Live bars of the voice note being recorded. */
@Composable
fun Waveform(levels: List<Float>, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.drawWithContent {
            val step = 5.dp.toPx()
            val bar = 3.dp.toPx()
            val count = (size.width / step).toInt()
            levels.takeLast(count).reversed().forEachIndexed { i, level ->
                val height = (size.height * level.coerceIn(0.08f, 1f))
                drawRoundRect(color, Offset(size.width - (i + 1) * step, (size.height - height) / 2), Size(bar, height), CornerRadius(bar / 2))
            }
        },
        Alignment.Center,
    ) {}
}
