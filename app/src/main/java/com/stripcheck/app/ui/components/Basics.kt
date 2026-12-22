package com.stripcheck.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.stripcheck.app.R
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.Palette
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.failed
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.link
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.separator
import com.stripcheck.app.ui.theme.serif
import com.stripcheck.app.ui.theme.subhead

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
        compositingStrategy = CompositingStrategy.ModulateAlpha // a faded layer of its own would cut the shadow off
        val scale = if (reduced) 1f else 1f - (1f - Motion.PRESSED_SCALE) * press
        scaleX = scale
        scaleY = scale
        alpha = 1f - (1f - Motion.PRESSED_ALPHA) * press.coerceIn(0f, 1f)
    }.combinedClickable(
        interactionSource = touches, indication = null, enabled = enabled, onClickLabel = label, role = role,
        onLongClick = onLongClick, onClick = onClick,
    )
}

/** How a button looks while it cannot be used. */
fun Modifier.faded(faded: Boolean): Modifier = if (!faded) this else graphicsLayer {
    compositingStrategy = CompositingStrategy.ModulateAlpha
    alpha = 0.45f
}

@Composable
fun AppIcon(@DrawableRes icon: Int, description: String?, modifier: Modifier = Modifier, size: Dp = 22.dp, tint: Color = LocalContentColor.current) {
    Icon(painterResource(icon), description, modifier.size(size), tint)
}

/** An icon alone, always at least 48 dp to touch. */
@Composable
fun IconButton(
    @DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current, enabled: Boolean = true, size: Dp = 22.dp,
) {
    Box(modifier.size(Space.touch).pressable(enabled = enabled, onClick = onClick), Alignment.Center) {
        AppIcon(icon, description, size = size, tint = if (enabled) tint else tint.copy(alpha = 0.35f))
    }
}

/** A round glass button, as at the top of every page. */
@Composable
fun GlassButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, dark: Boolean = false, live: Boolean = false, tint: Color = LocalContentColor.current, enabled: Boolean = true) {
    Box(
        modifier.size(Space.touch).pressable(enabled = enabled, onClick = onClick).then(if (dark) Modifier.darkGlass(AppShapes.pill, live) else Modifier.glass(AppShapes.pill)),
        Alignment.Center,
    ) { AppIcon(icon, description, tint = if (enabled) tint else tint.copy(alpha = 0.4f)) }
}

enum class ButtonKind { MAIN, GLASS, PLAIN, DELETE }

@Composable
fun AppButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: ButtonKind = ButtonKind.MAIN,
    @DrawableRes icon: Int? = null, enabled: Boolean = true, busy: Boolean = false,
) {
    val ink = when (kind) {
        ButtonKind.MAIN, ButtonKind.GLASS -> Palette.ink
        ButtonKind.PLAIN -> MaterialTheme.colorScheme.link
        ButtonKind.DELETE -> MaterialTheme.colorScheme.failed
    }
    val look = when (kind) {
        ButtonKind.MAIN -> Modifier.clay()
        ButtonKind.GLASS, ButtonKind.DELETE -> Modifier.glass(AppShapes.pill)
        ButtonKind.PLAIN -> Modifier
    }
    Row(
        modifier.pressable(enabled = enabled && !busy, onClick = onClick).faded(!enabled).then(look)
            .heightIn(min = if (kind == ButtonKind.MAIN) 58.dp else 52.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), ink, strokeWidth = 2.dp)
        else if (icon != null) AppIcon(icon, null, tint = ink)
        Text(text, color = ink, style = if (kind == ButtonKind.MAIN) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }
}

/** A glass card with its text in a column. */
@Composable
fun AppCard(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().glass().padding(horizontal = if (padding == 0.dp) 0.dp else 18.dp, vertical = padding), content = content)
}

/** Rows that belong together, on one piece of glass. */
@Composable
fun Group(title: String? = null, note: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) SectionTitle(title)
        AppCard(padding = 0.dp, content = content)
        if (note != null) Text(
            note, Modifier.padding(start = 6.dp, end = 6.dp, top = 10.dp), MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote,
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 2.dp, bottom = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headline)
        trailing()
    }
}

@Composable
fun RowDivider(inset: Dp = 18.dp) = HorizontalDivider(Modifier.padding(start = inset, end = 18.dp), 1.dp, MaterialTheme.colorScheme.separator)

/** With a large font, things that otherwise stand next to each other go below each other. */
val largeText: Boolean @Composable get() = LocalDensity.current.fontScale > 1.3f

/** One line of a [Group]. */
@Composable
fun ListRow(
    title: String, modifier: Modifier = Modifier, subtitle: String? = null, @DrawableRes icon: Int? = null,
    onClick: (() -> Unit)? = null, @DrawableRes end: Int? = if (onClick != null) R.drawable.ln_chevron else null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier)
            .heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 11.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        if (icon != null) AppIcon(icon, null)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headline)
            if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
            if (trailing != null && largeText) Row(Modifier.padding(top = 6.dp), content = trailing)
        }
        if (trailing != null && !largeText) trailing()
        if (end != null) AppIcon(end, null, size = 20.dp)
    }
}

