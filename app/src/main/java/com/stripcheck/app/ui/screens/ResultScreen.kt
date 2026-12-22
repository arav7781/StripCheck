package com.stripcheck.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.stripcheck.app.AppContainer
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.CheckResult
import com.stripcheck.app.data.alerts.CheckedHit
import com.stripcheck.app.data.alerts.medicineName
import com.stripcheck.app.data.alerts.query
import com.stripcheck.app.data.db.Member
import com.stripcheck.app.data.db.SavedMedicine
import com.stripcheck.app.data.match.BatchNormalizer
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.AppCard
import com.stripcheck.app.ui.components.AppSheet
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.CompareBatches
import com.stripcheck.app.ui.components.Group
import com.stripcheck.app.ui.components.IPC_HELPLINE
import com.stripcheck.app.ui.components.IconButton
import com.stripcheck.app.ui.components.IconDisc
import com.stripcheck.app.ui.components.InputField
import com.stripcheck.app.ui.components.ListRow
import com.stripcheck.app.ui.components.NoteCard
import com.stripcheck.app.ui.components.Page
import com.stripcheck.app.ui.components.ResultBadge
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.components.SourceLink
import com.stripcheck.app.ui.components.alarm
import com.stripcheck.app.ui.components.dial
import com.stripcheck.app.ui.components.rememberPermission
import com.stripcheck.app.ui.coverageText
import com.stripcheck.app.ui.listName
import com.stripcheck.app.ui.memberName
import com.stripcheck.app.ui.month
import com.stripcheck.app.ui.reasons
import com.stripcheck.app.ui.spokenResult
import com.stripcheck.app.ui.stateColor
import com.stripcheck.app.ui.stateIcon
import com.stripcheck.app.ui.stateTitle
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.notListed
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.theme.title2
import com.stripcheck.app.ui.words
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ResultViewModel(private val app: AppContainer, private val route: ResultRoute) : ViewModel() {
    private val cabinet = app.db.cabinet()
    var query by mutableStateOf(route.query())
        private set
    var check by mutableStateOf<CheckResult?>(null)
        private set

    val members = cabinet.members().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The family members who have this batch in the cabinet. */
    val savedFor = combine(cabinet.members(), cabinet.medicines()) { members, medicines ->
        val norm = BatchNormalizer.norm(route.batch)
        val owners = medicines.filter { it.batchNorm == norm }.map { it.memberId }.toSet()
        members.filter { it.id in owners }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            // A notification only carries the batch. The cabinet knows the medicine.
            if (route.savedId != 0L) cabinet.medicine(route.savedId)?.let { query = it.query() }
            // Checks again when a new list arrives while this page is open.
            app.alerts.alerts.collect { check = app.alerts.check(query) }
        }
    }

    fun save(member: Member) {
        val result = check ?: return
        app.scope.launch {
            val hit = result.top?.takeIf { it.confirmed }?.hit
            cabinet.insert(
                SavedMedicine(
                    memberId = member.id,
                    product = query.product.ifBlank { hit?.row?.product.orEmpty() },
                    brand = query.brand.ifBlank { hit?.row?.brand.orEmpty() },
                    maker = query.maker.ifBlank { hit?.row?.maker.orEmpty() },
                    batchRaw = query.batch, batchNorm = BatchNormalizer.norm(query.batch), batchSkeleton = BatchNormalizer.skeleton(query.batch),
                    exp = route.exp.ifBlank { hit?.row?.exp.orEmpty() }, photoPath = route.photo?.let(app.photos::keep),
                    addedAt = System.currentTimeMillis(), status = result.state.name, matchedRowId = result.top?.hit?.row?.id,
                    lastCheckedMonth = null,
                ),
            )
        }
    }

    fun saveForNew(name: String) {
        app.scope.launch {
            val id = cabinet.insertMember(Member(name = name.trim(), relation = Member.OTHER))
            save(Member(id, name.trim(), Member.OTHER))
        }
    }
}

