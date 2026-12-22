package com.stripcheck.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlin.math.floor

/** The four tablets of the logo, in the order the lens visits them. It rests on the first. */
private val TABLETS = listOf(Offset(59f, 59f), Offset(21f, 59f), Offset(21f, 21f), Offset(59f, 21f))
private const val DRAWN = 96f
private const val APART = 38f

/**
 * The logo. While [busy], the lens goes from tablet to tablet and the one under it lights up, so waiting looks like checking.
 * When the work is done it goes back to its place, and the logo is whole again.
 */
@Composable
fun Mark(modifier: Modifier = Modifier, size: Dp = 32.dp, busy: Boolean = false, lens: Color = Palette.ink) {
    val reduced = LocalReducedMotion.current
    // Counts tablets: 2.5 is halfway between the third and the fourth.
    val at = remember { Animatable(0f) }
    LaunchedEffect(busy, reduced) {
        when {
            reduced -> at.snapTo(0f)
            busy -> while (true) {
                at.animateTo(floor(at.value + 0.001f) + 1f, tween(Motion.LENS_MOVE_MS, easing = FastOutSlowInEasing))
                if (at.value >= TABLETS.size) at.snapTo(at.value - TABLETS.size)
                delay(Motion.LENS_REST_MS)
            }
            at.value != 0f -> {
                at.animateTo(if (at.value <= 1f) 0f else TABLETS.size.toFloat(), tween(Motion.LENS_HOME_MS, easing = FastOutSlowInEasing))
                at.snapTo(0f)
            }
        }
    }
    Canvas(modifier.size(size)) {
        val from = floor(at.value).toInt()
        val part = at.value - from
        val a = TABLETS[from % TABLETS.size]
        val b = TABLETS[(from + 1) % TABLETS.size]
        val place = a + (b - a) * part
        withTransform({ scale(this@Canvas.size.width / DRAWN, this@Canvas.size.height / DRAWN, Offset.Zero) }) {
            for (tablet in TABLETS) {
                val near = 1f - ((tablet - place).getDistance() / APART).coerceIn(0f, 1f)
                drawCircle(lerp(Palette.turmeric, Palette.clay, near), 11.6f + 0.6f * near, tablet)
            }
            drawCircle(lens, 18.5f, place, style = Stroke(6f))
            drawLine(lens, place + Offset(15f, 15f), place + Offset(24f, 24f), 9f, StrokeCap.Round)
        }
    }
}
