package com.stripcheck.app.data.match

/** Kinds of failure, found in the laboratory's wording so the app can explain them in plain words. */
enum class FailureReason(private val pattern: String) {
    PURPORTED_SPURIOUS("purported"),
    SPURIOUS("spurious"),
    STERILITY("steril"),
    ENDOTOXIN("endotoxin|pyrogen"),
    PARTICLES("particulate|foreign matter|visible particle|clarity"),
    IDENTIFICATION("identif|identity|nil drug"),
    ASSAY("assay|content of|contents of|stated amount|label(l)?ed (amount|claim)|potency|less than the|%"),
    DISSOLUTION("dissolut"),
    DISINTEGRATION("disintegrat"),
    IMPURITIES("related substance|impurit|degradation|free salicylic|diethylene|ethylene glycol"),
    UNIFORMITY("uniformity|weight variation|average weight|net content|extractable volume|fill volume"),
    ACIDITY("\\bph\\b|acidity|alkalinity"),
    MICROBIAL("microbial|bacterial count|e\\. ?coli|fungal|yeast"),
    APPEARANCE("description|appearance|spots|colou?r|mottled|leak"),
    MISLABELLED("misbrand|label");

    private val regex = Regex(pattern, RegexOption.IGNORE_CASE)

    companion object {
        /** At most three, most serious first. Empty when the wording is not recognised. */
        fun of(result: String): List<FailureReason> {
            val found = entries.filter { it.regex.containsMatchIn(result) }
            return (if (PURPORTED_SPURIOUS in found) found - SPURIOUS else found).take(3)
        }
    }
}

private val LeadIn = Regex("""^.*?(?:\brespects? (?:to|of)\b|\bregards? to\b|\bw\.? ?r\.? ?to?\b\.?|\bfails? (?:in |on )?(?=the tests?\b))\s*(?:the\b\s*)?""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val TestFor = Regex("""^(?:the\s+)?tests?\s+(?:for|of|in)?\s*(?:the\s+)?""", RegexOption.IGNORE_CASE)

/** The laboratory's words without the sentence around them: "Dissolution" for "does not conform to I.P. with respect to the test for Dissolution." */
fun testNames(result: String): String {
    val names = result.trim().replaceFirst(LeadIn, "").replaceFirst(TestFor, "").trim(' ', '.', ':', ',', '-', '"', '\'')
    if (names.length < 2) return result.trim()
    return if (names.startsWith("pH")) names else names.replaceFirstChar { it.uppercase() }
}
