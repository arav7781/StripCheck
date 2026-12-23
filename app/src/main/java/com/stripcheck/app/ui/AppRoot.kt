package com.stripcheck.app.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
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
import com.stripcheck.app.nav.AlertsTab
import com.stripcheck.app.nav.Chat
import com.stripcheck.app.nav.ChatCamera
import com.stripcheck.app.nav.Family
import com.stripcheck.app.nav.FamilyTab
import com.stripcheck.app.nav.Home
import com.stripcheck.app.nav.HomeTab
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.nav.NotePage
import com.stripcheck.app.nav.SayBackPage
import com.stripcheck.app.nav.Scan
import com.stripcheck.app.nav.SettingsPage
import com.stripcheck.app.ui.components.LocalTabBar
import com.stripcheck.app.ui.components.TabBar
import com.stripcheck.app.ui.components.TabItem
import com.stripcheck.app.ui.screens.AlertScreen
import com.stripcheck.app.ui.screens.AlertsScreen
import com.stripcheck.app.ui.screens.ChatScreen
import com.stripcheck.app.ui.screens.ChatViewModel
import com.stripcheck.app.ui.screens.FamilyScreen
import com.stripcheck.app.ui.screens.HomeScreen
import com.stripcheck.app.ui.screens.NoteScreen
import com.stripcheck.app.ui.screens.OnboardingScreen
import com.stripcheck.app.ui.screens.ResultScreen
import com.stripcheck.app.ui.screens.SayBackScreen
import com.stripcheck.app.ui.screens.ScanScreen
import com.stripcheck.app.ui.screens.Scanner
import com.stripcheck.app.ui.screens.SettingsScreen
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.StripCheckTheme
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
                true -> Pages(app, link)
            }
        }
    }
}

private val TABS = listOf(HomeTab, FamilyTab, AlertsTab)

/** The chat stands in the tab bar too, but opens as a page of its own, so the keyboard and the answers get the room. */
private const val ASK = 3

@Composable
private fun Pages(app: AppContainer, link: MutableStateFlow<ResultRoute?>) {
    val nav = rememberNavController()
    val reduced = LocalReducedMotion.current
    // Owned by the activity: the conversation and the chat's camera share it.
    val chat = viewModel { ChatViewModel(app) }
    // The person the Family page should open on, see FamilyScreen.
    var person by rememberSaveable { mutableLongStateOf(0L) }
    val listed by remember { app.db.cabinet().medicines().map { all -> all.any { it.state() != ResultState.NOT_LISTED } } }.collectAsStateWithLifecycle(false)
    val entry by nav.currentBackStackEntryAsState()

    // A page never opens under the keyboard of the page before it.
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(entry?.id) {
        focus.clearFocus()
        keyboard?.hide()
    }

    val target by link.collectAsStateWithLifecycle()
    LaunchedEffect(target) {
        target?.let {
            link.value = null
            nav.navigate(it) { launchSingleTop = true }
        }
    }

    val back: () -> Unit = { nav.popBackStack() }
    val result: (ResultRoute) -> Unit = { nav.navigate(it) }
    val scan: () -> Unit = { nav.navigate(Scan) { popUpTo<Scan> { inclusive = true } } }
    val ask: () -> Unit = { nav.navigate(Chat) { popUpTo<Chat> { inclusive = true } } }
    val sayBack: (SayBackPage) -> Unit = { nav.navigate(it) }
    val note: (NotePage) -> Unit = { nav.navigate(it) }
    val alert: (Long) -> Unit = { nav.navigate(AlertPage(it)) }
    val tabs = @Composable { selected: Int ->
        TabBar(
            listOf(
                TabItem(R.string.tab_home, R.drawable.ln_home),
                TabItem(R.string.tab_family, R.drawable.ln_family, alert = listed),
                TabItem(R.string.tab_alerts, R.drawable.ln_bell),
                TabItem(R.string.tab_ask, R.drawable.ln_chat),
            ),
            selected, { if (it == ASK) ask() else nav.switchTo(TABS[it]) }, scan,
        )
    }

    // Black behind the pages, so the page underneath dims while a new one slides over it.
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        NavHost(
            nav, HomeTab, Modifier.fillMaxSize(),
            enterTransition = { if (betweenTabs()) Motion.tabIn(reduced) else Motion.pushIn(reduced) },
            exitTransition = { if (betweenTabs()) Motion.tabOut(reduced) else Motion.pushOut(reduced) },
            popEnterTransition = { if (betweenTabs()) EnterTransition.None else Motion.popIn(reduced) },
            popExitTransition = { if (betweenTabs()) Motion.tabPopOut(reduced) else Motion.popOut(reduced) },
        ) {
            navigation<HomeTab>(Home) {
                composable<Home> {
                    CompositionLocalProvider(LocalTabBar provides { tabs(0) }) {
                        HomeScreen(app, scan, result, { person = it; nav.switchTo(FamilyTab) }, alert, { nav.navigate(SettingsPage()) }, { sayBack(SayBackPage()) })
                    }
                }
            }
            navigation<FamilyTab>(Family) {
                composable<Family> { CompositionLocalProvider(LocalTabBar provides { tabs(1) }) { FamilyScreen(app, person, { person = 0L }, scan, result) } }
            }
            navigation<AlertsTab>(Alerts) {
                composable<Alerts> { CompositionLocalProvider(LocalTabBar provides { tabs(2) }) { AlertsScreen(app, alert, result) } }
            }
            composable<Scan> { ScanScreen(app, back, result) }
            composable<Chat> {
                ChatScreen(
                    app, chat, back, result, { nav.popBackStack<Home>(inclusive = false) }, { nav.navigate(ChatCamera) }, { nav.navigate(SettingsPage(key = true)) },
                )
            }
            composable<ChatCamera> {
                // Taking the photo is enough: the chat shows it being read.
                LaunchedEffect(chat.capture.busy) { if (chat.capture.busy) nav.popBackStack<Chat>(inclusive = false) }
                Scanner(app, chat.capture, back)
            }
            composable<ResultRoute> { page ->
                ResultScreen(app, page.toRoute(), back, scan, sayBack, note) { query ->
                    app.askBuddy.value = query
                    ask()
                }
            }
            composable<SayBackPage> { page -> SayBackScreen(app, page.toRoute(), back, scan, note) }
            composable<NotePage> { page -> NoteScreen(app, page.toRoute(), back, scan, sayBack) }
            composable<AlertPage> { page -> AlertScreen(app, page.toRoute<AlertPage>().id, back, result) }
            composable<SettingsPage> { page -> SettingsScreen(app, page.toRoute<SettingsPage>().key, back) { nav.switchTo(AlertsTab) } }
        }
    }
}

/** Tab pages live in a nested graph, all others at the root. */
private val NavBackStackEntry.isTab get() = destination.parent?.parent != null

private fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs() = initialState.isTab && targetState.isTab

/** Opens a tab where the user left it. */
private fun NavHostController.switchTo(tab: Any) = navigate(tab) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
