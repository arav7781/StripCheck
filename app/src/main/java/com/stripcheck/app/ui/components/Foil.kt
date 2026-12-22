package com.stripcheck.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.stripcheck.app.ui.theme.batchStyle
import kotlin.math.absoluteValue

private val Print = Color(0xFF4A4238)
private val Tablet = Color(0xFFE98B6A)

/** A bubble whose tablet has been taken. */
private val Taken = Color(0xFFCFC6B6)
private val TabletColors = listOf(Tablet, Color(0xFFF1EADC), Color(0xFF7FB3A5), Color(0xFFF2C063), Color(0xFFB9CDE6))

/** The same medicine always gets the same colour. It has no meaning, it only tells rows apart. */
fun tabletColor(name: String) = TabletColors[(name.lowercase().hashCode() % TabletColors.size).absoluteValue]

/** The print belongs to the picture, so it does not grow with the phone's font size. */
@Composable
private fun Printed(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density), content = content)

/** A strip with twelve tablets, three of them taken. A picture, so screen readers skip it. */
@Composable
fun StripPicture(batch: String, expiry: String, modifier: Modifier = Modifier) = Printed {
    Column(
        modifier.fillMaxWidth().clearAndSetSemantics {}.foil(RoundedCornerShape(22.dp)).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 10.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        for (row in 0..1) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp)) {
            for (i in 0..5) Dome(if (row == 1 && i > 2) Taken else Tablet, Modifier.weight(1f).aspectRatio(1f))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text("B.No. $batch", color = Print, style = batchStyle(12), maxLines = 1)
            Text("EXP $expiry", color = Print, style = batchStyle(12), maxLines = 1)
        }
    }
}

/** The end of a strip, with the print as it was read or typed. */
@Composable
fun StripPrint(batch: String, expiry: String, modifier: Modifier = Modifier) = Printed {
    Row(
        modifier.fillMaxWidth().clearAndSetSemantics {}.foil(RoundedCornerShape(26.dp)).padding(horizontal = 18.dp, vertical = 16.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        repeat(2) { Dome(Tablet, Modifier.size(42.dp)) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            for (line in listOf("B.No. ${batch.ifBlank { "........" }}", "EXP ${expiry.ifBlank { "../...." }}")) {
                Text(line, color = Print, style = batchStyle(16), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
            }
        }
    }
}
