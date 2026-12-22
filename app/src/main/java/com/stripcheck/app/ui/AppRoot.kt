package com.stripcheck.app.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.stripcheck.app.AppContainer
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.state
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.data.settings.Settings
import com.stripcheck.app.nav.AlertPage
import com.stripcheck.app.nav.Alerts
import com.stripcheck.app.nav.Cabinet
import com.stripcheck.app.nav.CabinetTab
import com.stripcheck.app.nav.Chat
import com.stripcheck.app.nav.ChatCamera
import com.stripcheck.app.nav.ChatTab
import com.stripcheck.app.nav.Home
import com.stripcheck.app.nav.HomeTab
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.nav.Scan
import com.stripcheck.app.nav.ScanTab
import com.stripcheck.app.nav.SettingsPage
import com.stripcheck.app.nav.SettingsTab
import com.stripcheck.app.ui.components.LocalBottomSpace
import com.stripcheck.app.ui.components.TabBar
import com.stripcheck.app.ui.components.TabItem
import com.stripcheck.app.ui.components.systemBottom
import com.stripcheck.app.ui.screens.AlertScreen
import com.stripcheck.app.ui.screens.AlertsScreen
import com.stripcheck.app.ui.screens.CabinetScreen
import com.stripcheck.app.ui.screens.ChatScreen
import com.stripcheck.app.ui.screens.ChatViewModel
import com.stripcheck.app.ui.screens.HomeScreen
import com.stripcheck.app.ui.screens.OnboardingScreen
import com.stripcheck.app.ui.screens.ResultScreen
import com.stripcheck.app.ui.screens.ScanScreen
import com.stripcheck.app.ui.screens.Scanner
import com.stripcheck.app.ui.screens.SettingsScreen
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.StripCheckTheme
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** [link] is a result to open, from a notification. */
@Composable
fun AppRoot(app: AppContainer, reducedMotion: Boolean, link: MutableStateFlow<ResultRoute?>) {
    val settings by remember { app.settings.settings.map<Settings, Settings?> { it } }.collectAsStateWithLifecycle(null)
    val known = settings
    StripCheckTheme(reducedMotion, known?.haptics ?: true) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val scope = rememberCoroutineScope()
            when (known?.onboarded) {
                null -> Unit // one frame, while the settings are read
                false -> OnboardingScreen(app) { scope.launch { app.settings.setOnboarded(true) } }
                true -> Tabs(app, link)
            }
        }
    }
}

private val TABS = listOf(HomeTab, ScanTab, ChatTab, CabinetTab, SettingsTab)

