package com.stripcheck.app.ui.screens

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.stripcheck.app.AppContainer
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.CheckResult
import com.stripcheck.app.data.alerts.NameSearch
import com.stripcheck.app.data.alerts.medicineName
import com.stripcheck.app.data.match.BatchNormalizer
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.nav.route
import com.stripcheck.app.ui.components.Group
import com.stripcheck.app.ui.components.ListRow
import com.stripcheck.app.ui.components.NoteCard
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.components.StateTag
import com.stripcheck.app.ui.listShort
import com.stripcheck.app.ui.theme.notListed
import com.stripcheck.app.ui.words
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class Found(val text: String, val batch: CheckResult?, val names: NameSearch)

/** Looks a batch number or a name up while it is being typed. */
class LiveSearch(private val app: AppContainer, private val scope: CoroutineScope) {
    var text by mutableStateOf("")
        private set
    var found by mutableStateOf<Found?>(null)
        private set
    private var search: Job? = null

    /** A batch number always has a digit in it. */
    val isBatch get() = text.any(Char::isDigit)

    fun type(new: String) {
        text = new
        search?.cancel()
        if (new.isBlank()) {
            found = null
            return
        }
        search = scope.launch {
            delay(120)
            val typed = new.trim()
            val batch = if (looksLikeBatch(typed)) app.alerts.check(BatchQuery(typed)) else null
            found = Found(typed, batch, app.alerts.searchNames(typed, limit = 30))
        }
    }

    private fun looksLikeBatch(text: String) = text.any(Char::isDigit) && BatchNormalizer.norm(text).length >= 3 && text.length <= 24
}

fun LazyListScope.searchResults(found: Found, onResult: (ResultRoute) -> Unit) {
    if (found.batch != null) item("batch") { BatchResults(found.batch, onResult) }
    if (found.names.hits.isNotEmpty()) item("names") { NameResults(found.names, onResult) }
    else if (found.batch == null) item("none") { NoteCard(R.drawable.ln_info, stringResource(R.string.no_name_found, found.text), MaterialTheme.colorScheme.notListed) }
}

@Composable
private fun BatchResults(check: CheckResult, onResult: (ResultRoute) -> Unit) {
    val context = words
    Group(stringResource(R.string.batch_results)) {
        if (check.hits.isEmpty()) ListRow(
            check.query.batch, subtitle = stringResource(R.string.state_not_listed), onClick = { onResult(ResultRoute(check.query.batch)) },
            trailing = { StateTag(ResultState.NOT_LISTED) },
        )
        check.hits.take(5).forEachIndexed { i, checked ->
            if (i > 0) RowDivider()
            val hit = checked.hit
            val state = if (!checked.confirmed) ResultState.POSSIBLE else if (hit.row.isSpurious) ResultState.SPURIOUS else ResultState.FAILED
            ListRow(
                hit.medicineName, subtitle = stringResource(R.string.batch_is, hit.row.batchRaw) + "\n" + context.listShort(hit.month, hit.kind),
                onClick = { onResult(ResultRoute(check.query.batch)) }, trailing = { StateTag(state) },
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
                hit.medicineName, subtitle = stringResource(R.string.batch_is, hit.row.batchRaw) + "\n" + context.listShort(hit.month, hit.kind),
                onClick = { onResult(hit.route()) }, trailing = { StateTag(if (hit.row.isSpurious) ResultState.SPURIOUS else ResultState.FAILED) },
            )
        }
    }
}