@Composable
fun ResultScreen(app: AppContainer, route: ResultRoute, onBack: () -> Unit, onAsk: (BatchQuery) -> Unit) {
    val vm = viewModel(key = route.toString()) { ResultViewModel(app, route) }
    val check = vm.check
    val context = words
    val speaking by app.speaker.speaking.collectAsStateWithLifecycle()
    val savedFor by vm.savedFor.collectAsStateWithLifecycle()
    val members by vm.members.collectAsStateWithLifecycle()
    var saving by rememberSaveable { mutableStateOf(false) }
    val notify = rememberNotifications()
    DisposableEffect(Unit) { onDispose { app.speaker.stop() } }

    Page(stringResource(R.string.result_title), onBack = onBack, largeTitle = false, actions = {
        if (check != null) IconButton(
            if (speaking == SPOKEN) R.drawable.ic_stop_circle_fill else R.drawable.ic_volume_up,
            stringResource(if (speaking == SPOKEN) R.string.stop_reading else R.string.read_aloud),
            { app.speaker.toggle(SPOKEN, context.spokenResult(check)) },
        )
    }) {
        if (check == null) {
            item { Box(Modifier.fillMaxWidth().padding(64.dp), Alignment.Center) { CircularProgressIndicator() } }
            return@Page
        }
        item("head") { Head(check, route.photo) }
        val hit = check.top
        if (hit != null) {
            item("found") { Found(check, hit) }
            item("steps") { NextSteps(check.state) }
            val others = check.hits.drop(1).filter { it.confirmed || it.kind == hit.kind }.take(5)
            if (others.isNotEmpty()) otherRows(others)
        } else {
            item("coverage") { NotListed(check) }
        }
        item("actions") {
            Column(Modifier.padding(horizontal = Space.screen), Arrangement.spacedBy(10.dp)) {
                AppButton(stringResource(R.string.ask_saathi), { onAsk(vm.query) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_chat_bubble)
                if (savedFor.isEmpty()) AppButton(stringResource(R.string.save_to_cabinet), { saving = true }, Modifier.fillMaxWidth(), ButtonKind.TINTED, R.drawable.ic_medication)
                else Text(
                    stringResource(R.string.saved_for, savedFor.joinToString(", ") { context.memberName(it) }),
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp), MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead,
                )
            }
        }
    }
    SaveSheet(saving, members, { saving = false }, onPick = { member -> saving = false; vm.save(member); notify {} }, onNew = { saving = false; vm.saveForNew(it); notify {} })
}

private const val SPOKEN = "result"

@Composable
private fun Head(check: CheckResult, photo: String?) {
    val hit = check.top?.hit
    AppCard(Modifier.padding(horizontal = Space.screen).alarm(check.state), padding = 20.dp) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconDisc(stateIcon(check.state), stateColor(check.state), size = 56.dp)
            ResultBadge(check.state)
        }
        Text(stringResource(stateTitle(check.state)), Modifier.padding(top = 14.dp).semantics { heading() }, style = MaterialTheme.typography.title2)
        val name = hit?.medicineName ?: check.query.brand.ifBlank { check.query.product }
        if (name.isNotBlank()) Text(name, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.headline)
        if (hit != null && hit.row.brand != null && hit.row.brand.isNotBlank()) Text(
            hit.row.product, Modifier.padding(top = 2.dp), MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead,
        )
        if (check.state == ResultState.POSSIBLE && hit != null) {
            CompareBatches(check.query.batch, hit.row.batchRaw, Modifier.padding(top = 12.dp))
            Text(stringResource(R.string.possible_explained), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.subhead)
        } else Text(
            stringResource(R.string.batch_is, hit?.row?.batchRaw ?: check.query.batch), Modifier.padding(top = 2.dp),
            MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead,
        )
        if (photo != null) AsyncImage(
            photo, stringResource(R.string.strip_photo), Modifier.padding(top = 12.dp).fillMaxWidth().height(120.dp).clip(AppShapes.field),
            contentScale = ContentScale.Crop,
        )
    }
}

