package com.stripcheck.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.stripcheck.app.AppContainer
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.CheckResult
import com.stripcheck.app.data.alerts.CheckedHit
import com.stripcheck.app.data.alerts.Coverage
import com.stripcheck.app.data.alerts.medicineName
import com.stripcheck.app.data.alerts.parseMonth
import com.stripcheck.app.data.alerts.query
import com.stripcheck.app.data.db.AlertHit
import com.stripcheck.app.data.db.Member
import com.stripcheck.app.data.db.SavedMedicine
import com.stripcheck.app.data.match.BatchCompare
import com.stripcheck.app.data.match.BatchNormalizer
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.data.match.Expiry
import com.stripcheck.app.data.match.MatchKind
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.data.match.TabletForm
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.nav.SayBackPage
import com.stripcheck.app.ui.characterName
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.AppCard
import com.stripcheck.app.ui.components.AppIcon
import com.stripcheck.app.ui.components.AppSheet
import com.stripcheck.app.ui.components.Backdrop
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.CareCard
import com.stripcheck.app.ui.components.CompareBatches
import com.stripcheck.app.ui.components.Dome
import com.stripcheck.app.ui.components.GlassButton
import com.stripcheck.app.ui.components.Group
import com.stripcheck.app.ui.components.IPC_HELPLINE
import com.stripcheck.app.ui.components.InputField
import com.stripcheck.app.ui.components.ListRow
import com.stripcheck.app.ui.components.Mark
import com.stripcheck.app.ui.components.NoteCard
import com.stripcheck.app.ui.components.Page
import com.stripcheck.app.ui.components.ResultBadge
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.components.alarm
import com.stripcheck.app.ui.components.dial
import com.stripcheck.app.ui.components.glass
import com.stripcheck.app.ui.components.largeText
import com.stripcheck.app.ui.components.openLink
import com.stripcheck.app.ui.components.pressable
import com.stripcheck.app.ui.components.rememberPermission
import com.stripcheck.app.ui.components.share
import com.stripcheck.app.ui.components.tint
import com.stripcheck.app.ui.coverageText
import com.stripcheck.app.ui.language
import com.stripcheck.app.ui.listShort
import com.stripcheck.app.ui.listTitle
import com.stripcheck.app.ui.memberName
import com.stripcheck.app.ui.month
import com.stripcheck.app.ui.reasons
import com.stripcheck.app.ui.sharedResult
import com.stripcheck.app.ui.spokenResult
import com.stripcheck.app.ui.stateTint
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.Palette
import com.stripcheck.app.ui.theme.batchStyle
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.notListed
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.serif
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.theme.verdict
import com.stripcheck.app.ui.verdict
import com.stripcheck.app.ui.words
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter

class ResultViewModel(private val app: AppContainer, private val route: ResultRoute) : ViewModel() {
    private val cabinet = app.db.cabinet()
    var query by mutableStateOf(route.query())
        private set
    var check by mutableStateOf<CheckResult?>(null)
        private set

    /** The printed expiry month, when the camera, the user or the cabinet gave one. */
    var exp by mutableStateOf(route.exp)
        private set

    /** The listed batch that the user compared with the strip and found to be a different one. */
    var ruledOut by mutableStateOf<AlertHit?>(null)
        private set

