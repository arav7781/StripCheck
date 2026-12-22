@file:OptIn(ExperimentalTextApi::class)

package com.stripcheck.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.stripcheck.app.R

private val weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

private fun family(font: Int) = FontFamily(
    weights.map { Font(font, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) },
)

private val Inter = family(R.font.inter)
private val Devanagari = family(R.font.noto_sans_devanagari)
private val Newsreader = FontFamily(Font(R.font.newsreader_medium, FontWeight.Medium))
private val Tiro = FontFamily(Font(R.font.tiro_devanagari_hindi, FontWeight.Medium))

/** For batch numbers: O and 0, I and 1 never look alike in it. */
private val Mono = FontFamily(
    listOf(FontWeight.Medium, FontWeight.Bold).map { Font(R.font.jetbrains_mono, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) },
)

private val latin = typography(Inter, Newsreader, 1f, 1f)
private val hindi = typography(Devanagari, Tiro, 1.1f, 1.2f)

fun appTypography(isHindi: Boolean) = if (isHindi) hindi else latin

/** Hindi lines are taller, so vowel marks above and below the letters are not cut. */
private fun typography(text: FontFamily, titles: FontFamily, stretch: Float, titleStretch: Float): Typography {
    fun style(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0, family: FontFamily = text, taller: Float = stretch) = TextStyle(
        fontFamily = family, fontSize = size.sp, lineHeight = (line * taller).sp, fontWeight = weight, letterSpacing = spacing.sp,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
    fun title(size: Int, line: Int, spacing: Double = 0.0) = style(size, line, FontWeight.Medium, if (titles == Tiro) 0.0 else spacing, titles, titleStretch)
        .copy(lineBreak = LineBreak.Heading) // lines of about the same length
    return Typography(
        headlineLarge = title(38, 42, -0.6),
        headlineMedium = title(33, 37, -0.4),
        headlineSmall = title(28, 33),
        titleLarge = style(17, 25, FontWeight.Bold),
        titleMedium = style(16, 23, FontWeight.SemiBold),
        bodyLarge = style(16, 24, FontWeight.Normal),
        bodyMedium = style(15, 22, FontWeight.Normal),
        bodySmall = style(14, 20, FontWeight.Normal),
        labelLarge = style(17, 24, FontWeight.Bold),
        labelMedium = style(16, 22, FontWeight.SemiBold),
        labelSmall = style(12, 16, FontWeight.SemiBold),
    )
}

/** A page's own title. */
val Typography.largeTitle get() = headlineLarge

/** What a result says. */
val Typography.verdict get() = headlineMedium
val Typography.serif get() = headlineSmall
val Typography.title2 get() = titleLarge
val Typography.headline get() = titleMedium
val Typography.body get() = bodyLarge
val Typography.subhead get() = bodyMedium
val Typography.footnote get() = bodySmall
val Typography.caption get() = labelSmall

/** A batch number, always in the same letters whatever the language. */
fun batchStyle(size: Int, weight: FontWeight = FontWeight.Bold) = TextStyle(
    fontFamily = Mono, fontSize = size.sp, lineHeight = (size * 1.35f).sp, fontWeight = weight,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

fun isDevanagari(text: String) = text.any { it in '\u0900'..'\u097F' }

/** The Hindi version of this style when [text] is Hindi. Chat answers can be Hindi in an English app. */
fun TextStyle.forText(text: String): TextStyle =
    if (isDevanagari(text) && fontFamily != Devanagari) copy(fontFamily = Devanagari, lineHeight = lineHeight * 1.1f) else this
