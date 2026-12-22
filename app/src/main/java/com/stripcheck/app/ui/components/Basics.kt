package com.stripcheck.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stripcheck.app.R
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.separator
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.theme.track

/** Tap target that shrinks a little under the finger, as every button and card does. */
@Composable
fun Modifier.pressable(
    enabled: Boolean = true,
    label: String? = null,
    role: Role? = Role.Button,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    val press by animateFloatAsState(if (pressed) 1f else 0f, if (pressed) Motion.press() else Motion.release(), label = "press")
    return graphicsLayer {
        val scale = if (reduced) 1f else 1f - (1f - Motion.PRESSED_SCALE) * press
        scaleX = scale
        scaleY = scale
        alpha = 1f - (1f - Motion.PRESSED_ALPHA) * press.coerceIn(0f, 1f)
    }.combinedClickable(
        interactionSource = touches, indication = null, enabled = enabled, onClickLabel = label, role = role,
        onLongClick = onLongClick, onClick = onClick,
    )
}

@Composable
fun AppIcon(@DrawableRes icon: Int, description: String?, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalContentColor.current) {
    Icon(painterResource(icon), description, modifier.size(size), tint)
}

/** An icon alone, always at least 48 dp to touch. */
@Composable
fun IconButton(
    @DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary, enabled: Boolean = true, size: Dp = 24.dp,
) {
    Box(modifier.size(Space.touch).pressable(enabled = enabled, onClick = onClick), Alignment.Center) {
        AppIcon(icon, description, size = size, tint = if (enabled) tint else tint.copy(alpha = 0.35f))
    }
}

enum class ButtonKind { FILLED, TINTED, PLAIN, DESTRUCTIVE }

@Composable
fun AppButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: ButtonKind = ButtonKind.FILLED,
    @DrawableRes icon: Int? = null, enabled: Boolean = true, busy: Boolean = false, shape: Shape = AppShapes.button,
) {
    val colors = MaterialTheme.colorScheme
    val (fill, ink) = when (kind) {
        ButtonKind.FILLED -> colors.primary to colors.onPrimary
        ButtonKind.TINTED -> colors.primaryContainer to colors.primary
        ButtonKind.PLAIN -> Color.Transparent to colors.primary
        ButtonKind.DESTRUCTIVE -> colors.error.copy(alpha = 0.14f) to colors.error
    }
    Row(
        modifier
            .pressable(enabled = enabled && !busy, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clip(shape).background(fill)
            .heightIn(min = 50.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), ink, strokeWidth = 2.dp)
        else if (icon != null) AppIcon(icon, null, size = 20.dp, tint = ink)
        Text(text, color = ink, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/** Fully round, for short actions and suggestions. */
@Composable
fun PillButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null,
    kind: ButtonKind = ButtonKind.TINTED, enabled: Boolean = true, busy: Boolean = false,
) = AppButton(text, onClick, modifier, kind, icon, enabled, busy, AppShapes.pill)

@Composable
fun AppCard(modifier: Modifier = Modifier, padding: Dp = 16.dp, color: Color = MaterialTheme.colorScheme.surface, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(AppShapes.card).background(color).padding(padding), content = content)
}

/** A grouped inset list, as in iOS settings. */
@Composable
fun Group(title: String? = null, note: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = Space.screen)) {
        if (title != null) SectionTitle(title)
        AppCard(padding = 0.dp, content = content)
        if (note != null) Text(
            note, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote,
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text, Modifier.weight(1f).semantics { heading() }, MaterialTheme.colorScheme.secondaryText,
            style = MaterialTheme.typography.subhead,
        )
        trailing()
    }
}

@Composable
fun RowDivider(inset: Dp = 16.dp) = HorizontalDivider(Modifier.padding(start = inset), 0.5.dp, MaterialTheme.colorScheme.separator)

/** One line of a grouped list. */
@Composable
fun ListRow(
    title: String, modifier: Modifier = Modifier, subtitle: String? = null, @DrawableRes icon: Int? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary, onClick: (() -> Unit)? = null, chevron: Boolean = onClick != null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier)
            .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        if (icon != null) AppIcon(icon, null, size = 20.dp, tint = iconTint)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.body)
            if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        }
        trailing()
        if (chevron) AppIcon(R.drawable.ic_chevron_right, null, size = 20.dp, tint = MaterialTheme.colorScheme.secondaryText)
    }
}

/** A coloured disc with an icon, used at the head of cards and pages. */
@Composable
fun IconDisc(@DrawableRes icon: Int, color: Color, modifier: Modifier = Modifier, size: Dp = 44.dp, filled: Boolean = false, description: String? = null) {
    Box(modifier.size(size).clip(AppShapes.pill).background(if (filled) color else color.copy(alpha = 0.14f)), Alignment.Center) {
        AppIcon(icon, description, size = size * 0.55f, tint = if (filled) Color.White else color)
    }
}

@Composable
fun <T> SegmentedControl(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHaptics.current
    val colors = MaterialTheme.colorScheme
    Row(modifier.clip(AppShapes.field).background(colors.track).padding(2.dp).selectableGroup()) {
        for ((value, text) in options) {
            val on = value == selected
            val show by animateFloatAsState(if (on) 1f else 0f, Motion.default(), label = "segment")
            Box(
                Modifier.weight(1f).clip(AppShapes.field)
                    .background(colors.surface.copy(alpha = show.coerceIn(0f, 1f)))
                    .selectable(on, role = Role.Tab) { if (!on) { haptics.tick(); onSelect(value) } }
                    .heightIn(min = Space.touch).padding(horizontal = 8.dp, vertical = 8.dp),
                Alignment.Center,
            ) { Text(text, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center) }
        }
    }
}

/** Rows of a long list look like one card, although each is a list item of its own. */
fun rowShape(index: Int, count: Int): Shape {
    val top = if (index == 0) 20.dp else 0.dp
    val bottom = if (index == count - 1) 20.dp else 0.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

/** A note with an icon in the margin. Used for the "not listed does not mean safe" lines. */
@Composable
fun NoteCard(@DrawableRes icon: Int, text: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(AppShapes.card).background(color.copy(alpha = 0.10f)).padding(16.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        AppIcon(icon, null, size = 20.dp, tint = color)
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.subhead)
    }
}

@Composable
fun EmptyState(@DrawableRes icon: Int, title: String, text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
    ) {
        IconDisc(icon, MaterialTheme.colorScheme.primary, size = 64.dp)
        Text(title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headline, textAlign = TextAlign.Center)
        Text(text, color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead, textAlign = TextAlign.Center)
        Box(Modifier.padding(top = 8.dp)) { action() }
    }
}

@Composable
fun OnColor(color: Color, content: @Composable () -> Unit) = CompositionLocalProvider(LocalContentColor provides color, content = content)

@Composable
fun Gap(width: Dp) = Box(Modifier.width(width))
