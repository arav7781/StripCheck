package com.stripcheck.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.stripcheck.app.AppContainer
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.state
import com.stripcheck.app.data.db.Member
import com.stripcheck.app.data.db.SavedMedicine
import com.stripcheck.app.data.match.Repeat
import com.stripcheck.app.data.match.SameMedicine
import com.stripcheck.app.data.settings.Settings
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.nav.route
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.AppCard
import com.stripcheck.app.ui.components.AppIcon
import com.stripcheck.app.ui.components.AppSheet
import com.stripcheck.app.ui.components.Backdrop
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.CareCard
import com.stripcheck.app.ui.components.Dome
import com.stripcheck.app.ui.components.EmptyState
import com.stripcheck.app.ui.components.GlassButton
import com.stripcheck.app.ui.components.Group
import com.stripcheck.app.ui.components.InputField
import com.stripcheck.app.ui.components.ListRow
import com.stripcheck.app.ui.components.Page
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.components.SegmentedControl
import com.stripcheck.app.ui.components.StateTag
import com.stripcheck.app.ui.components.SwitchRow
import com.stripcheck.app.ui.components.glass
import com.stripcheck.app.ui.components.largeText
import com.stripcheck.app.ui.components.pageBottom
import com.stripcheck.app.ui.components.pressable
import com.stripcheck.app.ui.components.rememberLast
import com.stripcheck.app.ui.components.tabletColor
import com.stripcheck.app.ui.family
import com.stripcheck.app.ui.memberName
import com.stripcheck.app.ui.month
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.Palette
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.batchStyle
import com.stripcheck.app.ui.theme.failed
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.words
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FamilyViewModel(private val app: AppContainer) : ViewModel() {
    private val cabinet = app.db.cabinet()

    /** Null until the first read, so the empty page does not flash. */
    val family = app.family().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** The medicine just deleted. It can be put back for four seconds. */
    var removed by mutableStateOf<SavedMedicine?>(null)
        private set
    private var forget: Job? = null
    private var deleting: Job? = null

    fun delete(medicine: SavedMedicine) {
        removed?.let(::dropPhoto)
        removed = medicine
        forget?.cancel()
        // In the app's scope, so leaving the page does not lose the delete.
        deleting = app.scope.launch { cabinet.delete(medicine.id) }
        forget = viewModelScope.launch {
            delay(4000)
            removed = null
            dropPhoto(medicine)
        }
    }

    fun undo() {
        val medicine = removed ?: return
        val before = deleting
        forget?.cancel()
        removed = null
        app.scope.launch {
            before?.join()
            cabinet.insert(medicine)
        }
    }

    fun rename(member: Member, name: String) {
        app.scope.launch { cabinet.updateMember(member.copy(name = name.trim())) }
    }

    fun add(name: String, then: (Long) -> Unit) {
        viewModelScope.launch { then(cabinet.insertMember(Member(name = name.trim(), relation = Member.OTHER))) }
    }

    /** Only people without saved medicines can be removed. */
    fun remove(member: Member) {
        app.scope.launch { cabinet.deleteMember(member) }
    }

    private fun dropPhoto(medicine: SavedMedicine) {
        medicine.photoPath?.let { path -> app.scope.launch { File(path).delete() } }
    }

    override fun onCleared() {
        removed?.let(::dropPhoto)
    }
}

/** Which form is open. */
private sealed interface Form {
    data object Add : Form
    data object NewPerson : Form
    data class Edit(val member: Member, val canRemove: Boolean) : Form
}

