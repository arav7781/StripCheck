package com.stripcheck.app.ui.screens

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.stripcheck.app.AppContainer
import com.stripcheck.app.R
import com.stripcheck.app.data.db.AlertEntity
import com.stripcheck.app.data.db.Member
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.nav.route
import com.stripcheck.app.ui.Person
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.AppIcon
import com.stripcheck.app.ui.components.Backdrop
import com.stripcheck.app.ui.components.FieldLook
import com.stripcheck.app.ui.components.GlassButton
import com.stripcheck.app.ui.components.IconButton
import com.stripcheck.app.ui.components.IconDisc
import com.stripcheck.app.ui.components.InputField
import com.stripcheck.app.ui.components.Page
import com.stripcheck.app.ui.components.SectionTitle
import com.stripcheck.app.ui.components.StripPicture
import com.stripcheck.app.ui.components.glass
import com.stripcheck.app.ui.components.largeText
import com.stripcheck.app.ui.components.pressable
import com.stripcheck.app.ui.family
import com.stripcheck.app.ui.isHindi
import com.stripcheck.app.ui.listShort
import com.stripcheck.app.ui.memberName
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.Palette
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.failed
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.largeTitle
import com.stripcheck.app.ui.theme.link
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.title2
import com.stripcheck.app.ui.words
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

class HomeViewModel(app: AppContainer) : ViewModel() {
    val search = LiveSearch(app, viewModelScope)
    val alerts = app.alerts.alerts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val family = app.family().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

@Composable
fun HomeScreen(
    app: AppContainer, onScan: () -> Unit, onResult: (ResultRoute) -> Unit, onFamily: (Long) -> Unit, onAlert: (Long) -> Unit, onSettings: () -> Unit, onSayBack: () -> Unit,
) {
    val vm = viewModel { HomeViewModel(app) }
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val family by vm.family.collectAsStateWithLifecycle()
    val found = vm.search.found
    Page(Backdrop.HOME, "", spacing = 18.dp) {
        item("head") { Header(onSettings) }
        item("title") {
            Text(stringResource(R.string.home_title), Modifier.fillMaxWidth().widthIn(max = 320.dp).semantics { heading() }, style = MaterialTheme.typography.largeTitle)
        }
        item("strip") { StripPanel(vm.search, onScan, onResult) }
        if (found != null) {
            searchResults(found, onResult)
            return@Page
        }
        val warned = family.filter { it.listed.isNotEmpty() }
        for (person in warned) item("warning-${person.member.id}") {
            WarningRow(person, alerts, Modifier.animateItem()) { person.listed.singleOrNull()?.let { onResult(it.medicine.route()) } ?: onFamily(person.member.id) }
        }
        item("sayback") { SayBackRow(onSayBack) }
        val latest = alerts.firstOrNull()
        if (warned.isEmpty() && latest != null) item("latest") { LatestRow(latest) { onAlert(latest.id) } }
        if (family.isNotEmpty()) item("family") { FamilyCards(family, onFamily) }
    }
}

@Composable
private fun Header(onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Image(painterResource(R.drawable.logo), null, Modifier.size(34.dp))
        Text(stringResource(R.string.app_name), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.title2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Offers the other language, written in that language.
        val hindi = words.isHindi
        Box(
            Modifier.pressable(label = stringResource(R.string.language)) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(if (hindi) "en" else "hi"))
            }.glass(AppShapes.pill).heightIn(min = Space.touch).padding(horizontal = 16.dp),
            Alignment.Center,
        ) { Text(stringResource(if (hindi) R.string.language_en else R.string.language_hi), style = MaterialTheme.typography.headline) }
        GlassButton(R.drawable.ln_tune, stringResource(R.string.settings), onSettings)
    }
}

/** Scan, or type. The print on the picture is a real row: batch OT-252343 is on the central list of October 2026. */
@Composable
private fun StripPanel(search: LiveSearch, onScan: () -> Unit, onResult: (ResultRoute) -> Unit) {
    val focus = LocalFocusManager.current
    val go = { if (search.isBatch) onResult(ResultRoute(search.text.trim())) else focus.clearFocus() }
    Column(Modifier.fillMaxWidth().glass(AppShapes.panel).padding(14.dp), Arrangement.spacedBy(12.dp)) {
        if (search.text.isEmpty()) StripPicture("OT-252343", "02/2028")
        AppButton(stringResource(R.string.scan_strip), onScan, Modifier.fillMaxWidth(), icon = R.drawable.ln_scan)
        InputField(
            search.text, search::type, stringResource(R.string.search_label), hint = stringResource(R.string.search_hint), showLabel = false, look = FieldLook.PILL,
            keyboard = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Search), onDone = go,
        ) {
            if (search.text.isNotEmpty()) IconButton(R.drawable.ln_close, stringResource(R.string.clear_search), { search.type("") }, size = 20.dp)
            Box(Modifier.size(Space.touch).pressable(onClick = go), Alignment.Center) {
                IconDisc(R.drawable.ln_arrow, Palette.ink, tint = Palette.paper, description = stringResource(R.string.check_batch))
            }
        }
    }
}

