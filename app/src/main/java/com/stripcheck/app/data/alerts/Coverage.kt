package com.stripcheck.app.data.alerts

import com.stripcheck.app.data.db.AlertEntity
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Which months the app holds. Every "not listed" answer has to say this. */
data class Coverage(val central: List<Span>, val state: List<Span>, val rows: Int) {
    data class Span(val from: YearMonth, val to: YearMonth)

    /** For the assistant, in English. Example: "central laboratories Dec 2024 to Oct 2026; state laboratories ...". */
    fun describe(): String = when {
        central.isEmpty() && state.isEmpty() -> "no months yet"
        central == state -> spans(central)
        else -> listOf("central laboratories" to central, "state laboratories" to state)
            .filter { it.second.isNotEmpty() }.joinToString("; ") { "${it.first} ${spans(it.second)}" }
    }

    private fun spans(list: List<Span>) = list.joinToString(", ") {
        if (it.from == it.to) monthLabel(it.from, Locale.ENGLISH) else "${monthLabel(it.from, Locale.ENGLISH)} to ${monthLabel(it.to, Locale.ENGLISH)}"
    }

    companion object {
        fun of(alerts: List<AlertEntity>) = Coverage(
            central = spansOf(alerts.filter { it.kind == "central" }.map { it.month }),
            state = spansOf(alerts.filter { it.kind == "state" }.map { it.month }),
            rows = alerts.sumOf { it.rowCount },
        )

        /** Joins neighbouring months, so a missing month shows up as a gap. */
        internal fun spansOf(months: List<String>): List<Span> {
            val spans = mutableListOf<Span>()
            for (month in months.mapNotNull(::parseMonth).distinct().sorted()) {
                val last = spans.lastOrNull()
                if (last != null && last.to.plusMonths(1) == month) spans[spans.lastIndex] = last.copy(to = month)
                else spans += Span(month, month)
            }
            return spans
        }
    }
}

fun parseMonth(text: String): YearMonth? = runCatching { YearMonth.parse(text) }.getOrNull()

/** "Oct 2026", or "October 2026" when [full]. */
fun monthLabel(month: YearMonth, locale: Locale, full: Boolean = false): String =
    month.format(DateTimeFormatter.ofPattern(if (full) "LLLL yyyy" else "LLL yyyy", locale))
