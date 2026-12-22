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
