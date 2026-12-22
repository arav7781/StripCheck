package com.stripcheck.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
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
import com.stripcheck.app.data.db.Member
import com.stripcheck.app.data.match.BatchNormalizer
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.data.match.testNames
import com.stripcheck.app.data.settings.Settings
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.nav.route
import com.stripcheck.app.ui.ListedMedicine
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.AppCard
import com.stripcheck.app.ui.components.Backdrop
import com.stripcheck.app.ui.components.FieldLook
import com.stripcheck.app.ui.components.GlassButton
import com.stripcheck.app.ui.components.Group
import com.stripcheck.app.ui.components.IconButton
import com.stripcheck.app.ui.components.IconDisc
import com.stripcheck.app.ui.components.InputField
import com.stripcheck.app.ui.components.ListRow
import com.stripcheck.app.ui.components.Mark
import com.stripcheck.app.ui.components.NoteCard
import com.stripcheck.app.ui.components.Page
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.components.SectionTitle
import com.stripcheck.app.ui.components.StateTag
import com.stripcheck.app.ui.components.glass
import com.stripcheck.app.ui.components.largeText
import com.stripcheck.app.ui.components.openLink
import com.stripcheck.app.ui.components.pressable
import com.stripcheck.app.ui.components.tint
import com.stripcheck.app.ui.family
import com.stripcheck.app.ui.kindName
import com.stripcheck.app.ui.listShort
import com.stripcheck.app.ui.listTitle
import com.stripcheck.app.ui.memberName
import com.stripcheck.app.ui.month
import com.stripcheck.app.ui.stateTint
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.batchStyle
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.failed
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.notListed
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.serif
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.words
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AlertsViewModel(private val app: AppContainer) : ViewModel() {
    sealed interface Outcome {
        data class Loaded(val summary: UpdateSummary) : Outcome
        data object Failed : Outcome
    }

    /** One list with the rows shown under its name. */
    class Latest(val alert: AlertEntity, val rows: List<AlertRow>)

    val search = LiveSearch(app, viewModelScope)

    /** Every saved medicine that is on a list, with the person it belongs to. */
    val listed = app.family().map { family -> family.flatMap { p -> p.listed.map { p.member to it } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val alerts = app.alerts.alerts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The newest month's longest list. */
    val latest = app.alerts.alerts.map { all ->
        all.filter { it.month == all.firstOrNull()?.month }.maxByOrNull { it.rowCount }?.let { Latest(it, app.alerts.rows(it.id).take(5)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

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
fun AlertsScreen(app: AppContainer, onAlert: (Long) -> Unit, onResult: (ResultRoute) -> Unit) {
    val vm = viewModel { AlertsViewModel(app) }
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val listed by vm.listed.collectAsStateWithLifecycle()
    val latest by vm.latest.collectAsStateWithLifecycle()
    val settings by app.settings.settings.collectAsStateWithLifecycle(Settings())
    val notify = rememberNotifications()
    val context = words
    val load = { notify { vm.loadNew() } }
    val newest = alerts.firstOrNull()?.month
    val found = vm.search.found
    Page(Backdrop.ALERTS, stringResource(R.string.tab_alerts), actions = {
        if (vm.loading) Mark(size = 40.dp, busy = true)
        else if (!settings.demoMode) GlassButton(R.drawable.ln_refresh, stringResource(R.string.load_new_alert), load)
    }) {
        listed.firstOrNull()?.let { (member, medicine) ->
            item("hero") { ListedHero(member, medicine, medicine.hit.month == newest, Modifier.animateItem()) { onResult(medicine.medicine.route()) } }
        }
        // For showing how a new list arrives: the button is then large and says what it does.
        if (settings.demoMode) item("load") {
            AppButton(stringResource(R.string.load_new_alert), load, Modifier.fillMaxWidth(), icon = R.drawable.ln_refresh, busy = vm.loading)
        }
        if (vm.outcome != null || settings.demoMode) item("outcome") { Outcome(vm.outcome) }
        item("search") {
            InputField(
                vm.search.text, vm.search::type, stringResource(R.string.search_all), hint = stringResource(R.string.search_all), showLabel = false,
                look = FieldLook.GLASS, icon = R.drawable.ln_search, keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                onDone = { if (vm.search.isBatch) onResult(ResultRoute(vm.search.text.trim())) },
            ) { if (vm.search.text.isNotEmpty()) IconButton(R.drawable.ln_close, stringResource(R.string.clear_search), { vm.search.type("") }, size = 20.dp) }
        }
        if (found != null) {
            searchResults(found, onResult)
            return@Page
        }
        if (listed.size > 1) item("also") {
            Group(stringResource(R.string.also_on_lists)) {
                listed.drop(1).forEachIndexed { i, (member, it) ->
                    if (i > 0) RowDivider()
                    ListRow(
                        it.medicine.label, subtitle = context.memberName(member) + ", " + context.listShort(it.hit.month, it.hit.kind),
                        onClick = { onResult(it.medicine.route()) }, trailing = { StateTag(it.state) },
                    )
                }
            }
        }
        latest?.let { list -> item("latest") { LatestList(list, { onAlert(list.alert.id) }, onResult) } }
        if (latest == null) return@Page // both come from the same lists, so they appear together
        item("all") { SectionTitle(stringResource(R.string.all_lists), Modifier.padding(top = 8.dp)) }
        items(alerts.groupBy { it.month }.toList(), key = { it.first }) { (month, lists) ->
            Column(Modifier.animateItem(placementSpec = Motion.default())) {
                AppCard(padding = 6.dp) {
                    Text(context.month(month), Modifier.padding(top = 8.dp), MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
                    lists.forEachIndexed { i, alert ->
                        if (i > 0) RowDivider(0.dp)
                        Row(
                            Modifier.fillMaxWidth().pressable { onAlert(alert.id) }.heightIn(min = 48.dp).padding(vertical = 8.dp),
                            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                        ) {
                            Text(stringResource(kindName(alert.kind)), Modifier.weight(1f), style = MaterialTheme.typography.headline)
                            Text(stringResource(R.string.batches_count, alert.rowCount), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
                        }
                    }
                }
            }
        }
    }
}

/** A saved medicine is on a list. Says whose, and never tells anyone to stop taking it. */
@Composable
private fun ListedHero(member: Member, listed: ListedMedicine, isNew: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val context = words
    val tint = stateTint(listed.state)
    val self = member.relation == Member.SELF
    val sure = listed.state != ResultState.POSSIBLE
    Column(modifier.fillMaxWidth().pressable(label = stringResource(R.string.see_details), onClick = onClick).tint(tint).padding(20.dp), Arrangement.spacedBy(12.dp)) {
        val list = context.listShort(listed.hit.month, listed.hit.kind)
        Text(if (isNew) stringResource(R.string.new_list, list) else list, color = tint.ink, style = MaterialTheme.typography.footnote)
        Text(
            when {
                sure && self -> stringResource(R.string.hero_yours)
                sure -> stringResource(R.string.hero_other, context.memberName(member))
                self -> stringResource(R.string.hero_yours_maybe)
                else -> stringResource(R.string.hero_other_maybe, context.memberName(member))
            },
            Modifier.semantics { heading() }, tint.ink, style = MaterialTheme.typography.serif,
        )
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(listed.medicine.label, color = tint.ink, style = MaterialTheme.typography.headline)
                Text(listed.medicine.batchRaw, color = tint.ink, style = batchStyle(15))
            }
            IconDisc(R.drawable.ln_arrow, Color.White, tint = if (sure) MaterialTheme.colorScheme.failed else tint.ink)
        }
        Text(stringResource(R.string.keep_taking), color = tint.ink, style = MaterialTheme.typography.footnote)
    }
}

/** What the last look for new lists brought. */
@Composable
private fun Outcome(outcome: AlertsViewModel.Outcome?) {
    val context = words
    val text = when (outcome) {
        null -> stringResource(R.string.load_demo_note)
        AlertsViewModel.Outcome.Failed -> stringResource(R.string.load_failed)
        is AlertsViewModel.Outcome.Loaded -> {
            val summary = outcome.summary
            if (summary.imported.isEmpty()) stringResource(R.string.load_nothing_new)
            else summary.imported.joinToString("\n") { context.getString(R.string.loaded_list, context.listShort(it.month, it.kind), it.rows.size) } +
                "\n" + if (summary.warnings == 0) context.getString(R.string.loaded_no_warnings)
            else context.resources.getQuantityString(R.plurals.loaded_warnings, summary.warnings, summary.warnings)
        }
    }
    Text(
        text, Modifier.fillMaxWidth().glass().padding(horizontal = 18.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote,
    )
}

@Composable
private fun LatestList(latest: AlertsViewModel.Latest, onAll: () -> Unit, onResult: (ResultRoute) -> Unit) {
    val context = words
    val alert = latest.alert
    Column(Modifier.fillMaxWidth()) {
        SectionTitle(context.listTitle(alert.month, alert.kind)) {
            Text(stringResource(R.string.batches_count, alert.rowCount), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        }
        AppCard(padding = 0.dp) {
            for (row in latest.rows) {
                BatchLine(row, onResult)
                RowDivider()
            }
            ListRow(stringResource(R.string.see_whole_list), onClick = onAll)
        }
    }
}

private fun AlertRow.toRoute() = ResultRoute(batchRaw, product, brand.orEmpty(), maker, exp.orEmpty())

private val AlertRow.name get() = brand?.takeIf { it.isNotBlank() } ?: product

/** A row of a list: the medicine and the test it failed, and its batch number. */
@Composable
private fun BatchLine(row: AlertRow, onResult: (ResultRoute) -> Unit) = Row(
    Modifier.fillMaxWidth().pressable { onResult(row.toRoute()) }.heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 10.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(row.name, style = MaterialTheme.typography.headline, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(testNames(row.result), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote, maxLines = if (largeText) 2 else 1, overflow = TextOverflow.Ellipsis)
        if (largeText) Text(row.batchRaw, Modifier.padding(top = 2.dp), style = batchStyle(14))
    }
    if (!largeText) Text(row.batchRaw, Modifier.widthIn(max = 150.dp), style = batchStyle(14), maxLines = 2, overflow = TextOverflow.Ellipsis)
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
    Page(Backdrop.ALERTS, loaded?.let { context.month(it.alert.month) }.orEmpty(), onBack = onBack, spacing = 8.dp) {
        if (loaded == null) {
            item { Box(Modifier.fillMaxWidth().padding(64.dp), Alignment.Center) { Mark(size = 48.dp, busy = true) } }
            return@Page
        }
        val alert = loaded.alert
        item("about") {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(kindName(alert.kind)) + ", " + stringResource(R.string.batches_count, alert.rowCount),
                    Modifier.padding(bottom = 10.dp), style = MaterialTheme.typography.subhead,
                )
                AppCard(padding = 0.dp) {
                    ListRow(stringResource(R.string.open_source), subtitle = stringResource(R.string.list_note), onClick = { context.openLink(alert.sourceUrl) }, end = R.drawable.ln_open)
                }
            }
        }
        item("search") {
            InputField(
                text, { text = it }, stringResource(R.string.search_list), Modifier.padding(vertical = 4.dp), hint = stringResource(R.string.search_list), showLabel = false,
                look = FieldLook.GLASS, icon = R.drawable.ln_search, keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            ) { if (text.isNotEmpty()) IconButton(R.drawable.ln_close, stringResource(R.string.clear_search), { text = "" }, size = 20.dp) }
        }
        if (rows.isEmpty()) item("none") { NoteCard(R.drawable.ln_info, stringResource(R.string.no_row_found), MaterialTheme.colorScheme.notListed) }
        items(rows, key = { it.id }) { row -> AppCard(padding = 0.dp) { BatchLine(row, onResult) } }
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
