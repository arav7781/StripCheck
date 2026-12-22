package com.stripcheck.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.stripcheck.app.AppContainer
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.UpdateSummary
import com.stripcheck.app.data.db.AlertEntity
import com.stripcheck.app.data.db.AlertRow
import com.stripcheck.app.data.match.BatchNormalizer
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.data.settings.Settings
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.Group
import com.stripcheck.app.ui.components.InputField
import com.stripcheck.app.ui.components.ListRow
import com.stripcheck.app.ui.components.NoteCard
import com.stripcheck.app.ui.components.Page
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.components.StatusDot
import com.stripcheck.app.ui.components.openLink
import com.stripcheck.app.ui.components.rowShape
import com.stripcheck.app.ui.kindName
import com.stripcheck.app.ui.month
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.notListed
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.words
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AlertsViewModel(private val app: AppContainer) : ViewModel() {
    sealed interface Outcome {
        data class Loaded(val summary: UpdateSummary) : Outcome
        data object Failed : Outcome
    }

    var loading by mutableStateOf(false)
        private set
    var outcome by mutableStateOf<Outcome?>(null)
        private set

    fun loadNew() {
        if (loading) return
        loading = true
        outcome = null
        viewModelScope.launch {
            outcome = try {
                Outcome.Loaded(app.updates.loadNew())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("StripCheck", "Load new alert failed: ${e.message}")
                Outcome.Failed
            }
            loading = false
        }
    }
}

@Composable
fun AlertsScreen(app: AppContainer, onBack: () -> Unit, onAlert: (Long) -> Unit) {
    val vm = viewModel { AlertsViewModel(app) }
    val alerts by app.alerts.alerts.collectAsStateWithLifecycle(emptyList())
    val settings by app.settings.settings.collectAsStateWithLifecycle(Settings())
    val notify = rememberNotifications()
    val context = words
    Page(stringResource(R.string.alerts_title), onBack = onBack) {
        item("load") {
            Column(Modifier.padding(horizontal = Space.screen), Arrangement.spacedBy(8.dp)) {
                AppButton(stringResource(R.string.load_new_alert), { notify { vm.loadNew() } }, Modifier.fillMaxWidth(), icon = R.drawable.ic_download, busy = vm.loading)
                val text = when (val outcome = vm.outcome) {
                    null -> stringResource(if (settings.demoMode) R.string.load_demo_note else R.string.load_note)
                    AlertsViewModel.Outcome.Failed -> stringResource(R.string.load_failed)
                    is AlertsViewModel.Outcome.Loaded -> {
                        val summary = outcome.summary
                        if (summary.imported.isEmpty()) stringResource(R.string.load_nothing_new)
                        else summary.imported.joinToString("\n") {
                            context.getString(R.string.loaded_list, context.month(it.month), context.getString(kindName(it.kind)), it.rows.size)
                        } + "\n" + if (summary.warnings == 0) context.getString(R.string.loaded_no_warnings)
                        else context.resources.getQuantityString(R.plurals.loaded_warnings, summary.warnings, summary.warnings)
                    }
                }
                Text(text, Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
            }
        }
        items(alerts.groupBy { it.month }.toList(), key = { it.first }) { (month, lists) ->
            Group(context.month(month), modifier = Modifier.animateItem(placementSpec = Motion.default())) {
                lists.forEachIndexed { i, alert ->
                    if (i > 0) RowDivider()
                    ListRow(stringResource(kindName(alert.kind)), subtitle = stringResource(R.string.rows_count, alert.rowCount), onClick = { onAlert(alert.id) })
                }
            }
        }
    }
}

private class AlertContent(val alert: AlertEntity, val rows: List<AlertRow>)

@Composable
fun AlertScreen(app: AppContainer, id: Long, onBack: () -> Unit, onResult: (ResultRoute) -> Unit) {
    val content by produceState<AlertContent?>(null, id) {
        value = app.alerts.alert(id)?.let { AlertContent(it, app.alerts.rows(id)) }
    }
    val context = words
    var text by rememberSaveable { mutableStateOf("") }
    val loaded = content
    val rows = remember(loaded, text) { loaded?.rows.orEmpty().filter { it.matches(text) } }
    Page(loaded?.let { context.month(it.alert.month) }.orEmpty(), onBack = onBack, spacing = 0.dp) {
        if (loaded == null) {
            item { Box(Modifier.fillMaxWidth().padding(64.dp), Alignment.Center) { CircularProgressIndicator() } }
            return@Page
        }
        val alert = loaded.alert
        item("about") {
            Group(note = stringResource(R.string.list_note)) {
                ListRow(stringResource(kindName(alert.kind)), subtitle = stringResource(R.string.rows_count, alert.rowCount), icon = R.drawable.ic_calendar_month)
                RowDivider(48.dp)
                ListRow(stringResource(R.string.open_source), subtitle = alert.title, icon = R.drawable.ic_open_in_new, onClick = { context.openLink(alert.sourceUrl) }, chevron = false)
            }
        }
        item("search") {
            InputField(text, { text = it }, stringResource(R.string.search_list), Modifier.padding(horizontal = Space.screen, vertical = 12.dp), hint = stringResource(R.string.search_list), showLabel = false, icon = R.drawable.ic_search)
        }
        if (rows.isEmpty()) item("none") {
            NoteCard(R.drawable.ic_info, stringResource(R.string.no_row_found), MaterialTheme.colorScheme.notListed, Modifier.padding(horizontal = Space.screen))
        }
        itemsIndexed(rows, key = { _, row -> row.id }) { i, row ->
            Column(Modifier.padding(horizontal = Space.screen).clip(rowShape(i, rows.size)).background(MaterialTheme.colorScheme.surface)) {
                ListRow(
                    row.brand?.takeIf { it.isNotBlank() } ?: row.product,
                    subtitle = stringResource(R.string.batch_is, row.batchRaw) + "\n" + row.maker,
                    onClick = { onResult(ResultRoute(row.batchRaw, row.product, row.brand.orEmpty(), row.maker, row.exp.orEmpty())) },
                    trailing = { StatusDot(if (row.isSpurious) ResultState.SPURIOUS else ResultState.FAILED) },
                )
                if (i < rows.lastIndex) RowDivider()
            }
        }
    }
}

/** Every word must appear somewhere in the row. Batches match with or without their dashes. */
private fun AlertRow.matches(text: String): Boolean {
    if (text.isBlank()) return true
    val norm = BatchNormalizer.norm(text)
    if (norm.isNotEmpty() && norm in batchNorm) return true
    val all = "$product ${brand.orEmpty()} $maker"
    return text.trim().split(Regex("\\s+")).all { all.contains(it, ignoreCase = true) }
}
