package com.stripcheck.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.stripcheck.app.AppContainer
import com.stripcheck.app.Notifier
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.CheckResult
import com.stripcheck.app.data.alerts.NameSearch
import com.stripcheck.app.data.alerts.medicineName
import com.stripcheck.app.data.alerts.severity
import com.stripcheck.app.data.alerts.state
import com.stripcheck.app.data.db.AlertHit
import com.stripcheck.app.data.db.Member
import com.stripcheck.app.data.db.SavedMedicine
import com.stripcheck.app.data.match.BatchNormalizer
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.nav.route
import com.stripcheck.app.ui.components.AppIcon
import com.stripcheck.app.ui.components.Group
import com.stripcheck.app.ui.components.IconButton
import com.stripcheck.app.ui.components.InputField
import com.stripcheck.app.ui.components.ListRow
import com.stripcheck.app.ui.components.NoteCard
import com.stripcheck.app.ui.components.Page
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.components.StatusDot
import com.stripcheck.app.ui.components.pressable
import com.stripcheck.app.ui.kindName
import com.stripcheck.app.ui.listName
import com.stripcheck.app.ui.month
import com.stripcheck.app.ui.stateColor
import com.stripcheck.app.ui.stateIcon
import com.stripcheck.app.ui.stateTitle
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.notListed
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.theme.title2
import com.stripcheck.app.ui.words
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class Found(val text: String, val batch: CheckResult?, val names: NameSearch)

data class CabinetWarning(val medicine: SavedMedicine, val member: Member?, val state: ResultState, val hit: AlertHit)

class HomeViewModel(private val app: AppContainer) : ViewModel() {
    var text by mutableStateOf("")
        private set
    var found by mutableStateOf<Found?>(null)
        private set
    private var search: Job? = null