    val members = cabinet.members().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The family members who have this batch in the cabinet. */
    val savedFor = combine(cabinet.members(), cabinet.medicines(), snapshotFlow { query }) { members, medicines, query ->
        val norm = BatchNormalizer.norm(query.batch)
        val owners = medicines.filter { it.batchNorm == norm }.map { it.memberId }.toSet()
        members.filter { it.id in owners }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            // A notification only carries the batch. The cabinet knows the medicine.
            if (route.savedId != 0L) cabinet.medicine(route.savedId)?.let {
                query = it.query()
                exp = it.exp
            }
            // Checks again when a new list arrives while this page is open.
            app.alerts.alerts.collect { look() }
        }
    }

    private suspend fun look() {
        val result = app.alerts.check(query)
        // After the user compared, only the very same batch counts.
        val exact = if (ruledOut == null) result.hits else result.hits.filter { it.kind == MatchKind.EXACT }
        check = if (exact.isEmpty()) result.copy(state = ResultState.NOT_LISTED, hits = emptyList()) else result.copy(hits = exact)
    }

    /** The strip says what the list says: check that batch number. */
    fun sameAsListed(hit: AlertHit) {
        query = query.copy(batch = hit.row.batchRaw)
        viewModelScope.launch { look() }
    }

    /** The strip says what the user entered, so the listed batch is another one. */
    fun differsFrom(hit: AlertHit) {
        ruledOut = hit
        viewModelScope.launch { look() }
    }

    fun compareAgain() {
        ruledOut = null
        viewModelScope.launch { look() }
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
                    exp = exp.ifBlank { hit?.row?.exp.orEmpty() }, photoPath = route.photo?.let(app.photos::keep),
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
fun ResultScreen(app: AppContainer, route: ResultRoute, onBack: () -> Unit, onScan: () -> Unit, onSayBack: (SayBackPage) -> Unit, onAsk: (BatchQuery) -> Unit) {
    val vm = viewModel(key = route.toString()) { ResultViewModel(app, route) }
    val check = vm.check
    val context = words
    val speaking by app.speaker.speaking.collectAsStateWithLifecycle()
    val savedFor by vm.savedFor.collectAsStateWithLifecycle()
    val members by vm.members.collectAsStateWithLifecycle()
    var saving by rememberSaveable { mutableStateOf(false) }
    var showing by rememberSaveable { mutableStateOf(false) }
    val notify = rememberNotifications()
    DisposableEffect(Unit) { onDispose { app.speaker.stop() } }

    val hit = check?.top
    val state = check?.state
    // A corrected letter can turn a possible match into a failed batch. The new result is at the top, so the page goes there.
    val list = rememberLazyListState()
    var shown by rememberSaveable { mutableStateOf(state) }
    LaunchedEffect(state) {
        if (shown != null && state != null && shown != state) list.scrollToItem(0)
        shown = state ?: shown
    }
    Page(
        when (state) {
            ResultState.FAILED, ResultState.SPURIOUS -> Backdrop.FAILED
            ResultState.POSSIBLE -> Backdrop.POSSIBLE
            else -> Backdrop.NOT_LISTED
        },
        stringResource(R.string.result_title), onBack = onBack, largeTitle = false, list = list,
        actions = {
            if (check != null) {
                val on = speaking == SPOKEN
                GlassButton(
                    if (on) R.drawable.ln_stop else R.drawable.ln_speaker, stringResource(if (on) R.string.stop_reading else R.string.read_aloud),
                    { app.speaker.toggle(SPOKEN, context.spokenResult(check)) },
                )
                GlassButton(R.drawable.ln_share, stringResource(R.string.share_result), { context.share(context.sharedResult(check)) })
            }
        },
        foot = {
            when (state) {
                null -> Unit
                ResultState.FAILED, ResultState.SPURIOUS -> {
                    AppButton(stringResource(R.string.show_doctor), { showing = true }, Modifier.fillMaxWidth())
                    AppButton(stringResource(R.string.ask_buddy), { onAsk(vm.query) }, Modifier.fillMaxWidth(), ButtonKind.GLASS, R.drawable.ln_chat)
                }
                ResultState.POSSIBLE -> AppButton(stringResource(R.string.scan_strip_again), onScan, Modifier.fillMaxWidth(), icon = R.drawable.ln_scan)
                ResultState.NOT_LISTED -> {
                    if (savedFor.isEmpty()) AppButton(stringResource(R.string.save_and_watch), { saving = true }, Modifier.fillMaxWidth(), icon = R.drawable.ln_plus)
                    AppButton(stringResource(R.string.check_another), onScan, Modifier.fillMaxWidth(), ButtonKind.GLASS)
                }
            }
        },
    ) {
        if (check == null) {
            item { Box(Modifier.fillMaxWidth().padding(64.dp), Alignment.Center) { Mark(size = 48.dp, busy = true) } }
            return@Page
        }
        item("hero") { Hero(check) }
        when {
            hit == null -> {
                item("months") { MonthsSearched(check.coverage) }
                item("sampled") { NoteCard(R.drawable.ln_info, stringResource(R.string.not_listed_explained), MaterialTheme.colorScheme.notListed) }
                vm.ruledOut?.let { near ->
                    item("near") {
                        Group {
                            ListRow(
                                stringResource(R.string.close_batch, near.row.batchRaw), subtitle = near.medicineName + "\n" + context.listShort(near.month, near.kind),
                                icon = R.drawable.ln_possible, onClick = vm::compareAgain,
                            )
                        }
                    }
                }
            }
            check.state == ResultState.POSSIBLE -> {
                item("compare") { Compare(check, hit) }
                BatchCompare.onlySwap(check.query.batch, hit.hit.row.batchRaw)?.takeIf { hit.kind != MatchKind.EXACT }?.let { swap ->
                    item("question") { WhichOne(swap.yours!!, swap.listed!!, { vm.differsFrom(hit.hit) }, { vm.sameAsListed(hit.hit) }) }
                }
                item("failed") { WhatFailed(hit.hit, R.string.what_list_says) }
                item("source") { SourceCard(hit.hit) }
            }
            else -> {
                item("failed") { WhatFailed(hit.hit, R.string.what_failed) }
                item("source") { SourceCard(hit.hit) }
            }
        }
        item("care") { CareCard() }
        // The list's own name for a batch that is on it, otherwise what the strip or the user said.
        val name = when (state) {
            ResultState.FAILED -> hit?.hit?.row?.let { "${it.product} ${it.brand.orEmpty()}" }
            ResultState.NOT_LISTED -> "${check.query.product} ${check.query.brand}"
            else -> null
        }.orEmpty()
        val form = TabletForm.of(name)
        val expires = when (state) {
            ResultState.FAILED -> parseMonth(vm.exp.ifBlank { hit?.hit?.row?.exp.orEmpty() })
            ResultState.NOT_LISTED -> parseMonth(vm.exp)
            else -> null
        }
        if (form != null || expires != null) item("before") { BeforeYouTakeIt(expires, form, TabletForm.strength(name).takeIf { form != null }) }
        if (state == ResultState.FAILED || state == ResultState.NOT_LISTED) item("sayback") {
            AppCard(padding = 0.dp) {
                ListRow(stringResource(R.string.say_title), subtitle = stringResource(R.string.say_row), icon = R.drawable.ln_mic, onClick = { onSayBack(SayBackPage(name.trim(), route.photo)) })
            }
        }
        if (route.photo != null) item("photo") {
            AsyncImage(route.photo, stringResource(R.string.strip_photo), Modifier.fillMaxWidth().height(140.dp).clip(AppShapes.card), contentScale = ContentScale.Crop)
        }
        item("more") {
            Group {
                if (savedFor.isNotEmpty()) ListRow(stringResource(R.string.saved_for, savedFor.joinToString(", ") { context.memberName(it) }), icon = R.drawable.ln_family)
                else if (state != ResultState.NOT_LISTED) ListRow(stringResource(R.string.save_to_cabinet), icon = R.drawable.ln_plus, onClick = { saving = true })
                if (state == ResultState.POSSIBLE || state == ResultState.NOT_LISTED) {
                    if (state == ResultState.POSSIBLE || savedFor.isNotEmpty()) RowDivider()
                    ListRow(stringResource(R.string.ask_buddy), icon = R.drawable.ln_chat, onClick = { onAsk(vm.query) })
                }
                if (hit != null) {
                    RowDivider()
                    ListRow(
                        stringResource(R.string.call_helpline), subtitle = stringResource(R.string.helpline_number), icon = R.drawable.ln_phone,
                        onClick = { context.dial(IPC_HELPLINE) }, end = null,
                    )
                }
            }
        }
        if (hit != null) {
            item("details") { Details(hit.hit) }
            val others = check.hits.drop(1).filter { it.confirmed || it.kind == hit.kind }.take(5)
            if (others.isNotEmpty()) item("others") { OtherRows(others) }
        }
    }
    SaveSheet(saving, members, { saving = false }, onPick = { member -> saving = false; vm.save(member); notify {} }, onNew = { saving = false; vm.saveForNew(it); notify {} })
    AppSheet(showing && hit != null, { showing = false }, stringResource(R.string.show_doctor_title)) { if (check != null && hit != null) ForTheDoctor(check, hit.hit) }
}

private const val SPOKEN = "result"

/** What the check found, in large letters on its colour. */
@Composable
private fun Hero(check: CheckResult) {
    val tint = stateTint(check.state)
    val hit = check.top?.hit
    Column(
        Modifier.fillMaxWidth().alarm(check.state).tint(tint).padding(horizontal = 20.dp, vertical = 20.dp), Arrangement.spacedBy(12.dp),
    ) {
        ResultBadge(check.state)
        Text(stringResource(verdict(check)), Modifier.semantics { heading() }, tint.ink, style = MaterialTheme.typography.verdict)
        if (check.state != ResultState.POSSIBLE) Column {
            Text(hit?.row?.batchRaw ?: check.query.batch, color = tint.ink, style = batchStyle(20))
            val name = hit?.let { "${it.medicineName}, ${it.row.maker}" } ?: check.query.brand.ifBlank { check.query.product }
            Text(name.ifBlank { stringResource(R.string.batch_you_entered) }, color = tint.ink, style = MaterialTheme.typography.subhead)
        }
    }
}

/** The tests that failed, in plain words, then as the laboratory wrote it. */
@Composable
private fun WhatFailed(hit: AlertHit, title: Int) {
    val context = words
    AppCard {
        Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headline)
        for (reason in context.reasons(hit)) Text(reason, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.body)
        var open by rememberSaveable { mutableStateOf(false) }
        var long by remember { mutableStateOf(false) }
        Text(
            stringResource(R.string.lab_words, hit.row.result),
            Modifier.then(if (long || open) Modifier.pressable(label = stringResource(R.string.see_all)) { open = !open } else Modifier).padding(top = 8.dp),
            MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote,
            maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis, onTextLayout = { if (!open) long = it.hasVisualOverflow },
        )
    }
}

