package com.stripcheck.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stripcheck.app.R
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.Palette
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.caption
import com.stripcheck.app.ui.theme.failed
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.largeTitle

/** The floating tab bar of the page that is open, or null on pages without one. */
val LocalTabBar = compositionLocalOf<(@Composable () -> Unit)?> { null }

@Composable
fun systemTop(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

/** How much of the bottom of a page the system's bar, and the tab bar if there is one, stand on. */
@Composable
fun pageBottom(): Dp = systemBottom() + if (LocalTabBar.current != null) Space.tabGap + Space.tabBar else 0.dp

@Composable
fun systemBottom(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/**
 * A scrolling page. A tab page starts with its large title and ends with the tab bar. A page opened from another one has a
 * row at the top with a back button, and may have [foot] buttons that stay in place.
 */
@Composable
fun Page(
    backdrop: Backdrop,
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    largeTitle: Boolean = true,
    list: LazyListState = rememberLazyListState(),
    spacing: Dp = Space.betweenCards,
    actions: @Composable RowScope.() -> Unit = {},
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) = Scene(backdrop, modifier) {
    val tabs = LocalTabBar.current
    val top = systemTop()
    val bottom = systemBottom()
    var footHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    // While typing, the page ends above the keyboard and the buttons at the bottom make room.
    var inField by remember { mutableStateOf(false) }
    val keyboardOpen = WindowInsets.ime.getBottom(density) > 0
    val typing = keyboardOpen && inField
    // Android ignores a request to close the keyboard while a system message has the focus. Then the keyboard of the page before is still open here.
    val keyboard = LocalSoftwareKeyboardController.current
    val inFront = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(keyboardOpen, inField, inFront) { if (keyboardOpen && !inField && inFront) keyboard?.hide() }
    val under = when {
        typing -> 0.dp
        foot != null -> with(density) { footHeight.toDp() }
        tabs != null -> bottom + Space.tabGap + Space.tabBar
        else -> bottom
    }
    LazyColumn(
        Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxSize().imePadding().onFocusChanged { inField = it.hasFocus }, list,
        PaddingValues(Space.screen, top + if (onBack != null) Space.topBar else 14.dp, Space.screen, under + 20.dp),
        verticalArrangement = Arrangement.spacedBy(spacing), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (largeTitle && title.isNotEmpty()) item("title") {
            Row(Modifier.fillMaxWidth().heightIn(min = Space.touch).padding(bottom = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.largeTitle)
                if (onBack == null) actions()
            }
        }
        content()
    }
    // What scrolls away fades out before it reaches the buttons and the clock.
    val scrolled by remember(list) { derivedStateOf { list.canScrollBackward } }
    val more by remember(list) { derivedStateOf { list.canScrollForward } }
    Fade(scrolled, top + if (onBack != null) Space.topBar else 8.dp, backdrop.ground, down = false, Modifier.align(Alignment.TopCenter))
    // At the bottom it fades out before the buttons, or under the tab bar, so nothing shows below that.
    if (!typing && (foot != null || tabs != null)) {
        Fade(more, if (foot != null) under + 24.dp else bottom + Space.tabGap + Space.tabBar * 0.7f, backdrop.ground, down = true, Modifier.align(Alignment.BottomCenter))
    }

    if (onBack != null) PageBar(if (largeTitle) "" else title, onBack, Modifier.align(Alignment.TopCenter), actions = actions)
    if (typing) Unit else if (foot != null) Column(
        Modifier.align(Alignment.BottomCenter).onSizeChanged { footHeight = it.height }.widthIn(max = 640.dp).fillMaxWidth()
            .padding(horizontal = Space.screen).padding(top = 8.dp, bottom = bottom + 14.dp),
        Arrangement.spacedBy(10.dp), content = foot,
    ) else if (tabs != null) Box(Modifier.align(Alignment.BottomCenter)) { tabs() }
    overlay()
}

@Composable
private fun Fade(on: Boolean, height: Dp, color: Color, down: Boolean, modifier: Modifier) {
    val alpha by animateFloatAsState(if (on) 1f else 0f, label = "fade")
    Box(
        modifier.fillMaxWidth().height(height).graphicsLayer { this.alpha = alpha }.drawBehind {
            val clear = color.copy(alpha = 0f)
            val solid = color.copy(alpha = 0.96f)
            drawRect(if (down) Brush.verticalGradient(0f to clear, 0.5f to solid, 1f to color) else Brush.verticalGradient(0f to color, 0.74f to solid, 1f to clear))
        },
    )
}

/** Back, a short title in the middle, and up to two actions. */
@Composable
fun PageBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, dark: Boolean = false, live: Boolean = false, actions: @Composable RowScope.() -> Unit = {}) {
    Box(modifier.statusBarsPadding().fillMaxWidth().height(Space.topBar).padding(horizontal = Space.screen)) {
        GlassButton(R.drawable.ln_back, stringResource(R.string.back), onBack, Modifier.align(Alignment.CenterStart), dark, live, if (dark) Color.White else Palette.ink)
        if (title.isNotEmpty()) Text(
            title, Modifier.align(Alignment.Center).padding(horizontal = 104.dp).semantics { heading() },
            style = MaterialTheme.typography.headline, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.align(Alignment.CenterEnd), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, actions)
    }
}

data class TabItem(val label: Int, val icon: Int, val alert: Boolean = false)

/** Two tabs, the scan button, two tabs. [selected] is an index in [items]. */
@Composable
fun TabBar(items: List<TabItem>, selected: Int, onSelect: (Int) -> Unit, onScan: () -> Unit) {
    val haptics = LocalHaptics.current
    // The labels share one line, so they grow only a little with the phone's font size. Screen readers get the full text.
    val density = LocalDensity.current
    val labels = remember(density) { Density(density.density, density.fontScale.coerceAtMost(1.15f)) }
    val tab = @Composable { index: Int, modifier: Modifier ->
        val item = items[index]
        val on = index == selected
        val alertText = if (item.alert) stringResource(R.string.tab_has_warning) else null
        Column(
            modifier.height(56.dp).clip(AppShapes.pill).background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .selectable(on, interactionSource = null, indication = null, role = Role.Tab) { haptics.tick(); onSelect(index) },
            Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            val tint = if (on) Palette.ink else Palette.bark
            Box {
                AppIcon(item.icon, alertText, size = 23.dp, tint = tint)
                if (item.alert) Box(Modifier.align(Alignment.TopEnd).size(9.dp).clip(AppShapes.pill).background(MaterialTheme.colorScheme.failed))
            }
            CompositionLocalProvider(LocalDensity provides labels) {
                Text(stringResource(item.label), color = tint, style = MaterialTheme.typography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    Row(
        Modifier.padding(horizontal = 16.dp).padding(bottom = systemBottom() + Space.tabGap).widthIn(max = 480.dp).fillMaxWidth()
            .glass(AppShapes.pill).height(Space.tabBar).padding(horizontal = 8.dp).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tab(0, Modifier.weight(1f))
        tab(1, Modifier.weight(1f))
        Box(Modifier.weight(1f), Alignment.Center) {
            Box(Modifier.size(58.dp).pressable { haptics.click(); onScan() }.clay(), Alignment.Center) {
                AppIcon(R.drawable.ln_scan, stringResource(R.string.tab_scan), size = 26.dp, tint = Palette.ink)
            }
        }
        tab(2, Modifier.weight(1f))
        tab(3, Modifier.weight(1f))
    }
}
