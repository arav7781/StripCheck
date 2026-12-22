package com.stripcheck.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stripcheck.app.R
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.caption
import com.stripcheck.app.ui.theme.failed
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.largeTitle
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.separator
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/** Frosted glass over whatever [state] records. Android 11 and older get a nearly solid colour instead. */
@Composable
fun Modifier.glass(state: HazeState): Modifier {
    val surface = MaterialTheme.colorScheme.surface
    val style = remember(surface) {
        HazeBlurStyle {
            blurRadius(24.dp)
            colorEffects(listOf(HazeColorEffect.tint(surface.copy(alpha = 0.72f))))
            noiseFactor(0f)
            backgroundColor(surface)
            fallbackColorEffect(HazeColorEffect.tint(surface.copy(alpha = 0.94f)))
        }
    }
    return hazeBlur(input = HazeInput.Sources(state), style = style)
}

@Composable
fun Hairline(modifier: Modifier = Modifier) = HorizontalDivider(modifier, 0.5.dp, MaterialTheme.colorScheme.separator)

/** Room that scrolling content must leave at the bottom: the tab bar, or only the system bar on pushed screens. */
val LocalBottomSpace = compositionLocalOf { 0.dp }

@Composable
fun systemBottom(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** A scrolling page whose large title shrinks into the frosted top bar. */
@Composable
fun Page(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    largeTitle: Boolean = true,
    list: LazyListState = rememberLazyListState(),
    spacing: Dp = Space.betweenCards,
    actions: @Composable RowScope.() -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val glass = rememberHazeState()
    val fold = with(LocalDensity.current) { Motion.TITLE_COLLAPSE_DP.dp.toPx() }
    val folded by remember(list, fold) {
        derivedStateOf { if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / fold).coerceIn(0f, 1f) }
    }
    val reduced = LocalReducedMotion.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            Modifier.fillMaxSize().hazeSource(glass),
            list,
            PaddingValues(top = top + Space.topBar, bottom = LocalBottomSpace.current + 24.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item("title") {
                if (largeTitle) Text(
                    title,
                    Modifier.fillMaxWidth().padding(horizontal = Space.screen).padding(bottom = 4.dp).semantics { heading() }.graphicsLayer {
                        alpha = 1f - folded
                        translationY = if (reduced) 0f else -12.dp.toPx() * folded
                    },
                    style = MaterialTheme.typography.largeTitle,
                ) else Box(Modifier.height(1.dp))
            }
            content()
        }
        TopBar(title, glass, { folded }, if (largeTitle) ({ folded }) else ({ 1f }), onBack, actions)
        overlay()
    }
}

@Composable
private fun TopBar(
    title: String, glass: HazeState, glassAlpha: () -> Float, titleAlpha: () -> Float, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit,
) {
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().graphicsLayer { alpha = glassAlpha() }.glass(glass)) {
            Hairline(Modifier.align(Alignment.BottomCenter))
        }
        Box(Modifier.statusBarsPadding().fillMaxWidth().height(Space.topBar).padding(horizontal = 4.dp)) {
            if (onBack != null) IconButton(R.drawable.ic_arrow_back, stringResource(R.string.back), onBack, Modifier.align(Alignment.CenterStart))
            Text(
                title,
                // The large title is the heading for screen readers; this one only repeats it.
                Modifier.align(Alignment.Center).padding(horizontal = 96.dp).graphicsLayer { alpha = titleAlpha() }.clearAndSetSemantics {},
                style = MaterialTheme.typography.headline, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

data class TabItem(val label: Int, val icon: Int, val selectedIcon: Int, val alert: Boolean = false)

@Composable
fun TabBar(items: List<TabItem>, selected: Int, glass: HazeState, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHaptics.current
    val reduced = LocalReducedMotion.current
    // Five labels share one line, so they grow only a little with the phone's font size. Screen readers get the full text.
    val density = LocalDensity.current
    val labels = remember(density) { Density(density.density, density.fontScale.coerceAtMost(1.15f)) }
    Column(modifier.fillMaxWidth().glass(glass)) {
        Hairline()
        Row(Modifier.fillMaxWidth().widthIn(max = 640.dp).align(Alignment.CenterHorizontally).selectableGroup()) {
            items.forEachIndexed { index, item ->
                val on = index == selected
                val tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryText
                val scale by animateFloatAsState(if (on || reduced) 1f else Motion.TAB_ICON_SCALE, Motion.default(), label = "tab")
                val alertText = if (item.alert) stringResource(R.string.tab_has_warning) else null
                Column(
                    Modifier.weight(1f).height(Space.tabBar)
                        .selectable(on, interactionSource = null, indication = null, role = Role.Tab) {
                            haptics.tick()
                            onSelect(index)
                        },
                    Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
                        AppIcon(if (on) item.selectedIcon else item.icon, alertText, tint = tint)
                        if (item.alert) Box(
                            Modifier.align(Alignment.TopEnd).size(9.dp).clip(CircleShape).background(MaterialTheme.colorScheme.failed),
                        )
                    }
                    CompositionLocalProvider(LocalDensity provides labels) {
                        Text(stringResource(item.label), color = tint, style = MaterialTheme.typography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Box(Modifier.height(systemBottom()))
    }
}