/** [show] is the person to open on, or [ADD_PERSON]. With 0 the page stays where it was. */
@Composable
fun FamilyScreen(app: AppContainer, show: Long, onShown: () -> Unit, onScan: () -> Unit, onResult: (ResultRoute) -> Unit) {
    val vm = viewModel { FamilyViewModel(app) }
    val family by vm.family.collectAsStateWithLifecycle()
    val settings by app.settings.settings.collectAsStateWithLifecycle(Settings())
    val notify = rememberNotifications()
    var form by remember { mutableStateOf<Form?>(null) }
    var held by remember { mutableStateOf<SavedMedicine?>(null) }
    var chosen by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(show) {
        if (show == 0L) return@LaunchedEffect
        if (show == ADD_PERSON) form = Form.NewPerson else chosen = show
        onShown()
    }
    // The row goes at once, not when the database has answered. Else a quick "Undo" finds it still pushed aside, and it stays there.
    val removed = vm.removed
    val people = family.orEmpty().map { if (removed == null) it else it.without(removed) }
    val person = people.find { it.member.id == chosen } ?: people.maxByOrNull { it.listed.size * 100 + it.medicines.size.coerceAtMost(99) }
    val context = words
    Page(
        Backdrop.FAMILY, stringResource(R.string.family_title),
        actions = { GlassButton(R.drawable.ln_plus, stringResource(R.string.add), { form = Form.Add }) },
        overlay = {
            val last = rememberLast(vm.removed)
            AnimatedVisibility(
                vm.removed != null, Modifier.align(Alignment.BottomCenter).padding(bottom = pageBottom() + 12.dp),
                enter = fadeIn(tween(Motion.REDUCED_MS)), exit = fadeOut(tween(Motion.REDUCED_MS)),
            ) { UndoBar(last?.label.orEmpty(), vm::undo) }
        },
    ) {
        if (person == null) return@Page
        if (people.size > 1) item("people") {
            SegmentedControl(people.map { it.member.id to context.memberName(it.member) }, person.member.id, { chosen = it }, Modifier.fillMaxWidth().padding(bottom = 4.dp), glass = true)
        }
        if (person.medicines.isEmpty()) item("empty-${person.member.id}") {
            EmptyState(Palette.clay, stringResource(R.string.cabinet_empty), stringResource(R.string.cabinet_empty_text)) {
                AppButton(stringResource(R.string.scan_strip), onScan, icon = R.drawable.ln_scan)
            }
        }
        items(person.medicines, key = { "medicine-${it.id}" }) { medicine ->
            SwipeToDelete({ vm.delete(medicine) }, Modifier.animateItem(placementSpec = Motion.default())) {
                MedicineRow(medicine, { vm.delete(medicine) }, { onResult(medicine.route()) }, { held = medicine })
            }
        }
        val twice = SameMedicine.find(person.medicines.map { it.label to "${it.product} ${it.brand}" })
        if (twice.isNotEmpty()) item("twice-${person.member.id}") { TwiceCard(twice) }
        if (person.listed.isNotEmpty()) item("care") { CareCard() }
        item("watch") {
            AppCard(padding = 0.dp) {
                SwitchRow(stringResource(R.string.daily_watch), stringResource(R.string.daily_watch_saved), settings.watch) { on ->
                    app.setWatch(on)
                    if (on) notify {}
                }
            }
        }
        if (person.member.relation != Member.SELF || person.member.name.isNotBlank()) item("edit") {
            AppButton(
                stringResource(R.string.edit_person, context.memberName(person.member)),
                { form = Form.Edit(person.member, person.medicines.isEmpty() && person.member.relation != Member.SELF) }, kind = ButtonKind.PLAIN, icon = R.drawable.ln_pen,
            )
        }
    }
    FormSheet(form, { form = it }, vm, onScan) { chosen = it }
    val item = rememberLast(held)
    AppSheet(held != null, { held = null }, item?.label.orEmpty()) {
        AppButton(stringResource(R.string.see_details), { held = null; item?.let { onResult(it.route()) } }, Modifier.fillMaxWidth())
        AppButton(stringResource(R.string.delete), { held = null; item?.let(vm::delete) }, Modifier.fillMaxWidth(), ButtonKind.DELETE, R.drawable.ln_trash)
    }
}

/** The same ingredient under two names. It only sends the family to the doctor: sometimes both are meant. */
@Composable
private fun TwiceCard(twice: List<Repeat>) {
    Group {
        twice.forEachIndexed { i, repeat ->
            if (i > 0) RowDivider()
            ListRow(
                stringResource(R.string.twice_title),
                subtitle = stringResource(R.string.twice_text, repeat.names.joinToString(", "), repeat.ingredients), icon = R.drawable.ln_possible,
            )
        }
    }
}

