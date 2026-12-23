package com.stripcheck.app.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.CheckResult
import com.stripcheck.app.data.alerts.Coverage
import com.stripcheck.app.data.alerts.medicineName
import com.stripcheck.app.data.alerts.monthLabel
import com.stripcheck.app.data.alerts.parseMonth
import com.stripcheck.app.data.db.AlertHit
import com.stripcheck.app.data.db.Member
import com.stripcheck.app.data.match.BatchCompare
import com.stripcheck.app.data.match.FailureReason
import com.stripcheck.app.data.match.MatchKind
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.ui.components.Tint
import com.stripcheck.app.ui.theme.failed
import com.stripcheck.app.ui.theme.notListed
import com.stripcheck.app.ui.theme.possible
import java.util.Locale

val Context.language: Locale get() = resources.configuration.locales[0]
val Context.isHindi get() = language.language == "hi"

@StringRes
fun stateTitle(state: ResultState) = when (state) {
    ResultState.FAILED -> R.string.state_failed
    ResultState.SPURIOUS -> R.string.state_spurious
    ResultState.POSSIBLE -> R.string.state_possible
    ResultState.NOT_LISTED -> R.string.state_not_listed
}

@StringRes
fun stateShort(state: ResultState) = when (state) {
    ResultState.FAILED -> R.string.badge_failed
    ResultState.SPURIOUS -> R.string.badge_spurious
    ResultState.POSSIBLE -> R.string.badge_possible
    ResultState.NOT_LISTED -> R.string.badge_not_listed
}

fun stateIcon(state: ResultState) = when (state) {
    ResultState.FAILED, ResultState.SPURIOUS -> R.drawable.ln_failed
    ResultState.POSSIBLE -> R.drawable.ln_possible
    ResultState.NOT_LISTED -> R.drawable.ln_info
}

@Composable
@ReadOnlyComposable
fun stateColor(state: ResultState): Color = when (state) {
    ResultState.FAILED, ResultState.SPURIOUS -> MaterialTheme.colorScheme.failed
    ResultState.POSSIBLE -> MaterialTheme.colorScheme.possible
    ResultState.NOT_LISTED -> MaterialTheme.colorScheme.notListed
}

@StringRes
fun kindName(kind: String) = when (kind) {
    "state" -> R.string.kind_state
    "spurious" -> R.string.kind_spurious
    else -> R.string.kind_central
}

fun stateTint(state: ResultState) = when (state) {
    ResultState.FAILED, ResultState.SPURIOUS -> Tint.FAILED
    ResultState.POSSIBLE -> Tint.POSSIBLE
    ResultState.NOT_LISTED -> Tint.NOT_LISTED
}

/** What the result page says in large letters. For a possible match it names what to compare. */
@StringRes
fun verdict(check: CheckResult): Int {
    val hit = check.top
    return when {
        check.state != ResultState.POSSIBLE || hit == null -> stateTitle(check.state)
        hit.kind == MatchKind.EXACT -> with(check.query) {
            if (product.isBlank() && brand.isBlank() && maker.isBlank()) R.string.state_possible_short else R.string.state_possible_name
        }
        BatchCompare.onlySwap(check.query.batch, hit.hit.row.batchRaw) != null -> R.string.state_possible_one
        else -> R.string.state_possible
    }
}

/** "Letter O", "Zero", "Digit 5". */
fun Context.characterName(c: Char): String = when {
    c == '0' -> getString(R.string.char_zero)
    c == '1' -> getString(R.string.char_one)
    c.isDigit() -> getString(R.string.char_digit, c.toString())
    else -> getString(R.string.char_letter, c.uppercase())
}

/** "October 2026", or the text itself when it is not a month. */
fun Context.month(text: String, full: Boolean = true) = parseMonth(text)?.let { monthLabel(it, language, full) } ?: text

/** "October 2026, state laboratories". */
fun Context.listName(hit: AlertHit) = getString(R.string.month_and_kind, month(hit.month), getString(kindName(hit.kind)))

/** "State laboratories’ list, October 2026". */
fun Context.listTitle(month: String, kind: String): String = getString(
    when (kind) {
        "state" -> R.string.list_title_state
        "spurious" -> R.string.list_title_spurious
        else -> R.string.list_title_central
    },
    month(month),
)

/** "October 2026 state list". */
fun Context.listShort(month: String, kind: String): String = getString(
    when (kind) {
        "state" -> R.string.list_short_state
        "spurious" -> R.string.list_short_spurious
        else -> R.string.list_short_central
    },
    month(month),
)