/** The expiry month, whether to swallow it whole, and the strength to compare with the prescription. Never a dose. */
@Composable
private fun BeforeYouTakeIt(expires: YearMonth?, form: TabletForm?, strength: String?) {
    val context = words
    val advice = when (form) {
        null -> null
        TabletForm.SLOW -> R.string.whole_title to R.string.whole_slow
        TabletForm.COATED -> R.string.whole_title to R.string.whole_coated
        TabletForm.CAPSULE -> R.string.capsule_title to R.string.capsule_text
        TabletForm.ASK -> R.string.half_title to R.string.half_text
    }
    Group(stringResource(R.string.before_title)) {
        if (expires != null) {
            val month = context.month(expires.toString(), full = false)
            when (Expiry.of(expires, YearMonth.now())) {
                Expiry.PASSED -> ListRow(stringResource(R.string.expired_title), subtitle = stringResource(R.string.expired_text, month), icon = R.drawable.ln_calendar)
                Expiry.THIS_MONTH -> ListRow(stringResource(R.string.expires_soon_title), subtitle = stringResource(R.string.expires_soon_text, month), icon = R.drawable.ln_calendar)
                Expiry.LATER -> ListRow(stringResource(R.string.expires_on, month), subtitle = stringResource(R.string.expires_later_text), icon = R.drawable.ln_calendar)
            }
        }
        if (form != null && advice != null) {
            if (expires != null) RowDivider()
            ListRow(
                stringResource(advice.first),
                subtitle = stringResource(advice.second) + "\n" + stringResource(if (form == TabletForm.ASK) R.string.source_fda else R.string.source_nhs),
                icon = R.drawable.ln_care, onClick = { context.openLink(form.source) }, end = R.drawable.ln_open,
            )
        }
        if (strength != null) {
            RowDivider()
            ListRow(stringResource(R.string.strength_is, strength), subtitle = stringResource(R.string.strength_text), icon = R.drawable.ln_pen)
        }
    }
}

