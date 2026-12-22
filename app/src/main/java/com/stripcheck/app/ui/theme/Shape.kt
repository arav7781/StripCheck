package com.stripcheck.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object AppShapes {
    val card = RoundedCornerShape(20.dp)
    val button = RoundedCornerShape(14.dp)
    val pill = CircleShape
    val bubble = RoundedCornerShape(20.dp)
    val composer = RoundedCornerShape(24.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val field = RoundedCornerShape(12.dp)
}

val MaterialShapes = Shapes(small = AppShapes.field, medium = AppShapes.button, large = AppShapes.card)

object Space {
    /** Left and right margin of every screen. */
    val screen = 16.dp
    val betweenCards = 12.dp

    /** Smallest size of anything that can be tapped. */
    val touch = 48.dp
    val topBar = 52.dp
    val tabBar = 60.dp
}
