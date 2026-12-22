package com.stripcheck.app.data.match

import java.time.YearMonth

/** Where the printed expiry month stands. A medicine may be used until the last day of that month. */
enum class Expiry {
    PASSED, THIS_MONTH, LATER;

    companion object {
        fun of(month: YearMonth, now: YearMonth): Expiry = when {
            month < now -> PASSED
            month == now -> THIS_MONTH
            else -> LATER
        }
    }
}
