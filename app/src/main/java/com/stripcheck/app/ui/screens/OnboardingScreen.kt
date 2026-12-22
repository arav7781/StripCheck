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
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.IconDisc
import com.stripcheck.app.ui.components.ListRow
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalReducedMotion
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

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp).widthIn(max = 560.dp),
                Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                when (page) {
                    0 -> {
                        Heading(R.drawable.ic_medication_fill, R.string.welcome_title, R.string.welcome_text)
                        AppCard(padding = 0.dp) {
                            ListRow(stringResource(R.string.welcome_check), icon = R.drawable.ic_qr_code_scanner)
                            RowDivider(48.dp)
                            ListRow(stringResource(R.string.welcome_ask), icon = R.drawable.ic_chat_bubble)
                            RowDivider(48.dp)
                            ListRow(stringResource(R.string.welcome_watch), icon = R.drawable.ic_notifications_active)
                        }
                        LanguagePicker(Modifier.fillMaxWidth())
                    }
                    1 -> {
                        Heading(R.drawable.ic_info_fill, R.string.limits_title, R.string.limits_text, blue = true)
                        AppCard(padding = 0.dp) {
                            ListRow(stringResource(R.string.limits_sampled), icon = R.drawable.ic_science)
                            RowDivider(48.dp)
                            ListRow(stringResource(R.string.keep_taking), icon = R.drawable.ic_medication)
                            RowDivider(48.dp)
                            ListRow(stringResource(R.string.limits_offline), icon = R.drawable.ic_wifi_off)
                        }
                    }
                    else -> {
                        Heading(R.drawable.ic_notifications_active_fill, R.string.ready_title, R.string.ready_text)
                        AppButton(stringResource(R.string.allow_notifications), { notify {} }, Modifier.fillMaxWidth(), ButtonKind.TINTED, R.drawable.ic_notifications)
                        if (!app.keys.hasBuiltInKey) AppCard {
                            Text(stringResource(R.string.key_onboarding), Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.subhead)
                            KeyForm(app, onDone)
                        }
                    }
                }
            }
        }
        Row(Modifier.padding(12.dp).clearAndSetSemantics {}, Arrangement.spacedBy(8.dp)) {
            repeat(3) {
                Box(Modifier.size(8.dp).clip(AppShapes.pill).background(if (it == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.separator))
            }
        }
        val last = pager.currentPage == 2
        AppButton(
            stringResource(if (last) R.string.start else R.string.continue_), { if (last) onDone() else go(pager.currentPage + 1) },
            Modifier.padding(horizontal = 24.dp).padding(bottom = Space.screen).widthIn(max = 560.dp).fillMaxWidth(),
        )
    }
}

@Composable
private fun Heading(icon: Int, title: Int, text: Int, blue: Boolean = false) {
    IconDisc(icon, if (blue) MaterialTheme.colorScheme.notListed else MaterialTheme.colorScheme.primary, size = 72.dp)
    Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.largeTitle)
    Text(stringResource(text), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.body)
}