@Composable
private fun Tabs(app: AppContainer, link: MutableStateFlow<ResultRoute?>) {
    val nav = rememberNavController()
    val reduced = LocalReducedMotion.current
    val glass = rememberHazeState()
    // Owned by the activity: the conversation and the chat's camera share it.
    val chat = viewModel { ChatViewModel(app) }
    var openKey by remember { mutableStateOf(false) }
    val listed by remember { app.db.cabinet().medicines().map { all -> all.any { it.state() != ResultState.NOT_LISTED } } }.collectAsStateWithLifecycle(false)
    val entry by nav.currentBackStackEntryAsState()
    val tab = TABS.indexOfFirst { t -> entry?.destination?.hierarchy?.any { it.hasRoute(t::class) } == true }

    // A page never opens under the keyboard of the page before it.
    val focus = LocalFocusManager.current
    LaunchedEffect(entry?.id) { focus.clearFocus() }

    val target by link.collectAsStateWithLifecycle()
    LaunchedEffect(target) {
        target?.let {
            link.value = null
            nav.navigate(it) { launchSingleTop = true }
        }
    }

    val back: () -> Unit = { nav.popBackStack() }
    val result: (ResultRoute) -> Unit = { nav.navigate(it) }
    val bottom = systemBottom()

    // Black behind the pages, so the page underneath dims while a new one slides over it.
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CompositionLocalProvider(LocalBottomSpace provides bottom + Space.tabBar) {
            NavHost(
                nav, HomeTab, Modifier.fillMaxSize().hazeSource(glass),
                enterTransition = { if (betweenTabs()) Motion.tabIn(reduced) else Motion.pushIn(reduced) },
                exitTransition = { if (betweenTabs()) Motion.tabOut(reduced) else Motion.pushOut(reduced) },
                popEnterTransition = { if (betweenTabs()) EnterTransition.None else Motion.popIn(reduced) },
                popExitTransition = { if (betweenTabs()) Motion.tabPopOut(reduced) else Motion.popOut(reduced) },
            ) {
                navigation<HomeTab>(Home) {
                    composable<Home> { HomeScreen(app, { nav.switchTo(ScanTab) }, result, { nav.navigate(Alerts) }, { nav.navigate(AlertPage(it)) }) }
                }
                navigation<ScanTab>(Scan) { composable<Scan> { ScanScreen(app, result) } }
                navigation<ChatTab>(Chat) {
                    composable<Chat> {
                        ChatScreen(app, chat, result, { nav.switchTo(HomeTab) }, { nav.navigate(ChatCamera) }, { openKey = true; nav.switchTo(SettingsTab) })
                    }
                }
                navigation<CabinetTab>(Cabinet) { composable<Cabinet> { CabinetScreen(app, { nav.switchTo(ScanTab) }, result) } }
                navigation<SettingsTab>(SettingsPage) {
                    composable<SettingsPage> { SettingsScreen(app, openKey, { openKey = false }, { nav.navigate(Alerts) }) }
                }
                composable<ResultRoute> { page ->
                    Pushed(bottom) {
                        ResultScreen(app, page.toRoute(), back) { query ->
                            app.askSaathi.value = query
                            // Leaves this result behind, so its tab opens fresh next time.
                            nav.navigate(ChatTab) {
                                popUpTo(nav.graph.findStartDestination().id)
                                launchSingleTop = true
                            }
                        }
                    }
                }
                composable<Alerts> { Pushed(bottom) { AlertsScreen(app, back) { nav.navigate(AlertPage(it)) } } }
                composable<AlertPage> { page -> Pushed(bottom) { AlertScreen(app, page.toRoute<AlertPage>().id, back, result) } }
                composable<ChatCamera> {
                    Pushed(bottom) {
                        // Taking the photo is enough: the chat shows it being read.
                        LaunchedEffect(chat.capture.busy) { if (chat.capture.busy) nav.popBackStack<Chat>(inclusive = false) }
                        Scanner(app, chat.capture, back)
                    }
                }
            }
        }
        AnimatedVisibility(
            tab >= 0 || entry == null, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(Motion.TAB_MS)), exit = fadeOut(tween(Motion.TAB_MS)),
        ) {
            TabBar(
                listOf(
                    TabItem(R.string.tab_home, R.drawable.ic_home, R.drawable.ic_home_fill),
                    TabItem(R.string.tab_scan, R.drawable.ic_qr_code_scanner, R.drawable.ic_qr_code_scanner_fill),
                    TabItem(R.string.tab_saathi, R.drawable.ic_chat_bubble, R.drawable.ic_chat_bubble_fill),
                    TabItem(R.string.tab_cabinet, R.drawable.ic_medication, R.drawable.ic_medication_fill, alert = listed),
                    TabItem(R.string.tab_settings, R.drawable.ic_settings, R.drawable.ic_settings_fill),
                ),
                tab, glass, { nav.switchTo(TABS[it]) },
            )
        }
    }
}

/** A page on top of a tab has no tab bar to keep clear of. */
@Composable
private fun Pushed(bottom: Dp, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalBottomSpace provides bottom, content = content)

/** Tab pages live in a nested graph, pushed pages at the root. */
private val NavBackStackEntry.isTab get() = destination.parent?.parent != null

private fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs() = initialState.isTab && targetState.isTab

/** Opens a tab where the user left it. */
private fun NavHostController.switchTo(tab: Any) = navigate(tab) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
