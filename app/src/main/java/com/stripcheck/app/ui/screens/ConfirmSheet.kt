package com.stripcheck.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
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
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.AppCard
import com.stripcheck.app.ui.components.AppSheet
import com.stripcheck.app.ui.components.InputField
import com.stripcheck.app.ui.components.rememberLast
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.subhead

/** Shows what was read, for the user to correct. Nothing is searched before "Check batch". */
@Composable
fun ConfirmSheet(reading: PhotoReading?, onClose: () -> Unit, onCheck: (List<StripFields>) -> Unit) {
    val shown = rememberLast(reading)
    AppSheet(reading != null, onClose, stringResource(if (shown?.items?.all { it.isEmpty } == true) R.string.type_details else R.string.confirm_details)) {
        val items = remember(shown) { shown?.items.orEmpty().map { it.forEditing() }.toMutableStateList() }
        val usable = items.filter { BatchNormalizer.norm(it.batch).length >= MIN_BATCH }
        val nothingRead = items.all { it.batch.isBlank() } && items.any { it.raw.isNotBlank() }
        Text(
            stringResource(
                when {
                    nothingRead -> R.string.no_batch_read
                    items.size > 1 -> R.string.confirm_many
                    items.any { it.isEmpty } -> R.string.type_details_hint
                    else -> R.string.confirm_hint
                },
            ),
            color = MaterialTheme.colorScheme.secondaryText, style = MaterialTheme.typography.subhead,
        )
        if (shown?.photo != null) AsyncImage(
            shown.photo, stringResource(R.string.strip_photo),
            Modifier.fillMaxWidth().height(140.dp).clip(AppShapes.card), contentScale = ContentScale.Crop,
        )
        val check = { if (usable.isNotEmpty()) onCheck(usable.map { it.edited() }) }
        items.forEachIndexed { index, item ->
            val change = { new: StripFields -> items[index] = new }
            if (items.size == 1) Fields(item, change, check) else AppCard {
                Text("${index + 1}. " + item.brand.ifBlank { item.generic }.ifBlank { stringResource(R.string.medicine) }, style = MaterialTheme.typography.headline)
                BatchField(item, change, check)
            }
        }
        AppButton(
            stringResource(if (items.size > 1) R.string.check_batches else R.string.check_batch), check,
            Modifier.fillMaxWidth(), enabled = usable.isNotEmpty(), icon = R.drawable.ic_search,
        )
    }
}

private const val MIN_BATCH = 2

private class Entry(val field: Field, val label: Int, val hint: Int, val value: String, val set: StripFields.(String) -> StripFields)

@Composable
private fun Fields(item: StripFields, change: (StripFields) -> Unit, onDone: () -> Unit) {
    val entries = listOf(
        Entry(Field.BRAND, R.string.field_brand, R.string.hint_brand, item.brand) { copy(brand = it) },
        Entry(Field.GENERIC, R.string.field_generic, R.string.hint_generic, item.generic) { copy(generic = it) },
        Entry(Field.STRENGTH, R.string.field_strength, R.string.hint_strength, item.strength) { copy(strength = it) },
        Entry(Field.MAKER, R.string.field_maker, R.string.hint_maker, item.maker) { copy(maker = it) },
        Entry(Field.EXP, R.string.field_exp, R.string.hint_exp, item.exp) { copy(exp = it) },
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BatchField(item, change, onDone)
        for (entry in entries) InputField(
            entry.value, { change(entry.set(item, it).copy(doubtful = item.doubtful - entry.field)) },
            stringResource(entry.label), hint = stringResource(entry.hint), doubtful = entry.field in item.doubtful,
            keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        )
    }
}

@Composable
private fun BatchField(item: StripFields, change: (StripFields) -> Unit, onDone: () -> Unit) = InputField(
    item.batch, { change(item.copy(batch = it, doubtful = item.doubtful - Field.BATCH)) },
    stringResource(R.string.field_batch), hint = stringResource(R.string.hint_batch), doubtful = Field.BATCH in item.doubtful,
    keyboard = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Search), onDone = onDone,
)

/** "2028-05" is stored; people read and type 05/2028, as printed on strips. */
private fun StripFields.forEditing() = copy(exp = exp.split("-").takeIf { it.size == 2 }?.let { "${it[1]}/${it[0]}" } ?: exp)

private fun StripFields.edited() = copy(exp = StripDate.parse(exp) ?: "")