@Composable
private fun SourceCard(hit: AlertHit) {
    val context = words
    Row(
        Modifier.fillMaxWidth().pressable(label = stringResource(R.string.open_source)) { context.openLink(hit.sourceUrl) }.glass().padding(horizontal = 18.dp, vertical = 14.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(context.listTitle(hit.month, hit.kind), style = MaterialTheme.typography.headline)
            Text(stringResource(R.string.open_on_site), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        }
        AppIcon(R.drawable.ln_open, null)
    }
}

/** The two batch numbers above each other. When they are the same, the names are what differs. */
@Composable
private fun Compare(check: CheckResult, top: CheckedHit) {
    val context = words
    val hit = top.hit
    AppCard {
        if (top.kind == MatchKind.EXACT) {
            for ((label, name) in listOf(
                R.string.batch_yours to listOf(check.query.brand.ifBlank { check.query.product }, check.query.maker).filter { it.isNotBlank() }.joinToString(", "),
                R.string.batch_in_alert to "${hit.medicineName}, ${hit.row.maker}",
            )) {
                Text(stringResource(label), Modifier.padding(top = 4.dp), MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
                Text(name, Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.headline)
            }
            Text(hit.row.batchRaw, style = batchStyle(19))
        } else {
            CompareBatches(check.query.batch, hit.row.batchRaw)
            Text(hit.medicineName, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headline)
            Text(hit.row.maker, color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        }
        Text(context.listShort(hit.month, hit.kind), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
    }
}

/** Only the strip can tell a letter O from a zero, so the user is asked. */
@Composable
private fun WhichOne(yours: Char, listed: Char, onYours: () -> Unit, onListed: () -> Unit) {
    val context = words
    val haptics = LocalHaptics.current
    val button = @Composable { c: Char, modifier: Modifier, onClick: () -> Unit ->
        Row(
            modifier.pressable { haptics.click(); onClick() }.clip(RoundedCornerShape(24.dp)).background(Palette.ink).heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Text(c.uppercase(), Modifier.clearAndSetSemantics {}, Palette.lamp, style = batchStyle(32))
            Text(context.characterName(c), color = Palette.paper, style = MaterialTheme.typography.headline)
        }
    }
    AppCard {
        Text(stringResource(R.string.which_one), Modifier.padding(bottom = 10.dp).semantics { heading() }, style = MaterialTheme.typography.headline)
        if (largeText) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            button(listed, Modifier.fillMaxWidth(), onListed)
            button(yours, Modifier.fillMaxWidth(), onYours)
        } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            button(listed, Modifier.weight(1f), onListed)
            button(yours, Modifier.weight(1f), onYours)
        }
    }
}

private const val MONTHS_IN_ROW = 8

/** One bubble for every month searched, so "not on a list" always says which lists. */
@Composable
private fun MonthsSearched(coverage: Coverage) {
    val context = words
    val central = coverage.central.flatMap(::months).toSet()
    val state = coverage.state.flatMap(::months).toSet()
    val all = (central + state).sorted()
    if (all.isEmpty()) return
    val name = DateTimeFormatter.ofPattern("LLL", context.language)
    fun label(month: YearMonth) = context.month(month.toString(), full = false)
    AppCard {
        Column(Modifier.padding(bottom = 10.dp)) {
            Text(stringResource(R.string.months_searched, all.size), Modifier.semantics { heading() }, style = MaterialTheme.typography.headline)
            Text(stringResource(R.string.month_range, label(all.first()), label(all.last())), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        }
        Column(Modifier.clearAndSetSemantics {}, Arrangement.spacedBy(8.dp)) {
            // The bubbles have a fixed size, so their labels do too. The text below says the same at any size.
            val size = with(LocalDensity.current) { 11.dp.toSp() }
            for (row in all.chunked(MONTHS_IN_ROW)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                for (month in row) Dome(if (month in central && month in state) MonthBoth else MonthOne, Modifier.weight(1f).aspectRatio(1f), fill = 0.62f) {
                    Text(
                        month.format(name).trimEnd('.', '॰'), color = Palette.deepBlue,
                        style = MaterialTheme.typography.footnote.copy(fontSize = size, lineHeight = size * 1.3f, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
                    )
                }
                repeat(MONTHS_IN_ROW - row.size) { Box(Modifier.weight(1f)) }
            }
        }
        Text(context.coverageText(coverage), Modifier.padding(top = 12.dp), MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
    }
}

private val MonthBoth = Color(0xFFB9D3EF)
private val MonthOne = Color(0xFFE4EDF7)

private fun months(span: Coverage.Span) = generateSequence(span.from) { it.plusMonths(1) }.takeWhile { it <= span.to }.toList()

@Composable
private fun Details(hit: AlertHit) {
    val context = words
    Group(stringResource(R.string.more_details)) {
        if (!hit.row.brand.isNullOrBlank()) {
            ListRow(stringResource(R.string.field_generic), subtitle = hit.row.product)
            RowDivider()
        }
        ListRow(stringResource(R.string.field_maker), subtitle = hit.row.maker)
        RowDivider()
        ListRow(stringResource(R.string.testing_lab), subtitle = listOfNotNull(hit.row.lab, hit.row.state).joinToString(", "))
        val dates = listOfNotNull(
            hit.row.mfg?.let { stringResource(R.string.made_on, context.month(it, full = false)) },
            hit.row.exp?.let { stringResource(R.string.expires_on, context.month(it, full = false)) },
        )
        if (dates.isNotEmpty()) {
            RowDivider()
            ListRow(stringResource(R.string.dates), subtitle = dates.joinToString("\n"))
        }
    }
}

@Composable
private fun OtherRows(others: List<CheckedHit>) {
    val context = words
    Group(stringResource(R.string.also_listed)) {
        others.forEachIndexed { i, other ->
            if (i > 0) RowDivider()
            val hit = other.hit
            ListRow(hit.medicineName, subtitle = stringResource(R.string.batch_is, hit.row.batchRaw) + "\n" + context.listShort(hit.month, hit.kind) + "\n" + hit.row.maker)
        }
    }
}

/** Everything a chemist needs, large enough to read across a counter. */
@Composable
private fun ColumnScope.ForTheDoctor(check: CheckResult, hit: AlertHit) {
    val context = words
    Text(stringResource(verdict(check)), style = MaterialTheme.typography.headline)
    AppCard {
        Text(stringResource(R.string.field_batch), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        Text(hit.row.batchRaw, style = batchStyle(30))
        Text(hit.medicineName, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.serif)
        if (!hit.row.brand.isNullOrBlank()) Text(hit.row.product, style = MaterialTheme.typography.subhead)
        Text(hit.row.maker, color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead)
    }
    AppCard {
        Text(stringResource(R.string.what_failed), style = MaterialTheme.typography.headline)
        Text(hit.row.result, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.body)
        Text(
            context.listTitle(hit.month, hit.kind) + "\n" + listOfNotNull(hit.row.lab, hit.row.state).joinToString(", "), Modifier.padding(top = 8.dp),
            MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote,
        )
    }
    Text(stringResource(R.string.ask_replacement), style = MaterialTheme.typography.body)
    Text(stringResource(R.string.keep_taking), style = MaterialTheme.typography.headline)
    AppButton(stringResource(R.string.share_result), { context.share(context.sharedResult(check)) }, Modifier.fillMaxWidth(), icon = R.drawable.ln_share)
}

@Composable
private fun SaveSheet(open: Boolean, members: List<Member>, onClose: () -> Unit, onPick: (Member) -> Unit, onNew: (String) -> Unit) {
    val context = words
    val haptics = LocalHaptics.current
    AppSheet(open, onClose, stringResource(R.string.save_for_whom)) {
        var name by remember { mutableStateOf("") }
        AppCard(padding = 0.dp) {
            members.forEachIndexed { i, member ->
                if (i > 0) RowDivider()
                ListRow(context.memberName(member), icon = R.drawable.ln_person, onClick = { haptics.click(); onPick(member) })
            }
        }
        InputField(name, { name = it }, stringResource(R.string.someone_else), hint = stringResource(R.string.hint_name), onDone = { if (name.isNotBlank()) onNew(name) })
        AppButton(stringResource(R.string.add_and_save), { onNew(name) }, Modifier.fillMaxWidth(), enabled = name.isNotBlank(), icon = R.drawable.ln_person_add)
        Text(stringResource(R.string.save_explained), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
    }
}

/** Runs the action after asking for notifications. Before Android 13 there is nothing to ask. */
@Composable
fun rememberNotifications(): (() -> Unit) -> Unit {
    if (Build.VERSION.SDK_INT < 33) return { it() }
    val ask = rememberPermission(Manifest.permission.POST_NOTIFICATIONS, R.string.notify_title, R.string.notify_reason, R.drawable.ln_bell)
    return { ask.ask(it) }
}
