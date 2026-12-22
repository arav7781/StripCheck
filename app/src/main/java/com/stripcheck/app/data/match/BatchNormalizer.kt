package com.stripcheck.app.data.match

import java.util.Locale

/** Batch keys. Must stay identical to tools/alert_pipeline/normalizer.py; both run shared/normalizer_cases.json. */
object BatchNormalizer {
    private const val REMOVE =
        " \t\r\n\u00a0\u2007\u202f\u200b\ufeff-\u2010\u2011\u2012\u2013\u2014\u2015\u2212/._#"

    /** Upper case, without spaces, dashes, slashes, dots, underscores and hashes: "CT/25/663" is "CT25663". */
    fun norm(raw: String): String = raw.uppercase(Locale.ROOT).filterNot { it in REMOVE }

    /** [norm] with characters that look alike in print folded together, so "0T252343" equals "OT252343". */
    fun skeleton(raw: String): String = buildString {
        for (c in norm(raw)) append(
            when (c) {
                'O', 'Q', 'D' -> '0'
                'I', 'L' -> '1'
                'Z' -> '2'
                'S' -> '5'
                'B' -> '8'
                'G' -> '6'
                else -> c
            },
        )
    }
}
