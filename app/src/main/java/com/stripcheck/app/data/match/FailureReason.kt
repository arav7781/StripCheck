package com.stripcheck.app.data.match

/** "Content", "Dissolution & Content", "Guaiphenesin content": how many lists write that the amount was wrong. Not the net content, or how much water is in it. */
private const val ContentAlone = "^\\W*contents?\\b|(?:&|and) contents?\\b|respect (?:to|of) (?:the )?contents?\\b|" +
    "(?<!net |water |moisture |alcohol |glycol |substance |uniformity of )\\bcontents?\\W*(?:\\(nil\\)\\W*)?\\z"

/** Kinds of failure, found in the laboratory's wording so the app can explain them in plain words. */
enum class FailureReason(private val pattern: String) {
    PURPORTED_SPURIOUS("purported"),
    SPURIOUS("spurious"),
    STERILITY("steril"),
    ENDOTOXIN("endotoxin|pyrogen|\\bBET\\b"),
    PARTICLES("particulate|foreign matter|visible particle|clarity"),
    IDENTIFICATION("identif|identity|nil drug|not contain|negative for the presence"),
    ASSAY("assay|content of|contents of|stated amount|label(l)?ed (amount|claim)|potency|less than the|%|$ContentAlone"),
    DISSOLUTION("dissolut"),
    DISINTEGRATION("disintegrat"),
    IMPURITIES("related substance|impurit|degradation|free salicylic|diethylene|ethylene glycol"),
    UNIFORMITY("uniformity|weight variation|average weight|net content|extractable volume|fill volume"),
    ACIDITY("\\bph\\b|acidity|alkalinity"),
    MICROBIAL("microbi|bacterial count|e\\. ?coli|fungal|yeast|tests? (?:of|for) total viable count"),
    APPEARANCE("descripti|appearance|spots|spot defect|colou?r|mottled|leak|rough surface|brittle|chipping"),
    MISLABELLED("mis-?brand|label|not printed on");

    private val regex = Regex(pattern, RegexOption.IGNORE_CASE)

    companion object {
        /** At most three, most serious first. Empty when the wording is not recognised. */
        fun of(result: String): List<FailureReason> {
            val words = spelled(result)
            val found = entries.filter { it.regex.containsMatchIn(words) }
            return (if (PURPORTED_SPURIOUS in found) found - SPURIOUS else found).take(3)
        }
    }
}

/** Slips of the pen in CDSCO's own lists. Only words about the test are here; the name of a medicine always stays as it is printed. */
private val Slips = mapOf(
    "comply" to "conmply", "conform" to "conforrm conmorm confrom confom coform", "conforms" to "contorms", "content" to "contect",
    "declared" to "decalred", "description" to "decription", "disintegration" to "desintegration disintergration disintegrstion disintegrarion",
    "dissolution" to "dissolutioin dissolutiion dissolutiom", "identification" to "identificatio dentification identication", "identity" to "idetity", "labelled" to "lablled lebelled",
    "laboratory" to "laboratoty", "matter" to "mattter", "mentioned" to "menttioned", "microbial" to "micribial", "misbranded" to "misbraded",
    "prescribed" to "preacribed", "related" to "relatee", "requirements" to "requirments requiremnts", "respect" to "repect respec respeet",
    "sample" to "samole", "schedule" to "schesule", "specification" to "specifciation spcification specificaion", "specified" to "specifed",
    "spurious" to "spuriou spourios", "standard" to "standerd", "standards" to "standrads", "sterility" to "sterillity sterilit",
    "substances" to "susbtances", "tablets" to "tyablets", "uniformity" to "unifarmity",
).flatMap { (right, slips) -> slips.split(" ").map { it to right } }.toMap()

private val Letters = Regex("[A-Za-z]+")

/** The laboratory's wording with the [Slips] put right: "Dissolution" for "Dissolutiom". */
fun spelled(result: String): String = Letters.replace(result) { found ->
    val word = found.value
    val right = Slips[word.lowercase()]
    when {
        right == null -> word
        word.all { it.isUpperCase() } -> right.uppercase()
        word.first().isUpperCase() -> right.replaceFirstChar { it.uppercase() }
        else -> right
    }
}

private val LeadIn = Regex("""^.*?(?:\brespects? (?:to|of)\b|\bregards? to\b|\bw\.? ?r\.? ?to?\b\.?|\bfails? (?:in |on )?(?=the tests?\b))\s*(?:the\b\s*)?""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val TestFor = Regex("""^(?:the\s+)?tests?\s+(?:for|of|in)?\s*(?:the\s+)?""", RegexOption.IGNORE_CASE)

/** The laboratory's words without the sentence around them: "Dissolution" for "does not conform to I.P. with respect to the test for Dissolution." */
fun testNames(result: String): String {
    val names = spelled(result).trim().replaceFirst(LeadIn, "").replaceFirst(TestFor, "").trim(' ', '.', ':', ',', '-', '"', '\'')
    if (names.length < 2) return spelled(result).trim()
    return if (names.startsWith("pH")) names else names.replaceFirstChar { it.uppercase() }
}
