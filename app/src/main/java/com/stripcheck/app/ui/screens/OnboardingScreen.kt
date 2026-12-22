package com.stripcheck.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.stripcheck.app.AppContainer
import com.stripcheck.app.R
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.AppCard
import com.stripcheck.app.ui.components.Backdrop
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.IconDisc
import com.stripcheck.app.ui.components.ListRow
import com.stripcheck.app.ui.components.Mark
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.components.Scene
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Palette
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.largeTitle
import com.stripcheck.app.ui.theme.notListed
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.separator
import com.stripcheck.app.ui.theme.subhead
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(app: AppContainer, onDone: () -> Unit) {
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    val reduced = LocalReducedMotion.current
    val notify = rememberNotifications()
    fun go(page: Int) = scope.launch { if (reduced) pager.scrollToPage(page) else pager.animateScrollToPage(page) }
    BackHandler(pager.currentPage > 0) { go(pager.currentPage - 1) }

    Scene(Backdrop.HOME) { Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp).widthIn(max = 560.dp),
                Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                when (page) {
                    0 -> {
                        Mark(size = 84.dp, busy = pager.currentPage == 0)
                        Heading(R.string.welcome_title, R.string.welcome_text)
                        AppCard(padding = 0.dp) {
                            ListRow(stringResource(R.string.welcome_check), icon = R.drawable.ln_scan)
                            RowDivider()
                            ListRow(stringResource(R.string.welcome_ask), icon = R.drawable.ln_chat)
                            RowDivider()
                            ListRow(stringResource(R.string.welcome_watch), icon = R.drawable.ln_bell)
                        }
                        LanguagePicker(Modifier.fillMaxWidth())
                    }
                    1 -> {
                        IconDisc(R.drawable.ln_info, MaterialTheme.colorScheme.notListed, size = 72.dp)
                        Heading(R.string.limits_title, R.string.limits_text)
                        AppCard(padding = 0.dp) {
                            ListRow(stringResource(R.string.limits_sampled), icon = R.drawable.ln_flask)
                            RowDivider()
                            ListRow(stringResource(R.string.keep_taking), icon = R.drawable.ln_care)
                            RowDivider()
                            ListRow(stringResource(R.string.limits_offline), icon = R.drawable.ln_offline)
                        }
                    }
                    else -> {
                        IconDisc(R.drawable.ln_bell, Palette.turmeric, size = 72.dp, tint = Palette.ink)
                        Heading(R.string.ready_title, R.string.ready_text)
                        AppButton(stringResource(R.string.allow_notifications), { notify {} }, Modifier.fillMaxWidth(), ButtonKind.GLASS, R.drawable.ln_bell)
                        if (!app.keys.hasBuiltInKey) {
                            Text(stringResource(R.string.key_onboarding), Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.subhead)
                            AppCard { KeyForm(app) }
                        }
                    }
                }
            }
        }
        Row(Modifier.padding(12.dp).clearAndSetSemantics {}, Arrangement.spacedBy(8.dp)) {
            repeat(3) {
                Box(Modifier.size(8.dp).clip(AppShapes.pill).background(if (it == pager.currentPage) Palette.ink else MaterialTheme.colorScheme.separator))
            }
        }
        val last = pager.currentPage == 2
        AppButton(
            stringResource(if (last) R.string.start else R.string.continue_), { if (last) onDone() else go(pager.currentPage + 1) },
            Modifier.padding(horizontal = 24.dp).padding(bottom = Space.screen).widthIn(max = 560.dp).fillMaxWidth(),
        )
    } }
}

@Composable
private fun Heading(title: Int, text: Int) {
    Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.largeTitle)
    Text(stringResource(text), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.body)
}
