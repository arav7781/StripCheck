package com.stripcheck.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.stripcheck.app.data.alerts.Warning
import com.stripcheck.app.data.alerts.monthLabel
import com.stripcheck.app.data.alerts.parseMonth
import com.stripcheck.app.data.db.Member
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.ui.relationName

/** Posts "Mom's I-Sartan 40 batch is in CDSCO's October 2026 state alert". */
class Notifier(private val app: Context) {
    fun createChannel() {
        val words = ContextCompat.getContextForLanguage(app)
        val channel = NotificationChannel(CHANNEL, words.getString(R.string.channel_name), NotificationManager.IMPORTANCE_HIGH)
        channel.description = words.getString(R.string.channel_description)
        app.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun allowed() = NotificationManagerCompat.from(app).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun warn(warning: Warning) {
        if (!allowed()) return
        createChannel()
        val words = ContextCompat.getContextForLanguage(app)
        val text = warningText(words, warning)
        val link = Intent(Intent.ACTION_VIEW, resultLink(warning.medicine.batchRaw, warning.medicine.id), app, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open = PendingIntent.getActivity(
            app, warning.medicine.id.toInt(), link, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.notification)
            .setColor(app.getColor(R.color.crimson))
            .setContentTitle(words.getString(R.string.warning_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + "\n" + words.getString(R.string.keep_taking)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(open)
            .addAction(0, words.getString(R.string.see_result), open)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission") // checked in allowed()
        NotificationManagerCompat.from(app).notify("warning", warning.medicine.id.toInt(), notification)
    }

    companion object {
        const val CHANNEL = "batch_warnings"

        fun resultLink(batch: String, savedId: Long): Uri =
            Uri.parse("stripcheck://result/${Uri.encode(batch)}?saved=$savedId")

        /** The same sentence for the notification and the card on Home. */
        fun warningText(words: Context, warning: Warning): String = warningText(
            words, warning.member?.relation, warning.member?.name.orEmpty(), warning.medicine.label,
            warning.state, warning.alert.month, warning.alert.kind,
        )

        fun warningText(
            words: Context, relation: String?, name: String, medicine: String, state: ResultState, month: String, kind: String,
        ): String {
            val locale = words.resources.configuration.locales[0]
            val monthName = parseMonth(month)?.let { monthLabel(it, locale, full = true) } ?: month
            val list = words.getString(
                when (kind) {
                    "state" -> R.string.list_state
                    "spurious" -> R.string.list_spurious
                    else -> R.string.list_central
                },
                monthName,
            )
            val sure = state == ResultState.FAILED || state == ResultState.SPURIOUS
            return if (relation == null || relation == Member.SELF) {
                words.getString(if (sure) R.string.warning_yours else R.string.warning_yours_maybe, medicine, list)
            } else {
                words.getString(if (sure) R.string.warning_other else R.string.warning_other_maybe, relationName(words, relation, name), medicine, list)
            }
        }
    }
}