/** The way into "Say it back", next to the batch check: what you do with the tablet matters too. */
@Composable
private fun SayBackRow(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onClick).glass().padding(horizontal = 16.dp, vertical = 14.dp),
        Arrangement.spacedBy(14.dp), if (largeText) Alignment.Top else Alignment.CenterVertically,
    ) {
        IconDisc(R.drawable.ln_mic, Palette.leaf, size = 46.dp)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.say_title), style = MaterialTheme.typography.headline)
            Text(stringResource(R.string.say_row), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote)
        }
        AppIcon(R.drawable.ln_chevron, null, size = 20.dp)
    }
}

@Composable
private fun WarningRow(person: Person, alerts: List<AlertEntity>, modifier: Modifier, onClick: () -> Unit) {
    val context = words
    val top = person.listed.first()
    val rows = alerts.find { it.month == top.hit.month && it.kind == top.hit.kind }?.rowCount
    val self = person.member.relation == Member.SELF
    val count = person.listed.size
    val title = when {
        person.certain && self -> pluralStringResource(R.plurals.listed_yours, count, count)
        person.certain -> pluralStringResource(R.plurals.listed_other, count, count, context.memberName(person.member))
        self -> pluralStringResource(R.plurals.maybe_yours, count, count)
        else -> pluralStringResource(R.plurals.maybe_other, count, count, context.memberName(person.member))
    }
    Row(
        modifier.fillMaxWidth().pressable(onClick = onClick).glass().padding(horizontal = 16.dp, vertical = 14.dp),
        Arrangement.spacedBy(14.dp), if (largeText) Alignment.Top else Alignment.CenterVertically,
    ) {
        IconDisc(R.drawable.ln_bell, MaterialTheme.colorScheme.failed, size = 46.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headline)
            Text(
                listOfNotNull(context.listShort(top.hit.month, top.hit.kind), rows?.let { stringResource(R.string.batches_count, it) }).joinToString(", "),
                color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote,
            )
            Text(stringResource(R.string.keep_taking), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.footnote)
        }
        AppIcon(R.drawable.ln_chevron, null, size = 20.dp)
    }
}

@Composable
private fun LatestRow(alert: AlertEntity, onClick: () -> Unit) {
    val context = words
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onClick).glass().padding(horizontal = 16.dp, vertical = 14.dp),
        Arrangement.spacedBy(14.dp), if (largeText) Alignment.Top else Alignment.CenterVertically,
    ) {
        IconDisc(R.drawable.ln_calendar, Palette.turmeric, size = 46.dp, tint = Palette.ink)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.newest_list), style = MaterialTheme.typography.headline)
            Text(
                context.listShort(alert.month, alert.kind) + ", " + stringResource(R.string.batches_count, alert.rowCount),
                color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote,
            )
        }
        AppIcon(R.drawable.ln_chevron, null, size = 20.dp)
    }
}

/** Up to three people next to each other. People with a listed medicine come first when there are more. */
@Composable
private fun FamilyCards(family: List<Person>, onFamily: (Long) -> Unit) {
    val context = words
    val shown = if (family.size <= 3) family else family.sortedByDescending { it.listed.size }.take(3)
    Column(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.family_title)) {
            Box(Modifier.heightIn(min = Space.touch).pressable { onFamily(0) }.padding(horizontal = 4.dp), Alignment.Center) {
                Text(stringResource(R.string.see_all), color = MaterialTheme.colorScheme.link, style = MaterialTheme.typography.footnote.copy(fontWeight = FontWeight.SemiBold))
            }
        }
        val shape = RoundedCornerShape(24.dp)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            for (person in shown) Column(
                Modifier.weight(1f).pressable { onFamily(person.member.id) }.glass(shape).padding(14.dp), Arrangement.spacedBy(2.dp),
            ) {
                Text(context.memberName(person.member), style = MaterialTheme.typography.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (person.listed.isEmpty()) Text(
                    pluralStringResource(R.plurals.saved_count, person.medicines.size, person.medicines.size), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote,
                ) else Text(
                    stringResource(if (person.certain) R.string.listed_count else R.string.maybe_count, person.listed.size),
                    color = MaterialTheme.colorScheme.failed, style = MaterialTheme.typography.footnote.copy(fontWeight = FontWeight.SemiBold),
                )
            }
            if (shown.size < 3) Row(
                Modifier.weight((3 - shown.size).toFloat()).pressable { onFamily(ADD_PERSON) }.glass(shape).heightIn(min = 72.dp).padding(14.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                AppIcon(R.drawable.ln_plus, null, size = 20.dp)
                Text(stringResource(R.string.add_person), Modifier.weight(1f), style = MaterialTheme.typography.footnote.copy(fontWeight = FontWeight.SemiBold))
            }
        }
    }
}

/** Instead of a person: opens the Family page with the form for a new one. */
const val ADD_PERSON = -1L
