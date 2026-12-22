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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.CheckResult
import com.stripcheck.app.data.alerts.medicineName
import com.stripcheck.app.data.db.AlertHit
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.ui.coverageText
import com.stripcheck.app.ui.listName
import com.stripcheck.app.ui.reasons
import com.stripcheck.app.ui.stateColor
import com.stripcheck.app.ui.stateIcon
import com.stripcheck.app.ui.stateShort
import com.stripcheck.app.ui.stateTitle
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.caption
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.words

/** Coloured label with icon and word, so the state never depends on colour alone. */
@Composable
fun ResultBadge(state: ResultState, modifier: Modifier = Modifier) {
    val color = stateColor(state)
    val reduced = LocalReducedMotion.current
    val grow = remember { Animatable(if (reduced) 1f else Motion.BADGE_SCALE) }
    LaunchedEffect(Unit) { grow.animateTo(1f, Motion.badge()) }
    Row(
        modifier.graphicsLayer { scaleX = grow.value; scaleY = grow.value }
            .clip(AppShapes.pill).background(color.copy(alpha = 0.16f)).padding(start = 8.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        AppIcon(stateIcon(state), null, size = 18.dp, tint = color)
        Text(stringResource(stateShort(state)), style = MaterialTheme.typography.caption)
    }
}

@Composable
fun StatusDot(state: ResultState, modifier: Modifier = Modifier) {
    AppIcon(stateIcon(state), stringResource(stateTitle(state)), modifier, 20.dp, stateColor(state))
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

/** Short result: badge, medicine, what failed, and the source. Used in chat and after reading a bill. */
@Composable
fun ResultCard(check: CheckResult, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val hit = check.top?.hit
    val context = words
    AppCard(modifier.alarm(check.state).pressable(label = stringResource(R.string.see_details), onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ResultBadge(check.state) }
            AppIcon(R.drawable.ic_chevron_right, null, size = 20.dp, tint = MaterialTheme.colorScheme.secondaryText)
        }
        Text(
            hit?.medicineName ?: check.query.brand.ifBlank { check.query.product }.ifBlank { stringResource(R.string.batch_is, check.query.batch) },
            Modifier.padding(top = 10.dp), style = MaterialTheme.typography.headline,
        )
        if (hit == null) {
            Text(context.coverageText(check.coverage), Modifier.padding(top = 4.dp), MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        } else {
            if (check.state == ResultState.POSSIBLE) CompareBatches(check.query.batch, hit.row.batchRaw, Modifier.padding(top = 8.dp))
            else Text(stringResource(R.string.batch_is, hit.row.batchRaw), Modifier.padding(top = 2.dp), MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead)
            Text(context.reasons(hit).first(), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.subhead)
            SourceLink(hit, Modifier.padding(top = 4.dp))
        }
    }
}

/** What was typed or read next to what the alert prints. */
@Composable
fun CompareBatches(yours: String, listed: String, modifier: Modifier = Modifier) {
    val cell = @Composable { label: Int, batch: String, size: Modifier ->
        Column(size.clip(AppShapes.field).background(MaterialTheme.colorScheme.background).padding(12.dp)) {
            Text(stringResource(label), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
            Text(batch, style = MaterialTheme.typography.headline)
        }
    }
    // With large text they stand on top of each other, so a batch number is never split over two lines.
    if (LocalDensity.current.fontScale > 1.3f) Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        cell(R.string.batch_yours, yours, Modifier.fillMaxWidth())
        cell(R.string.batch_in_alert, listed, Modifier.fillMaxWidth())
    } else Row(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        cell(R.string.batch_yours, yours, Modifier.weight(1f))
        cell(R.string.batch_in_alert, listed, Modifier.weight(1f))
    }
}

@Composable
fun SourceLink(hit: AlertHit, modifier: Modifier = Modifier) {
    val context = words
    Row(
        modifier.pressable(label = stringResource(R.string.open_source)) { context.openLink(hit.sourceUrl) }.heightIn(min = Space.touch).padding(vertical = 8.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        AppIcon(R.drawable.ic_open_in_new, null, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(R.string.source_is, context.listName(hit)), Modifier.weight(1f, fill = false),
            MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.footnote,
        )
    }
}

fun Context.openLink(url: String) = open(Intent(Intent.ACTION_VIEW, url.toUri()))

/** Opens the dialler with the number filled in. The user presses call. */
fun Context.dial(number: String) = open(Intent(Intent.ACTION_DIAL, "tel:$number".toUri()))

private fun Context.open(intent: Intent) = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
} catch (e: ActivityNotFoundException) {
    Log.w("StripCheck", "No app opens ${intent.data?.scheme} links")
    Unit
}

const val IPC_HELPLINE = "18001803024"
