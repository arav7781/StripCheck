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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.nav.route
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.AppIcon
import com.stripcheck.app.ui.components.AppSheet
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.EmptyState
import com.stripcheck.app.ui.components.IconButton
import com.stripcheck.app.ui.components.IconDisc
import com.stripcheck.app.ui.components.InputField
import com.stripcheck.app.ui.components.LocalBottomSpace
import com.stripcheck.app.ui.components.NoteCard
import com.stripcheck.app.ui.components.Page
import com.stripcheck.app.ui.components.RowDivider
import com.stripcheck.app.ui.components.SectionTitle
import com.stripcheck.app.ui.components.StatusDot
import com.stripcheck.app.ui.components.pressable
import com.stripcheck.app.ui.components.rememberLast
import com.stripcheck.app.ui.components.rowShape
import com.stripcheck.app.ui.memberName
import com.stripcheck.app.ui.month
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.failed
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.subhead
import com.stripcheck.app.ui.words
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

class CabinetViewModel(private val app: AppContainer) : ViewModel() {
    private val cabinet = app.db.cabinet()

    /** Null until the first read, so the empty page does not flash. */
    val family = combine(cabinet.members(), cabinet.medicines()) { members, medicines ->
        members.map { member -> member to medicines.filter { it.memberId == member.id } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** The medicine just deleted. It can be put back for four seconds. */
    var removed by mutableStateOf<SavedMedicine?>(null)
        private set
    private var forget: Job? = null

    fun delete(medicine: SavedMedicine) {
        removed?.let(::dropPhoto)
        removed = medicine
        forget?.cancel()
        // In the app's scope, so leaving the page does not lose the delete.
        app.scope.launch { cabinet.delete(medicine.id) }
        forget = viewModelScope.launch {
            delay(4000)
            removed = null
            dropPhoto(medicine)
        }
    }

    fun undo() {
        val medicine = removed ?: return
        forget?.cancel()
        removed = null
        app.scope.launch { cabinet.insert(medicine) }
    }

    fun rename(member: Member, name: String) {
        app.scope.launch { cabinet.updateMember(member.copy(name = name.trim())) }
    }

    fun add(name: String) {
        app.scope.launch { cabinet.insertMember(Member(name = name.trim(), relation = Member.OTHER)) }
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

private sealed interface Person {
    data object New : Person
    data class Known(val member: Member, val canRemove: Boolean) : Person
}

@Composable
fun CabinetScreen(app: AppContainer, onScan: () -> Unit, onResult: (ResultRoute) -> Unit) {
    val vm = viewModel { CabinetViewModel(app) }
    val family by vm.family.collectAsStateWithLifecycle()
    var person by remember { mutableStateOf<Person?>(null) }
    var chosen by remember { mutableStateOf<SavedMedicine?>(null) }
    val list = family
    Page(
        stringResource(R.string.tab_cabinet), spacing = 0.dp,
        actions = {
            IconButton(R.drawable.ic_person_add, stringResource(R.string.add_person), { person = Person.New })
            IconButton(R.drawable.ic_add, stringResource(R.string.add_medicine), onScan)
        },
        overlay = {
            val last = rememberLast(vm.removed)
            AnimatedVisibility(
                vm.removed != null, Modifier.align(Alignment.BottomCenter).padding(bottom = LocalBottomSpace.current + 12.dp),
                enter = fadeIn(tween(Motion.REDUCED_MS)), exit = fadeOut(tween(Motion.REDUCED_MS)),
            ) { UndoBar(last?.label.orEmpty(), vm::undo) }
        },
    ) {
        if (list == null) return@Page
        if (list.all { it.second.isEmpty() }) {
            item("empty") {
                EmptyState(R.drawable.ic_medication, stringResource(R.string.cabinet_empty), stringResource(R.string.cabinet_empty_text)) {
                    AppButton(stringResource(R.string.scan_card_title), onScan, icon = R.drawable.ic_qr_code_scanner)
                }
            }
        } else item("watched") {
            NoteCard(R.drawable.ic_notifications_active, stringResource(R.string.cabinet_watched), MaterialTheme.colorScheme.primary, Modifier.padding(horizontal = Space.screen))
        }
        for ((member, medicines) in list) {
            if (medicines.isEmpty() && member.relation == Member.SELF && member.name.isBlank()) continue
            memberSection(member, medicines, { person = Person.Known(member, medicines.isEmpty() && member.relation != Member.SELF) }, vm::delete, { onResult(it.route()) }) { chosen = it }
        }
    }
    PersonSheet(person, { person = null }, vm)
    val item = rememberLast(chosen)
    AppSheet(chosen != null, { chosen = null }, item?.label.orEmpty()) {
        AppButton(stringResource(R.string.see_details), { chosen = null; item?.let { onResult(it.route()) } }, Modifier.fillMaxWidth())
        AppButton(stringResource(R.string.delete), { chosen = null; item?.let(vm::delete) }, Modifier.fillMaxWidth(), ButtonKind.DESTRUCTIVE, R.drawable.ic_delete)
    }
}

private fun LazyListScope.memberSection(
    member: Member, medicines: List<SavedMedicine>, onEdit: () -> Unit, onDelete: (SavedMedicine) -> Unit, onOpen: (SavedMedicine) -> Unit, onHold: (SavedMedicine) -> Unit,
) {
    item("member-${member.id}") {
        SectionTitle(words.memberName(member), Modifier.animateItem().padding(horizontal = Space.screen).padding(top = 12.dp)) {
            IconButton(R.drawable.ic_edit, stringResource(R.string.edit_person, words.memberName(member)), onEdit, size = 18.dp)
        }
    }
    itemsIndexed(medicines, key = { _, m -> "medicine-${m.id}" }) { i, medicine ->
        Column(Modifier.animateItem(placementSpec = Motion.default()).padding(horizontal = Space.screen).clip(rowShape(i, medicines.size))) {
            SwipeToDelete({ onDelete(medicine) }) { MedicineRow(medicine, { onDelete(medicine) }, { onOpen(medicine) }, { onHold(medicine) }) }
            if (i < medicines.lastIndex) RowDivider(68.dp)
        }
    }
}

@Composable
private fun MedicineRow(medicine: SavedMedicine, onDelete: () -> Unit, onOpen: () -> Unit, onHold: () -> Unit) {
    val haptics = LocalHaptics.current
    val delete = stringResource(R.string.delete)
    val expiry = if (medicine.exp.isBlank()) null else stringResource(R.string.expires_on, words.month(medicine.exp, full = false))
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
            .pressable(onLongClick = { haptics.longPress(); onHold() }, onClick = onOpen)
            .semantics { customActions = listOf(CustomAccessibilityAction(delete) { onDelete(); true }) }
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        if (medicine.photoPath != null) AsyncImage(medicine.photoPath, null, Modifier.size(40.dp).clip(AppShapes.field), contentScale = ContentScale.Crop)
        else IconDisc(R.drawable.ic_medication, MaterialTheme.colorScheme.primary, size = 40.dp)
        Column(Modifier.weight(1f)) {
            Text(medicine.label, style = MaterialTheme.typography.body)
            Text(
                listOfNotNull(stringResource(R.string.batch_is, medicine.batchRaw), expiry).joinToString("\n"),
                color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.footnote,
            )
        }
        StatusDot(medicine.state())
    }
}

/** Swipe left to delete. */
@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val reduced = LocalReducedMotion.current
    var width by remember { mutableFloatStateOf(1f) }
    val at = remember { Animatable(0f) }
    Box(Modifier.onSizeChanged { width = it.width.toFloat() }.background(MaterialTheme.colorScheme.failed)) {
        Box(Modifier.matchParentSize().padding(end = 24.dp), Alignment.CenterEnd) { AppIcon(R.drawable.ic_delete, null, tint = Color.White) }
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
        Modifier.padding(horizontal = Space.screen).clip(AppShapes.card).background(MaterialTheme.colorScheme.onSurface)
            .semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.deleted, name), Modifier.weight(1f, fill = false), MaterialTheme.colorScheme.surface, style = MaterialTheme.typography.subhead)
        Row(
            Modifier.heightIn(min = Space.touch).pressable(onClick = onUndo).padding(horizontal = 16.dp),
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            AppIcon(R.drawable.ic_undo, null, size = 18.dp, tint = MaterialTheme.colorScheme.surface)
            Text(stringResource(R.string.undo), color = MaterialTheme.colorScheme.surface, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun PersonSheet(person: Person?, onClose: () -> Unit, vm: CabinetViewModel) {
    val shown = rememberLast(person)
    val member = (shown as? Person.Known)?.member
    val current = member?.let { words.memberName(it) }.orEmpty()
    AppSheet(person != null, onClose, stringResource(if (member == null) R.string.add_person else R.string.edit_name)) {
        var name by remember(shown) { mutableStateOf(current) }
        val save = {
            if (name.isNotBlank()) {
                if (member == null) vm.add(name) else if (name != current) vm.rename(member, name)
                onClose()
            }
        }
        InputField(name, { name = it }, stringResource(R.string.field_name), hint = stringResource(R.string.hint_name), onDone = save)
        AppButton(stringResource(R.string.save), save, Modifier.fillMaxWidth(), enabled = name.isNotBlank())
        if ((shown as? Person.Known)?.canRemove == true) AppButton(
            stringResource(R.string.remove_person), { member?.let(vm::remove); onClose() }, Modifier.fillMaxWidth(), ButtonKind.DESTRUCTIVE, R.drawable.ic_delete,
        )
    }
}
