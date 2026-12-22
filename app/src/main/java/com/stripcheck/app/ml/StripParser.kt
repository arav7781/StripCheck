package com.stripcheck.app.ml

import com.stripcheck.app.ml.StripFields.Field

/** Pulls batch, dates, name and maker out of the text the camera read. */
object StripParser {
    private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    private const val MONTHS = "JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC"
    private const val DATE = "(?:(?:\\d{1,2}[/.\\-])?\\d{1,2}\\s?[/.\\-]\\s?(?:20\\d{2}|\\d{2})|(?:$MONTHS)[A-Z]*[\\s.,/\\-']*(?:20\\d{2}|\\d{2}))(?!\\d)"

    private val BATCH = rx("(?:\\bB\\.?\\s?No\\b\\.?|\\bBatch(?:\\s?(?:No|Number)\\b\\.?)?|\\bLot(?:\\s?No\\b\\.?)?|बैच(?:\\s?(?:नं|संख्या)\\.?)?)\\s*[:.\\-]*\\s*([A-Z0-9][A-Z0-9\\-/]{2,19})")
    private val BATCH_LABEL = rx("\\bB\\.?\\s?No\\b|\\bBatch\\b|\\bLot\\s?No\\b|बैच")
    private val TOKEN = Regex("[A-Z0-9][A-Z0-9\\-/]{3,19}")
    private val MFG = rx("\\b(?:Mfg|Mfd|Manufactured|Mfg\\.?\\s?Date|Date of Mfg)\\b\\.?\\s*(?:Date|Dt|On)?\\.?\\s*[:.\\-]*\\s*($DATE)")
    private val EXP = rx("(?:\\bExp(?:iry)?\\b\\.?\\s*(?:Date|Dt)?|\\bUse\\s+(?:before|by)|\\bBest\\s+before)\\.?\\s*[:.\\-]*\\s*($DATE)")
    private val ANY_DATE = rx("(?<![A-Z0-9/\\-])$DATE")
    private val STRENGTH = rx("\\b\\d+(?:\\.\\d+)?\\s?(?:mg|mcg|ml|gm|g|IU|%\\s?w/[vw])\\b(?:\\s?/\\s?\\d*\\s?ml)?")
    private val FORM = rx("\\b(tablets?|capsules?|injection|syrup|suspension|ointment|cream|gel|drops|oral solution|inhaler)\\b")
    private val MAKER = rx("\\b(?:Mfd|Mfg|Manufactured|Marketed|Mktd)\\.?\\s*(?:in India\\s*)?(?:by|&\\s*marketed by)\\s*[:.\\-]*\\s*(.*)")
    private val COMPANY = rx("\\b(pvt|ltd|limited|pharma\\w*|laborator\\w+|labs|healthcare|remedies|biotech|lifesciences?)\\b")
    private val LABELLED = rx("\\b(batch|b\\.? ?no|lot|mfg|mfd|exp|expiry|mrp|m\\.r\\.p|price|rs|inclusive|taxes|lic|dosage|store|keep|warning|schedule|caution|physician|children|composition|contains|each)\\b")

    fun parse(text: String): StripFields {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val exp = EXP.find(text)?.groupValues?.get(1)
        val mfg = MFG.find(text)?.groupValues?.get(1)
        // Labels are often printed in one block and their values in another. The later date is then the expiry.
        val dates = ANY_DATE.findAll(text).mapNotNull { StripDate.parse(it.value) }.distinct().sorted().toList()

        val generic = lines.firstOrNull { FORM.containsMatchIn(it) && !LABELLED.containsMatchIn(it) }.orEmpty()
        val makerAt = lines.indexOfFirst { MAKER.containsMatchIn(it) }
        val maker = when {
            makerAt < 0 -> lines.firstOrNull { COMPANY.containsMatchIn(it) }.orEmpty()
            else -> MAKER.find(lines[makerAt])!!.groupValues[1].ifBlank { lines.getOrElse(makerAt + 1) { "" } }
        }
        val brand = lines.firstOrNull { line ->
            line != generic && line.count(Char::isLetter) >= 4 && line.length <= 30 &&
                !LABELLED.containsMatchIn(line) && !COMPANY.containsMatchIn(line) && !FORM.containsMatchIn(line)
        }.orEmpty()

        return StripFields(
            brand = brand,
            generic = generic,
            strength = STRENGTH.find(generic)?.value ?: STRENGTH.find(text)?.value.orEmpty(),
            maker = maker.substringBefore(',').trim(' ', '.', ':', '-').take(60),
            batch = batch(text, lines),
            mfg = StripDate.parse(mfg.orEmpty()) ?: dates.firstOrNull()?.takeIf { dates.size > 1 }.orEmpty(),
            exp = StripDate.parse(exp.orEmpty()) ?: dates.lastOrNull()?.takeIf { dates.size > 1 }.orEmpty(),
            // Reading alone cannot tell a brand from other print, so the user always checks it.
            doubtful = buildSet {
                if (brand.isNotEmpty()) add(Field.BRAND)
                if (exp == null) add(Field.EXP)
            },
            raw = text,
        )
    }

    private fun batch(text: String, lines: List<String>): String {
        BATCH.findAll(text).map { it.groupValues[1] }.firstOrNull(::looksLikeBatch)?.let { return it.trim('-', '/') }
        val label = lines.indexOfFirst { BATCH_LABEL.containsMatchIn(it) }
        if (label < 0) return ""
        return lines.drop(label + 1)
            .filterNot { STRENGTH.containsMatchIn(it) || it.contains("Rs", ignoreCase = true) || it.contains('₹') }
            .flatMap { TOKEN.findAll(it.uppercase()).map(MatchResult::value) }
            .firstOrNull(::looksLikeBatch).orEmpty()
    }

    private fun looksLikeBatch(token: String): Boolean =
        token.any(Char::isDigit) && !ANY_DATE.matches(token) && !STRENGTH.matches(token)
}

/** Dates as printed on strips, turned into YYYY-MM. */
object StripDate {
    private val NAMES = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val ISO = Regex("(20\\d{2})-(\\d{2})(?:-\\d{2})?")
    private val WORDS = Regex("([A-Za-z]{3})[A-Za-z]*[\\s.,/\\-']*(20\\d{2}|\\d{2})")
    private val NUMBERS = Regex("(?:\\d{1,2}\\s?[/.\\-]\\s?)?(\\d{1,2})\\s?[/.\\-]\\s?(20\\d{2}|\\d{2})")

    fun parse(text: String): String? {
        val t = text.trim()
        ISO.matchEntire(t)?.let { return format(it.groupValues[2].toInt(), it.groupValues[1]) }
        WORDS.matchEntire(t)?.let { m ->
            return format(NAMES.indexOf(m.groupValues[1].lowercase()) + 1, m.groupValues[2])
        }
        return NUMBERS.matchEntire(t)?.let { format(it.groupValues[1].toInt(), it.groupValues[2]) }
    }

    /** GS1 dates are YYMMDD. */
    fun parseGs1(text: String): String? = text.takeIf { it.length == 6 && it.all(Char::isDigit) }
        ?.let { format(it.substring(2, 4).toInt(), it.substring(0, 2)) }

    private fun format(month: Int, year: String): String? =
        if (month in 1..12) "%s-%02d".format(java.util.Locale.ROOT, if (year.length == 2) "20$year" else year, month) else null
}
