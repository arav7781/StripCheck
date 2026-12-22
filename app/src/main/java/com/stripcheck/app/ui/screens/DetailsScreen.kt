package com.stripcheck.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.stripcheck.app.R
import com.stripcheck.app.data.match.BatchNormalizer
import com.stripcheck.app.ml.PhotoReading
import com.stripcheck.app.ml.StripDate
import com.stripcheck.app.ml.StripFields
import com.stripcheck.app.ml.StripFields.Field
import com.stripcheck.app.nav.product
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.Backdrop
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.InputField
import com.stripcheck.app.ui.components.Page
import com.stripcheck.app.ui.components.StripPrint
import com.stripcheck.app.ui.components.glass
import com.stripcheck.app.ui.components.rememberLast
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.batchStyle
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.largeTitle
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.subhead

/** Slides over the camera or the chat with what was read, for the user to correct. Nothing is searched before the button is pressed. */
@Composable
fun DetailsOverlay(reading: PhotoReading?, onClose: () -> Unit, onCheck: (List<StripFields>) -> Unit) {
    val reduced = LocalReducedMotion.current
    val shown = rememberLast(reading)
    val focus = LocalFocusManager.current
    BackHandler(reading != null, onClose)
    LaunchedEffect(reading == null) { if (reading == null) focus.clearFocus() }
    AnimatedVisibility(reading != null, enter = Motion.pushIn(reduced), exit = Motion.popOut(reduced)) {
        if (shown != null) DetailsPage(shown, onClose, onCheck)
    }
}

@Composable
private fun DetailsPage(shown: PhotoReading, onClose: () -> Unit, onCheck: (List<StripFields>) -> Unit) {
    val items = remember(shown) { shown.items.map { it.forEditing() }.toMutableStateList() }
    val typing = remember(shown) { shown.items.all { it.isEmpty && it.raw.isBlank() } }
    val usable = items.filter { BatchNormalizer.norm(it.batch).length >= MIN_BATCH }
    val nothingRead = items.all { it.batch.isBlank() } && !typing
    val check = { if (usable.isNotEmpty()) onCheck(usable.map { it.edited() }) }
    Page(
        Backdrop.DETAILS, stringResource(R.string.check_details), onBack = onClose, largeTitle = false,
        foot = {
            AppButton(
                stringResource(if (items.size > 1) R.string.check_batches else if (typing) R.string.check_batch else R.string.yes_check_batch), check,
                Modifier.fillMaxWidth(), enabled = usable.isNotEmpty(),
            )
            if (!typing) AppButton(stringResource(R.string.scan_again), onClose, Modifier.fillMaxWidth(), ButtonKind.GLASS)
        },
    ) {
        item("title") {
            Column(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(if (typing) R.string.type_details else if (items.size > 1) R.string.confirm_many_title else R.string.confirm_title),
                    Modifier.semantics { heading() }, style = MaterialTheme.typography.largeTitle,
                )
                val hint = when {
                    nothingRead -> R.string.no_batch_read
                    items.size > 1 -> R.string.confirm_many
                    typing -> R.string.type_details_hint
                    else -> null
                }
                if (hint != null) Text(stringResource(hint), color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead)
            }
        }
        if (shown.photo != null) item("photo") {
            AsyncImage(shown.photo, stringResource(R.string.strip_photo), Modifier.fillMaxWidth().height(140.dp).clip(AppShapes.card), contentScale = ContentScale.Crop)
        } else if (items.size == 1) item("print") { StripPrint(items[0].batch, items[0].exp) }
        items.forEachIndexed { index, item ->
            item("fields-$index") {
                val change = { new: StripFields -> items[index] = new }
                Column(Modifier.fillMaxWidth().glass(AppShapes.panel).padding(horizontal = 16.dp, vertical = 18.dp), Arrangement.spacedBy(12.dp)) {
                    if (items.size > 1) Text("${index + 1}. " + item.brand.ifBlank { item.generic }.ifBlank { stringResource(R.string.medicine) }, style = MaterialTheme.typography.headline)
                    BatchField(item, change, check)
                    if (items.size == 1) OtherFields(item, change)
                }
            }
        }
    }
}

private const val MIN_BATCH = 2

@Composable
private fun BatchField(item: StripFields, change: (StripFields) -> Unit, onDone: () -> Unit) = InputField(
    item.batch, { change(item.copy(batch = it, doubtful = item.doubtful - Field.BATCH)) },
    stringResource(R.string.field_batch), hint = stringResource(R.string.hint_batch), doubtful = Field.BATCH in item.doubtful,
    style = batchStyle(23), note = if (item.batch.any { it in "Oo0" }) stringResource(R.string.o_and_zero) else null,
    keyboard = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Search), onDone = onDone,
)

private class Entry(val fields: Set<Field>, val label: Int, val hint: Int, val value: String, val set: StripFields.(String) -> StripFields)

@Composable
private fun OtherFields(item: StripFields, change: (StripFields) -> Unit) {
    val entries = listOf(
        Entry(setOf(Field.GENERIC, Field.STRENGTH), R.string.field_generic, R.string.hint_generic, item.generic) { copy(generic = it) },
        Entry(setOf(Field.BRAND), R.string.field_brand, R.string.hint_optional, item.brand) { copy(brand = it) },
        Entry(setOf(Field.MAKER), R.string.field_maker, R.string.hint_optional, item.maker) { copy(maker = it) },
        Entry(setOf(Field.EXP), R.string.field_exp, R.string.hint_exp, item.exp) { copy(exp = it) },
    )
    for (entry in entries) InputField(
        entry.value, { change(entry.set(item, it).copy(doubtful = item.doubtful - entry.fields)) },
        stringResource(entry.label), hint = stringResource(entry.hint), doubtful = entry.fields.any { it in item.doubtful },
        keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    )
}

/** Medicine and strength share a field. "2028-05" is stored; people read and type 05/2028, as printed on strips. */
private fun StripFields.forEditing() = copy(
    generic = product.ifBlank { generic }, strength = "",
    exp = exp.split("-").takeIf { it.size == 2 }?.let { "${it[1]}/${it[0]}" } ?: exp,
)

private fun StripFields.edited() = copy(exp = StripDate.parse(exp) ?: "")