/** Which months the app holds. Goes with every "not listed" answer. */
fun Context.coverageText(coverage: Coverage): String {
    fun spans(list: List<Coverage.Span>) = list.joinToString(", ") {
        val from = monthLabel(it.from, language)
        if (it.from == it.to) from else getString(R.string.month_range, from, monthLabel(it.to, language))
    }
    return listOf(R.string.coverage_central to coverage.central, R.string.coverage_state to coverage.state)
        .filter { it.second.isNotEmpty() }.joinToString("\n") { getString(it.first, spans(it.second)) }
}

@StringRes
private fun reasonText(reason: FailureReason) = when (reason) {
    FailureReason.PURPORTED_SPURIOUS -> R.string.reason_purported_spurious
    FailureReason.SPURIOUS -> R.string.reason_spurious
    FailureReason.STERILITY -> R.string.reason_sterility
    FailureReason.ENDOTOXIN -> R.string.reason_endotoxin
    FailureReason.PARTICLES -> R.string.reason_particles
    FailureReason.IDENTIFICATION -> R.string.reason_identification
    FailureReason.ASSAY -> R.string.reason_assay
    FailureReason.DISSOLUTION -> R.string.reason_dissolution
    FailureReason.DISINTEGRATION -> R.string.reason_disintegration
    FailureReason.IMPURITIES -> R.string.reason_impurities
    FailureReason.UNIFORMITY -> R.string.reason_uniformity
    FailureReason.ACIDITY -> R.string.reason_acidity
    FailureReason.MICROBIAL -> R.string.reason_microbial
    FailureReason.APPEARANCE -> R.string.reason_appearance
    FailureReason.MISLABELLED -> R.string.reason_mislabelled
}

/** The failed tests in plain words. */
fun Context.reasons(hit: AlertHit): List<String> {
    val found = FailureReason.of(hit.row.result).toMutableList()
    if (hit.row.isSpurious && FailureReason.PURPORTED_SPURIOUS !in found && FailureReason.SPURIOUS !in found) found.add(0, FailureReason.SPURIOUS)
    return found.map { getString(reasonText(it)) }.ifEmpty { listOf(getString(R.string.reason_unknown)) }
}

/** The family member's name, or the relation in the app's language ("Mom", "Dad", "Me"). */
fun relationName(words: Context, relation: String, name: String): String = name.ifBlank {
    words.getString(
        when (relation) {
            Member.SELF -> R.string.relation_self
            Member.MOTHER -> R.string.relation_mother
            Member.FATHER -> R.string.relation_father
            else -> R.string.relation_other
        },
    )
}

fun Context.memberName(member: Member) = relationName(this, member.relation, member.name)

/** The whole result as sentences, for "Read aloud". */
fun Context.spokenResult(check: CheckResult): String {
    val hit = check.top?.hit
    val lines = mutableListOf(getString(verdict(check)))
    if (hit == null) {
        lines += getString(R.string.not_listed_explained)
        lines += coverageText(check.coverage)
    } else {
        lines += getString(R.string.spoken_medicine, hit.medicineName, hit.row.batchRaw)
        if (check.state == ResultState.POSSIBLE) lines += getString(R.string.possible_explained)
        lines += reasons(hit)
        lines += getString(R.string.spoken_source, listName(hit))
        lines += getString(R.string.keep_taking)
        lines += getString(R.string.step_show)
    }
    return lines.joinToString(". ") { it.trimEnd('.', '।') } + "."
}

/** The result as a message, for sharing. */
fun Context.sharedResult(check: CheckResult): String {
    val hit = check.top?.hit ?: return listOf(
        "StripCheck", getString(stateTitle(check.state)), getString(R.string.batch_is, check.query.batch), "",
        getString(R.string.not_listed_explained), coverageText(check.coverage),
    ).joinToString("\n")
    return listOf(
        "StripCheck", getString(verdict(check)), "",
        hit.medicineName, getString(R.string.batch_is, hit.row.batchRaw), hit.row.maker,
        *reasons(hit).toTypedArray(), getString(R.string.lab_words, hit.row.result), "",
        listTitle(hit.month, hit.kind), hit.sourceUrl, "", getString(R.string.keep_taking),
    ).joinToString("\n")
}

val words: Context
    @Composable @ReadOnlyComposable
    get() = LocalContext.current
