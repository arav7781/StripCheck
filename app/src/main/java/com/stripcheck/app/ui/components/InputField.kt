@file:Suppress("DEPRECATION") // The text lives in view models as plain strings, which the older BasicTextField takes directly.

package com.stripcheck.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stripcheck.app.R
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.possible
import com.stripcheck.app.ui.theme.raised
import com.stripcheck.app.ui.theme.secondaryText
import com.stripcheck.app.ui.theme.separator

/** A labelled text field. [doubtful] outlines it in orange and asks the user to compare it with the strip. */
@Composable
fun InputField(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    hint: String = "", showLabel: Boolean = true, doubtful: Boolean = false, secret: Boolean = false, @DrawableRes icon: Int? = null,
    keyboard: KeyboardOptions = KeyboardOptions.Default, onDone: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val check = stringResource(R.string.check_against_strip)
    Column(modifier.fillMaxWidth()) {
        if (showLabel) Text(label, Modifier.padding(start = 4.dp, bottom = 4.dp), colors.secondaryText, style = MaterialTheme.typography.footnote)
        Row(
            Modifier.fillMaxWidth().clip(AppShapes.field).background(colors.raised)
                .border(if (doubtful) 1.5.dp else 0.5.dp, if (doubtful) colors.possible else colors.separator, AppShapes.field)
                .heightIn(min = 48.dp).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                AppIcon(icon, null, size = 20.dp, tint = colors.secondaryText)
                Gap(8.dp)
            }
            BasicTextField(
                value, onChange,
                Modifier.weight(1f).padding(vertical = 10.dp).semantics {
                    contentDescription = label
                    if (doubtful) error(check)
                },
                textStyle = MaterialTheme.typography.body.copy(color = colors.onSurface),
                singleLine = true, keyboardOptions = keyboard,
                keyboardActions = KeyboardActions(onAny = { onDone?.invoke() ?: defaultKeyboardAction(keyboard.imeAction) }),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                cursorBrush = SolidColor(colors.primary),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text(hint, color = colors.secondaryText, style = MaterialTheme.typography.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        field()
                    }
                },
            )
            trailing()
            Gap(if (value.isEmpty()) 12.dp else 4.dp)
        }
        if (doubtful) Text(check, Modifier.padding(start = 4.dp, top = 4.dp), Color.Unspecified, style = MaterialTheme.typography.footnote)
    }
}
