package com.stripcheck.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.CheckResult
import com.stripcheck.app.data.alerts.medicineName
import com.stripcheck.app.data.db.AlertHit
import com.stripcheck.app.data.match.BatchCompare
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.ui.coverageText
import com.stripcheck.app.ui.listName
import com.stripcheck.app.ui.reasons
import com.stripcheck.app.ui.stateColor
import com.stripcheck.app.ui.stateIcon
import com.stripcheck.app.ui.stateShort
import com.stripcheck.app.ui.stateTint
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.Palette
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.batchStyle
import com.stripcheck.app.ui.theme.failed
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.link
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.words

/** White label with icon and word on the coloured result panel, so the state never depends on colour alone. */
@Composable
fun ResultBadge(state: ResultState, modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    val grow = remember { Animatable(if (reduced) 1f else Motion.BADGE_SCALE) }
    LaunchedEffect(Unit) { grow.animateTo(1f, Motion.badge()) }
    Row(
        modifier.graphicsLayer { scaleX = grow.value; scaleY = grow.value }
            .clip(AppShapes.pill).background(Color.White).heightIn(min = 36.dp).padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        AppIcon(stateIcon(state), null, size = 20.dp, tint = if (state == ResultState.POSSIBLE) Palette.ink else stateColor(state))
        Text(stringResource(if (state == ResultState.NOT_LISTED) R.string.badge_not_on_list else stateShort(state)), color = Palette.ink, style = MaterialTheme.typography.subhead.copy(fontWeight = FontWeight.Bold))
    }
}

/** The state of one row in a list, as a word on its colour. */
@Composable
fun StateTag(state: ResultState, modifier: Modifier = Modifier) {
    val (fill, ink) = when (state) {
        ResultState.FAILED, ResultState.SPURIOUS -> MaterialTheme.colorScheme.failed to Color.White
        ResultState.POSSIBLE -> Palette.turmeric to Palette.ink
        ResultState.NOT_LISTED -> Palette.paleBlue to Palette.deepBlue
    }
    Tag(stringResource(stateShort(state)), fill, ink, modifier)
}

/** Shakes the card and vibrates once when it shows a failed batch. */
@Composable
fun Modifier.alarm(state: ResultState?): Modifier {
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val shake = remember { Animatable(0f) }
    var done by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state) {
        if (done || (state != ResultState.FAILED && state != ResultState.SPURIOUS)) return@LaunchedEffect
        done = true
        haptics.reject()
        if (reduced) return@LaunchedEffect
        val steps = 6 // three times left and right
        shake.animateTo(0f, keyframes {
            durationMillis = Motion.SHAKE_MS
            for (i in 0 until steps) (if (i % 2 == 0) -1f else 1f) at Motion.SHAKE_MS * (2 * i + 1) / (2 * steps) using LinearEasing
        })
    }
    return graphicsLayer { translationX = shake.value * Motion.SHAKE_DP.dp.toPx() }
}

private val StripShape = RoundedCornerShape(22.dp)

/** Short result: state and batch on its colour, then what failed and the source. Used in chat and after reading a bill. */
@Composable
fun ResultCard(check: CheckResult, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val hit = check.top?.hit
    val context = words
    val tint = stateTint(check.state)
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().alarm(check.state).pressable(label = stringResource(R.string.see_details), onClick = onOpen)
                .tint(tint, StripShape).padding(horizontal = 16.dp, vertical = 12.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            AppIcon(stateIcon(check.state), null, size = 26.dp, tint = tint.ink)
            Column(Modifier.weight(1f)) {
                Text(stringResource(stateShort(check.state)), color = tint.ink, style = MaterialTheme.typography.headline.copy(fontWeight = FontWeight.Bold))
                Text(hit?.row?.batchRaw ?: check.query.batch, color = tint.ink, style = batchStyle(15))
                val name = hit?.medicineName ?: check.query.brand.ifBlank { check.query.product }
                if (name.isNotBlank()) Text(name, color = tint.ink, style = MaterialTheme.typography.footnote)
            }
            AppIcon(R.drawable.ln_chevron, null, size = 20.dp, tint = tint.ink)
        }
        if (hit == null) Text(context.coverageText(check.coverage), Modifier.padding(horizontal = 4.dp), MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        else {
            if (check.state == ResultState.POSSIBLE) CompareBatches(check.query.batch, hit.row.batchRaw)
            Text(context.reasons(hit).first(), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.subhead)
            SourceLink(hit, Modifier.padding(horizontal = 4.dp))
        }
    }
}

/** What was typed or read above what the list prints, one tile for each character. The tiles that differ are dark. */
@Composable
fun CompareBatches(yours: String, listed: String, modifier: Modifier = Modifier) {
    val pairs = remember(yours, listed) { BatchCompare.align(yours, listed) }
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        TileLabel(R.string.batch_yours)
        Tiles(yours, pairs.map { it.yours to it.same })
        TileLabel(R.string.batch_in_alert)
        Tiles(listed, pairs.map { it.listed to it.same })
    }
}

@Composable
private fun TileLabel(text: Int) = Text(stringResource(text), style = MaterialTheme.typography.footnote.copy(fontWeight = FontWeight.SemiBold))

private val TileShape = RoundedCornerShape(12.dp)

@Composable
private fun Tiles(batch: String, characters: List<Pair<Char?, Boolean>>) = BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics { text = AnnotatedString(batch) }) {
    val gap = 4.dp
    val largest = 34.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
    // A long batch number goes on in a second line before its characters get too small to compare.
    val perLine = ((maxWidth + gap) / (22.dp + gap)).toInt().coerceAtLeast(1).coerceAtMost(characters.size.coerceAtLeast(1))
    val width = minOf(largest, (maxWidth - gap * (perLine - 1)) / perLine)
    val letter = with(LocalDensity.current) { (width * 0.66f).toSp() }
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        for (line in characters.chunked(perLine)) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for ((character, same) in line) Box(
                Modifier.size(width, width * 1.35f).clip(TileShape).background(if (same) Color.White.copy(alpha = 0.92f) else Palette.ink), Alignment.Center,
            ) {
                Text(character?.toString() ?: "", color = if (same) Palette.ink else Palette.lamp, style = batchStyle(22).copy(fontSize = letter, lineHeight = letter * 1.2f))
            }
        }
    }
}

@Composable
fun SourceLink(hit: AlertHit, modifier: Modifier = Modifier) {
    val context = words
    Row(
        modifier.pressable(label = stringResource(R.string.open_source)) { context.openLink(hit.sourceUrl) }.heightIn(min = Space.touch).padding(vertical = 8.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        AppIcon(R.drawable.ln_open, null, size = 18.dp, tint = MaterialTheme.colorScheme.link)
        Text(
            stringResource(R.string.source_is, context.listName(hit)), Modifier.weight(1f, fill = false),
            MaterialTheme.colorScheme.link, style = MaterialTheme.typography.footnote.copy(fontWeight = FontWeight.SemiBold),
        )
    }
}

fun Context.openLink(url: String) = open(Intent(Intent.ACTION_VIEW, url.toUri()))

/** Opens the dialler with the number filled in. The user presses call. */
fun Context.dial(number: String) = open(Intent(Intent.ACTION_DIAL, "tel:$number".toUri()))

/** Lets the user choose where the text goes. */
fun Context.share(text: String) = open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))

private fun Context.open(intent: Intent) = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
} catch (e: ActivityNotFoundException) {
    Log.w("StripCheck", "No app opens ${intent.data?.scheme} links")
    Unit
}

const val IPC_HELPLINE = "18001803024"
