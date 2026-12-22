@file:Suppress("DEPRECATION") // The text lives in view models as plain strings, which the older BasicTextField takes directly.

package com.stripcheck.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stripcheck.app.R
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.Palette
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.possible
import com.stripcheck.app.ui.theme.secondaryText

/** HOLLOW is a dent in a card, PILL the same with round ends, GLASS a piece of glass on its own. */
enum class FieldLook { HOLLOW, PILL, GLASS }

/** A labelled text field. [doubtful] outlines it and asks the user to compare it with the strip. */
@Composable
fun InputField(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    hint: String = "", lines: Int = 1, showLabel: Boolean = true, doubtful: Boolean = false, secret: Boolean = false, @DrawableRes icon: Int? = null,
    look: FieldLook = FieldLook.HOLLOW, style: TextStyle = MaterialTheme.typography.body.copy(fontWeight = FontWeight.Medium), note: String? = null,
    keyboard: KeyboardOptions = KeyboardOptions.Default, onDone: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val check = stringResource(R.string.check_against_strip)
    val softKeyboard = LocalSoftwareKeyboardController.current
    val surface = when (look) {
        FieldLook.HOLLOW -> Modifier.well(AppShapes.field)
        FieldLook.PILL -> Modifier.well(AppShapes.pill)
        FieldLook.GLASS -> Modifier.glass(AppShapes.pill)
    }
    Column(modifier.fillMaxWidth()) {
        if (showLabel) Text(label, Modifier.padding(start = 4.dp, bottom = 4.dp), colors.secondaryText, style = MaterialTheme.typography.footnote.copy(fontWeight = FontWeight.SemiBold))
        Row(
            Modifier.fillMaxWidth().then(surface).then(if (doubtful) Modifier.border(2.dp, colors.possible, AppShapes.field) else Modifier)
                .heightIn(min = if (look == FieldLook.HOLLOW) 50.dp else 54.dp).padding(start = if (look == FieldLook.HOLLOW) 16.dp else 18.dp),
            Arrangement.Start, Alignment.CenterVertically,
        ) {
            if (icon != null) {
                AppIcon(icon, null)
                Gap(12.dp)
            }
            BasicTextField(
                value, onChange,
                Modifier.weight(1f).padding(vertical = 10.dp).semantics {
                    contentDescription = label
                    if (doubtful) error(check)
                },
                textStyle = style.copy(color = colors.onSurface),
                singleLine = lines == 1, maxLines = lines, keyboardOptions = keyboard,
                keyboardActions = KeyboardActions(onAny = {
                    softKeyboard?.hide()
                    onDone?.invoke() ?: defaultKeyboardAction(keyboard.imeAction)
                }),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                cursorBrush = SolidColor(Palette.rust),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text(hint, color = Palette.hint, style = MaterialTheme.typography.body, maxLines = lines, overflow = TextOverflow.Ellipsis)
                        field()
                    }
                },
            )
            trailing()
            Gap(if (look == FieldLook.HOLLOW) 12.dp else 5.dp)
        }
        val below = if (doubtful) check else note
        if (below != null) Text(below, Modifier.padding(start = 4.dp, top = 5.dp), colors.secondaryText, style = MaterialTheme.typography.footnote)
    }
}
