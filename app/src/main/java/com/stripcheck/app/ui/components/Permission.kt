package com.stripcheck.app.ui.components

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.stripcheck.app.R
import com.stripcheck.app.ui.theme.body

class PermissionAsk(val granted: Boolean, val ask: (then: () -> Unit) -> Unit)

/** Asks for [permission] when it is first needed, after a sheet that says why in one line. */
@Composable
fun rememberPermission(permission: String, @StringRes title: Int, @StringRes reason: Int, @DrawableRes icon: Int): PermissionAsk {
    val context = LocalContext.current
    val activity = LocalActivity.current
    fun check() = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(check()) }
    var explain by rememberSaveable { mutableStateOf(false) }
    var blocked by rememberSaveable { mutableStateOf(false) }
    var next by remember { mutableStateOf<(() -> Unit)?>(null) }
    LifecycleResumeEffect(permission) {
        granted = check()
        onPauseOrDispose { }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        explain = false
        // Android stops showing its question after two refusals. Then only the phone's settings can change it.
        blocked = !allowed && activity?.shouldShowRequestPermissionRationale(permission) == false
        if (allowed) next?.invoke()
        next = null
    }
    AppSheet(explain, { explain = false }, stringResource(title)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            IconDisc(icon, MaterialTheme.colorScheme.primary, tint = MaterialTheme.colorScheme.onPrimary)
            Text(stringResource(reason), Modifier.weight(1f), style = MaterialTheme.typography.body)
        }
        AppButton(
            stringResource(if (blocked) R.string.open_phone_settings else R.string.continue_),
            {
                if (blocked) {
                    explain = false
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                } else launcher.launch(permission)
            },
            Modifier.fillMaxWidth(),
        )
    }
    return PermissionAsk(granted) { then ->
        if (granted) then() else {
            next = then
            explain = true
        }
    }
}