@Composable
private fun MedicineRow(medicine: SavedMedicine, onDelete: () -> Unit, onOpen: () -> Unit, onHold: () -> Unit) {
    val haptics = LocalHaptics.current
    val delete = stringResource(R.string.delete)
    Row(
        Modifier.fillMaxWidth().pressable(onLongClick = { haptics.longPress(); onHold() }, onClick = onOpen)
            .semantics { customActions = listOf(CustomAccessibilityAction(delete) { onDelete(); true }) }
            .glass().heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        if (medicine.photoPath != null) AsyncImage(medicine.photoPath, null, Modifier.size(48.dp).clip(AppShapes.pill), contentScale = ContentScale.Crop)
        else Dome(tabletColor(medicine.label), 48.dp)
        Column(Modifier.weight(1f)) {
            Text(medicine.label, style = MaterialTheme.typography.headline)
            Text(medicine.batchRaw, color = MaterialTheme.colorScheme.secondaryText, style = batchStyle(13))
            if (medicine.exp.isNotBlank()) Text(
                stringResource(R.string.expires_on, words.month(medicine.exp, full = false)), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote,
            )
            if (largeText) StateTag(medicine.state())
        }
        if (!largeText) StateTag(medicine.state())
    }
}

/** Swipe left to delete. */
@Composable
private fun SwipeToDelete(onDelete: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val reduced = LocalReducedMotion.current
    var width by remember { mutableFloatStateOf(1f) }
    val at = remember { Animatable(0f) }
    Box(modifier.onSizeChanged { width = it.width.toFloat() }) {
        if (at.value < 0f) Box(
            Modifier.matchParentSize().clip(AppShapes.card).background(MaterialTheme.colorScheme.failed).padding(end = 24.dp), Alignment.CenterEnd,
        ) { AppIcon(R.drawable.ln_trash, null, tint = Color.White) }
        Box(
            Modifier.offset { IntOffset(at.value.roundToInt(), 0) }.draggable(
                rememberDraggableState { scope.launch { at.snapTo((at.value + it).coerceIn(-width, 0f)) } }, Orientation.Horizontal,
                onDragStopped = { speed ->
                    if (at.value < -width * 0.4f || speed < -2500f) {
                        if (!reduced) at.animateTo(-width, tween(Motion.TAB_MS))
                        onDelete()
                    } else at.animateTo(0f, Motion.default())
                },
            ),
        ) { content() }
    }
}

@Composable
private fun UndoBar(name: String, onUndo: () -> Unit) {
    Row(
        Modifier.padding(horizontal = Space.screen).clip(AppShapes.card).background(Palette.ink)
            .semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.deleted, name), Modifier.weight(1f, fill = false), Palette.paper, style = MaterialTheme.typography.subhead)
        Row(
            Modifier.heightIn(min = Space.touch).pressable(onClick = onUndo).padding(horizontal = 16.dp),
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            AppIcon(R.drawable.ln_undo, null, size = 18.dp, tint = Palette.lamp)
            Text(stringResource(R.string.undo), color = Palette.lamp, style = MaterialTheme.typography.headline)
        }
    }
}

@Composable
private fun FormSheet(form: Form?, open: (Form?) -> Unit, vm: FamilyViewModel, onScan: () -> Unit, onAdded: (Long) -> Unit) {
    val shown = rememberLast(form)
    val member = (shown as? Form.Edit)?.member
    val current = member?.let { words.memberName(it) }.orEmpty()
    AppSheet(form != null, { open(null) }, stringResource(when (shown) { Form.Add -> R.string.add; is Form.Edit -> R.string.edit_name; else -> R.string.add_person })) {
        if (shown == Form.Add) {
            AppCard(padding = 0.dp) {
                ListRow(stringResource(R.string.add_medicine), subtitle = stringResource(R.string.add_medicine_text), icon = R.drawable.ln_scan, onClick = { open(null); onScan() })
                RowDivider()
                ListRow(stringResource(R.string.add_person), icon = R.drawable.ln_person_add, onClick = { open(Form.NewPerson) })
            }
            return@AppSheet
        }
        var name by remember(shown) { mutableStateOf(current) }
        val save = {
            if (name.isNotBlank()) {
                if (member == null) vm.add(name, onAdded) else if (name != current) vm.rename(member, name)
                open(null)
            }
        }
        InputField(name, { name = it }, stringResource(R.string.field_name), hint = stringResource(R.string.hint_name), onDone = save)
        AppButton(stringResource(R.string.save), save, Modifier.fillMaxWidth(), enabled = name.isNotBlank())
        if ((shown as? Form.Edit)?.canRemove == true) AppButton(
            stringResource(R.string.remove_person), { member?.let(vm::remove); open(null) }, Modifier.fillMaxWidth(), ButtonKind.DELETE, R.drawable.ln_trash,
        )
    }
}