    val alerts = app.alerts.alerts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Saved medicines that are on a list, worst first. */
    val warnings = combine(app.db.cabinet().medicines(), app.db.cabinet().members(), app.alerts.alerts) { medicines, members, _ ->
        val listed = medicines.filter { it.state() != ResultState.NOT_LISTED && it.matchedRowId != null }
        val hits = app.alerts.hits(listed.map { it.matchedRowId!! }).associateBy { it.row.id }
        listed.mapNotNull { m -> hits[m.matchedRowId]?.let { CabinetWarning(m, members.find { p -> p.id == m.memberId }, m.state(), it) } }
            .sortedByDescending { severity(it.state) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun type(new: String) {
        text = new
        search?.cancel()
        if (new.isBlank()) {
            found = null
            return
        }
        search = viewModelScope.launch {
            delay(120)
            val typed = new.trim()
            val batch = if (looksLikeBatch(typed)) app.alerts.check(BatchQuery(typed)) else null
            found = Found(typed, batch, app.alerts.searchNames(typed, limit = 30))
        }
    }

    private fun looksLikeBatch(text: String) = text.any(Char::isDigit) && BatchNormalizer.norm(text).length >= 3 && text.length <= 24
}

@Composable
fun HomeScreen(app: AppContainer, onScan: () -> Unit, onResult: (ResultRoute) -> Unit, onAlerts: () -> Unit, onAlert: (Long) -> Unit) {
    val vm = viewModel { HomeViewModel(app) }
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val warnings by vm.warnings.collectAsStateWithLifecycle()
    val found = vm.found
    val context = words
    Page(stringResource(R.string.app_name)) {
        for (warning in warnings) item("warning-${warning.medicine.id}") {
            WarningCard(
                warning.state,
                Notifier.warningText(
                    context, warning.member?.relation, warning.member?.name.orEmpty(), warning.medicine.label,
                    warning.state, warning.hit.month, warning.hit.kind,
                ),
                Modifier.animateItem(),
            ) { onResult(warning.medicine.route()) }
        }
        item("scan") { ScanCard(onScan) }
        item("search") {
            InputField(
                vm.text, vm::type, stringResource(R.string.search_label), Modifier.padding(horizontal = Space.screen),
                hint = stringResource(R.string.search_hint), showLabel = false, icon = R.drawable.ic_search,
                keyboard = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search),
                onDone = { if (vm.text.any(Char::isDigit)) onResult(ResultRoute(vm.text.trim())) },
            ) { if (vm.text.isNotEmpty()) IconButton(R.drawable.ic_close, stringResource(R.string.clear_search), { vm.type("") }, size = 20.dp) }
        }
        if (found != null) {
            if (found.batch != null) item("batch") { BatchResults(found.batch, onResult) }
            if (found.names.hits.isNotEmpty()) item("names") { NameResults(found.names, onResult) }
            else if (found.batch == null) item("none") { NoteCard(R.drawable.ic_info, stringResource(R.string.no_name_found, found.text), MaterialTheme.colorScheme.notListed, Modifier.padding(horizontal = Space.screen)) }
        } else {
            val latest = alerts.firstOrNull()?.month
            if (latest != null) item("latest") {
                Group(stringResource(R.string.latest_alert)) {
                    alerts.filter { it.month == latest }.forEachIndexed { i, alert ->
                        if (i > 0) RowDivider(48.dp)
                        ListRow(
                            context.month(alert.month), subtitle = stringResource(kindName(alert.kind)) + ", " + stringResource(R.string.rows_count, alert.rowCount),
                            icon = R.drawable.ic_calendar_month, onClick = { onAlert(alert.id) },
                        )
                    }
                    RowDivider(48.dp)
                    ListRow(stringResource(R.string.all_alerts), icon = R.drawable.ic_history, onClick = onAlerts)
                }
            }
            item("note") { NoteCard(R.drawable.ic_info, stringResource(R.string.sampling_note), MaterialTheme.colorScheme.notListed, Modifier.padding(horizontal = Space.screen)) }
        }
    }
}

@Composable
private fun WarningCard(state: ResultState, text: String, modifier: Modifier, onClick: () -> Unit) {
    val color = stateColor(state)
    Row(
        modifier.padding(horizontal = Space.screen).fillMaxWidth().pressable(onClick = onClick)
            .clip(AppShapes.card).background(color.copy(alpha = 0.16f)).padding(16.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        AppIcon(stateIcon(state), stringResource(stateTitle(state)), tint = color)
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text(text, style = MaterialTheme.typography.headline)
            Text(stringResource(R.string.keep_taking), style = MaterialTheme.typography.subhead)
        }
        AppIcon(R.drawable.ic_chevron_right, null, size = 20.dp, tint = MaterialTheme.colorScheme.secondaryText)
    }
}

@Composable
private fun ScanCard(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = Space.screen).fillMaxWidth().pressable(onClick = onClick)
            .clip(AppShapes.card).background(colors.primary).padding(20.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        AppIcon(R.drawable.ic_qr_code_scanner, null, size = 48.dp, tint = colors.onPrimary)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.scan_card_title), color = colors.onPrimary, style = MaterialTheme.typography.title2)
            Text(stringResource(R.string.scan_card_text), color = colors.onPrimary, style = MaterialTheme.typography.subhead)
        }
    }
}

@Composable
private fun BatchResults(check: CheckResult, onResult: (ResultRoute) -> Unit) {
    val context = words
    Group(stringResource(R.string.batch_results)) {
        if (check.hits.isEmpty()) ListRow(
            check.query.batch, subtitle = stringResource(R.string.state_not_listed), onClick = { onResult(ResultRoute(check.query.batch)) },
            trailing = { StatusDot(ResultState.NOT_LISTED) },
        )
        check.hits.take(5).forEachIndexed { i, checked ->
            if (i > 0) RowDivider()
            val state = if (!checked.confirmed) ResultState.POSSIBLE else if (checked.hit.row.isSpurious) ResultState.SPURIOUS else ResultState.FAILED
            ListRow(
                checked.hit.medicineName, subtitle = stringResource(R.string.batch_is, checked.hit.row.batchRaw) + "\n" + context.listName(checked.hit),
                onClick = { onResult(ResultRoute(check.query.batch)) }, trailing = { StatusDot(state) },
            )
        }
    }
}

@Composable
private fun NameResults(names: NameSearch, onResult: (ResultRoute) -> Unit) {
    val context = words
    Group(
        stringResource(R.string.name_results, names.total),
        note = if (names.total > names.hits.size) stringResource(R.string.showing_first, names.hits.size) else null,
    ) {
        names.hits.forEachIndexed { i, hit ->
            if (i > 0) RowDivider()
            ListRow(
                hit.medicineName, subtitle = stringResource(R.string.batch_is, hit.row.batchRaw) + "\n" + context.listName(hit),
                onClick = { onResult(hit.route()) }, trailing = { StatusDot(if (hit.row.isSpurious) ResultState.SPURIOUS else ResultState.FAILED) },
            )
        }
    }
}
