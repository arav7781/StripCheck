package com.stripcheck.app.ui.components

import android.graphics.Color
import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.stripcheck.app.R
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.separator
import com.stripcheck.app.ui.theme.serif
import kotlinx.coroutines.launch

/** A bottom sheet with the app's own motion. Material's sheet has a fixed one. */
@Composable
fun AppSheet(open: Boolean, onClose: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    var mounted by remember { mutableStateOf(open) }
    val slide = remember { Animatable(0f) }
    val scrim = remember { Animatable(0f) }
    val reduced = LocalReducedMotion.current
    LaunchedEffect(open) {
        if (open) mounted = true
        val to = if (open) 1f else 0f
        launch { scrim.animateTo(to, tween(if (reduced) Motion.REDUCED_MS else Motion.SCRIM_MS)) }
        slide.animateTo(to, tween(if (reduced) Motion.REDUCED_MS else Motion.SHEET_MS, easing = Motion.ios))
        if (!open) mounted = false
    }
    if (!open && !mounted) return

    val page = LocalActivity.current?.window
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
            window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            // The scanner has light icons on its dark picture, every other page dark ones.
            window?.clearBars(darkIcons = page == null || WindowCompat.getInsetsController(page, page.decorView).isAppearanceLightStatusBars)
        }
        val black = MaterialTheme.colorScheme.scrim
        var height by remember { mutableFloatStateOf(0f) }
        var pulled by remember { mutableFloatStateOf(0f) }
        val scope = rememberCoroutineScope()
        val pull = Modifier.draggable(
            rememberDraggableState { pulled = (pulled + it).coerceAtLeast(0f) }, Orientation.Vertical,
            onDragStopped = { speed ->
                if (pulled > height / 3 || speed > 1500f) onClose()
                else scope.launch { Animatable(pulled).animateTo(0f, Motion.default()) { pulled = value } }
            },
        )
        NoScene { Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize().drawBehind { drawRect(black, alpha = Motion.SCRIM_ALPHA * scrim.value) }
                    .pointerInput(Unit) { detectTapGestures { onClose() } },
            )
            Column(
                Modifier.align(Alignment.BottomCenter).statusBarsPadding().padding(top = 12.dp).widthIn(max = 640.dp).fillMaxWidth()
                    .onSizeChanged { height = it.height.toFloat() }
                    .graphicsLayer {
                        if (reduced) alpha = slide.value else translationY = (1f - slide.value) * size.height + pulled
                    }
                    .clip(AppShapes.sheet).background(MaterialTheme.colorScheme.background)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics { dismiss { onClose(); true } },
            ) {
                Box(pull.fillMaxWidth().padding(vertical = 8.dp), Alignment.Center) {
                    Box(Modifier.size(36.dp, 5.dp).clip(AppShapes.pill).background(MaterialTheme.colorScheme.separator))
                }
                Box(pull.fillMaxWidth().padding(start = Space.screen + 4.dp, end = 4.dp)) {
                    Text(
                        title, Modifier.align(Alignment.CenterStart).padding(end = 52.dp).semantics { heading() },
                        style = MaterialTheme.typography.serif,
                    )
                    IconButton(R.drawable.ln_close, stringResource(R.string.close), onClose, Modifier.align(Alignment.CenterEnd))
                }
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                        .padding(horizontal = Space.screen).padding(top = 8.dp, bottom = 16.dp),
                    Arrangement.spacedBy(Space.betweenCards), content = content,
                )
            }
        } }
    }
}

/** Lets the page and the sheet show behind the clock and the phone's own buttons. Up to Android 14 a dialog has black bars there. */
@Suppress("DEPRECATION")
private fun Window.clearBars(darkIcons: Boolean) {
    addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
    statusBarColor = Color.TRANSPARENT
    navigationBarColor = Color.TRANSPARENT
    if (Build.VERSION.SDK_INT >= 29) isNavigationBarContrastEnforced = false
    val icons = WindowCompat.getInsetsController(this, decorView)
    icons.isAppearanceLightStatusBars = darkIcons
    icons.isAppearanceLightNavigationBars = true // these lie on the sheet
}

/** The last value that was not null, so a sheet keeps its text while it slides away. */
@Composable
fun <T : Any> rememberLast(value: T?): T? {
    val last = remember { mutableStateOf(value) }
    if (value != null) last.value = value
    return value ?: last.value
}
