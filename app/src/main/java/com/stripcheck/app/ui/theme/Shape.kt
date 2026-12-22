package com.stripcheck.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object AppShapes {
    /** The large panels: the strip on Home, the result, the scanner's panel. */
    val panel = RoundedCornerShape(34.dp)
    val card = RoundedCornerShape(28.dp)
    val field = RoundedCornerShape(18.dp)
    val pill = CircleShape
    val question = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomEnd = 8.dp, bottomStart = 26.dp)
    val answer = RoundedCornerShape(topStart = 8.dp, topEnd = 30.dp, bottomEnd = 30.dp, bottomStart = 30.dp)
    val sheet = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)
}

val MaterialShapes = Shapes(small = AppShapes.field, medium = AppShapes.card, large = AppShapes.panel)

object Space {
    /** Left and right margin of every screen. */
    val screen = 20.dp
    val betweenCards = 12.dp

    /** Smallest size of anything that can be tapped. */
    val touch = 48.dp
    val topBar = 64.dp

    /** The floating tab bar, and the gap under it. */
    val tabBar = 72.dp
    val tabGap = 12.dp
}