/** A disc in one solid colour with an icon on it. */
@Composable
fun IconDisc(@DrawableRes icon: Int, color: Color, modifier: Modifier = Modifier, size: Dp = 44.dp, tint: Color = Color.White, description: String? = null) {
    Box(modifier.size(size).clip(AppShapes.pill).background(color), Alignment.Center) { AppIcon(icon, description, size = size * 0.52f, tint = tint) }
}

/** One of a few. The chosen one is ink, on glass or in a hollow. */
@Composable
fun <T> SegmentedControl(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, glass: Boolean = false) {
    val haptics = LocalHaptics.current
    // More than three do not fit next to each other, so they scroll.
    val scroll = options.size > 3
    val scrolling = rememberScrollState()
    Row(
        modifier.then(if (glass) Modifier.glass(AppShapes.pill) else Modifier.well(AppShapes.pill)).padding(5.dp).selectableGroup()
            .then(if (scroll) Modifier.clip(AppShapes.pill).horizontalScroll(scrolling) else Modifier),
        Arrangement.spacedBy(4.dp),
    ) {
        for ((value, text) in options) {
            val on = value == selected
            val show by animateFloatAsState(if (on) 1f else 0f, Motion.default(), label = "segment")
            val amount = show.coerceIn(0f, 1f)
            Box(
                (if (scroll) Modifier.widthIn(min = 92.dp) else Modifier.weight(1f)).clip(AppShapes.pill).background(Palette.ink.copy(alpha = amount))
                    .selectable(on, role = Role.Tab) { if (!on) { haptics.tick(); onSelect(value) } }
                    .heightIn(min = Space.touch).padding(horizontal = 14.dp, vertical = 8.dp),
                Alignment.Center,
            ) { Text(text, color = lerp(Palette.ink, Palette.paper, amount), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String?, on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val haptics = LocalHaptics.current
    Row(
        modifier.fillMaxWidth().toggleable(on, interactionSource = null, indication = null, role = Role.Switch) { haptics.tick(); onChange(it) }
            .heightIn(min = 62.dp).padding(horizontal = 18.dp, vertical = 8.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headline)
            if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        }
        val at by animateDpAsState(if (on) 26.dp else 0.dp, Motion.default(), label = "switch")
        val track by animateFloatAsState(if (on) 1f else 0f, Motion.default(), label = "track")
        Box(Modifier.size(62.dp, 36.dp).clip(AppShapes.pill).background(lerp(Palette.switchOff, Palette.leaf, track.coerceIn(0f, 1f))).padding(3.dp)) {
            Box(Modifier.offset { IntOffset(at.roundToPx(), 0) }.size(30.dp).dropShadow(AppShapes.pill, KnobShadow).clip(AppShapes.pill).background(Palette.glass))
        }
    }
}

private val KnobShadow = Shadow(radius = 7.dp, offset = DpOffset(0.dp, 3.dp), color = Color(0xFF3C2814).copy(alpha = 0.4f))

/** A remark with an icon, on glass. */
@Composable
fun NoteCard(@DrawableRes icon: Int, text: String, color: Color, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().glass().padding(horizontal = 18.dp, vertical = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        AppIcon(icon, null, size = 26.dp, tint = color)
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.body)
    }
}

/** Goes with every result. The app never tells anyone to stop a medicine. */
@Composable
fun CareCard(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().glass().padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        IconDisc(R.drawable.ln_care, Palette.leaf)
        Text(stringResource(R.string.keep_taking), Modifier.weight(1f), style = MaterialTheme.typography.headline)
    }
}

@Composable
fun EmptyState(color: Color, title: String, text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(
        modifier.fillMaxWidth().glass(AppShapes.panel).padding(24.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally,
    ) {
        Dome(color, 72.dp)
        Text(title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.serif, textAlign = TextAlign.Center)
        Text(text, color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead, textAlign = TextAlign.Center)
        Box(Modifier.padding(top = 8.dp)) { action() }
    }
}

/** A short word on a coloured pill: "Failed", "Not listed". */
@Composable
fun Tag(text: String, fill: Color, ink: Color, modifier: Modifier = Modifier) = Text(
    text, modifier.clip(AppShapes.pill).background(fill).padding(horizontal = 11.dp, vertical = 5.dp), ink,
    style = MaterialTheme.typography.footnote.copy(fontWeight = FontWeight.Bold), maxLines = 1,
)

@Composable
fun OnColor(color: Color, content: @Composable () -> Unit) = CompositionLocalProvider(LocalContentColor provides color, content = content)

@Composable
fun Gap(width: Dp) = Box(Modifier.width(width))
