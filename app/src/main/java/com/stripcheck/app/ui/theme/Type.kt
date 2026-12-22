@file:OptIn(ExperimentalTextApi::class)

package com.stripcheck.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.stripcheck.app.R

private val weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

private fun family(font: Int) = FontFamily(
    weights.map { Font(font, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) },
)

private val Inter = family(R.font.inter)
private val Devanagari = family(R.font.noto_sans_devanagari)

private val latin = typography(Inter, 1f)
private val hindi = typography(Devanagari, 1.2f)

fun appTypography(isHindi: Boolean) = if (isHindi) hindi else latin

/** Hindi lines are 20% taller, so vowel marks above and below the letters are not cut. */
private fun typography(family: FontFamily, stretch: Float): Typography {
    fun style(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) = TextStyle(
        fontFamily = family, fontSize = size.sp, lineHeight = (line * stretch).sp, fontWeight = weight, letterSpacing = spacing.sp,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
    val body = style(17, 24, FontWeight.Normal)
    val headline = style(17, 22, FontWeight.SemiBold)
    return Typography(
        headlineLarge = style(34, 41, FontWeight.Bold, -0.4),
        titleLarge = style(22, 28, FontWeight.Bold, -0.4),
        titleMedium = headline,
        bodyLarge = body,
        bodyMedium = style(15, 20, FontWeight.Normal),
        bodySmall = style(13, 18, FontWeight.Normal),
        labelLarge = headline,
        labelMedium = style(13, 18, FontWeight.Medium),
        labelSmall = style(12, 16, FontWeight.Medium),
    )
}

val Typography.largeTitle get() = headlineLarge
val Typography.title2 get() = titleLarge
val Typography.headline get() = titleMedium
val Typography.body get() = bodyLarge
val Typography.subhead get() = bodyMedium
val Typography.footnote get() = bodySmall
val Typography.caption get() = labelSmall

fun isDevanagari(text: String) = text.any { it in '\u0900'..'\u097F' }

/** The Hindi version of this style when [text] is Hindi. Chat answers can be Hindi in an English app. */
fun TextStyle.forText(text: String): TextStyle =
    if (isDevanagari(text) && fontFamily != Devanagari) copy(fontFamily = Devanagari, lineHeight = lineHeight * 1.2f) else this