@Composable
private fun Found(check: CheckResult, top: CheckedHit) {
    val context = words
    val hit = top.hit
    Group(stringResource(if (check.state == ResultState.POSSIBLE) R.string.what_alert_says else R.string.what_failed)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(10.dp)) {
            for (reason in context.reasons(hit)) Text(reason, style = MaterialTheme.typography.body)
            Text(stringResource(R.string.lab_words, hit.row.result), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        }
        RowDivider()
        ListRow(stringResource(R.string.alert), subtitle = context.listName(hit), icon = R.drawable.ic_calendar_month)
        RowDivider(48.dp)
        ListRow(stringResource(R.string.testing_lab), subtitle = listOfNotNull(hit.row.lab, hit.row.state).joinToString(", "), icon = R.drawable.ic_science)
        RowDivider(48.dp)
        ListRow(stringResource(R.string.field_maker), subtitle = hit.row.maker, icon = R.drawable.ic_medication)
        val dates = listOfNotNull(
            hit.row.mfg?.let { stringResource(R.string.made_on, context.month(it, full = false)) },
            hit.row.exp?.let { stringResource(R.string.expires_on, context.month(it, full = false)) },
        )
        if (dates.isNotEmpty()) {
            RowDivider(48.dp)
            ListRow(stringResource(R.string.dates), subtitle = dates.joinToString("\n"), icon = R.drawable.ic_history)
        }
        RowDivider()
        SourceLink(hit, Modifier.padding(horizontal = 16.dp))
    }
}

/** What to do next. Never tells anyone to stop a medicine. */
@Composable
private fun NextSteps(state: ResultState) {
    val context = words
    Group(stringResource(R.string.next_steps)) {
        val steps = listOfNotNull(
            R.string.step_compare.takeIf { state == ResultState.POSSIBLE }, R.string.keep_taking, R.string.step_show, R.string.step_report,
        )
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
            steps.forEachIndexed { i, step -> Text("${i + 1}. " + stringResource(step), style = MaterialTheme.typography.body) }
        }
        RowDivider()
        ListRow(stringResource(R.string.call_helpline), subtitle = stringResource(R.string.helpline_number), icon = R.drawable.ic_call, onClick = { context.dial(IPC_HELPLINE) }, chevron = false)
    }
}

@Composable
private fun NotListed(check: CheckResult) {
    val context = words
    Column(verticalArrangement = Arrangement.spacedBy(Space.betweenCards)) {
        NoteCard(R.drawable.ic_info, stringResource(R.string.not_listed_explained), MaterialTheme.colorScheme.notListed, Modifier.padding(horizontal = Space.screen))
        Group(stringResource(R.string.months_covered)) {
            Text(context.coverageText(check.coverage), Modifier.padding(16.dp), style = MaterialTheme.typography.body)
        }
        NoteCard(R.drawable.ic_medication, stringResource(R.string.keep_taking), MaterialTheme.colorScheme.primary, Modifier.padding(horizontal = Space.screen))
    }
}

private fun LazyListScope.otherRows(others: List<CheckedHit>) = item("others") {
    val context = words
    Group(stringResource(R.string.also_listed)) {
        others.forEachIndexed { i, other ->
            if (i > 0) RowDivider()
            ListRow(other.hit.medicineName, subtitle = stringResource(R.string.batch_is, other.hit.row.batchRaw) + "\n" + context.listName(other.hit) + "\n" + other.hit.row.maker)
        }
    }
}

@Composable
private fun SaveSheet(open: Boolean, members: List<Member>, onClose: () -> Unit, onPick: (Member) -> Unit, onNew: (String) -> Unit) {
    val context = words
    val haptics = LocalHaptics.current
    AppSheet(open, onClose, stringResource(R.string.save_for_whom)) {
        var name by remember { mutableStateOf("") }
        AppCard(padding = 0.dp) {
            members.forEachIndexed { i, member ->
                if (i > 0) RowDivider(48.dp)
                ListRow(context.memberName(member), icon = R.drawable.ic_person, onClick = { haptics.click(); onPick(member) })
            }
        }
        InputField(name, { name = it }, stringResource(R.string.someone_else), hint = stringResource(R.string.hint_name), onDone = { if (name.isNotBlank()) onNew(name) })
        AppButton(stringResource(R.string.add_and_save), { onNew(name) }, Modifier.fillMaxWidth(), enabled = name.isNotBlank(), icon = R.drawable.ic_person_add)
        Text(stringResource(R.string.save_explained), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
    }
}

/** Runs the action after asking for notifications. Before Android 13 there is nothing to ask. */
@Composable
fun rememberNotifications(): (() -> Unit) -> Unit {
    if (Build.VERSION.SDK_INT < 33) return { it() }
    val ask = rememberPermission(Manifest.permission.POST_NOTIFICATIONS, R.string.notify_title, R.string.notify_reason, R.drawable.ic_notifications_active)
    return { ask.ask(it) }
}
