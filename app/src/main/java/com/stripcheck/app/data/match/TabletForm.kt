package com.stripcheck.app.data.match

/**
 * What the printed name says about breaking a medicine. It only ever says "do not" or "ask first": a name can show that a
 * tablet is slow-release or coated, but never that it may be divided.
 */
enum class TabletForm {
    /** Releases the medicine slowly. Broken, too much can come out at once. */
    SLOW,

    /** Coated against stomach acid. Broken, it may not work. */
    COATED,
    CAPSULE,

    /** A tablet whose name says nothing about it. */
    ASK;

    /** The page that explains the advice. */
    val source: String
        get() = if (this == ASK) "https://www.fda.gov/drugs/ensuring-safe-use-medicine/tablet-splitting"
        else "https://sps.nhs.uk/articles/checking-if-tablets-can-be-crushed-or-capsules-opened/"

    companion object {
        /** Null for syrups, injections, creams and names that do not say what they are. The lists are full of typing errors, so spelling is read loosely. */
        fun of(name: String): TabletForm? = when {
            LIQUID.containsMatchIn(name) -> null
            SLOW_WORDS.containsMatchIn(name) || SLOW_MARKS.containsMatchIn(name) || (MR.containsMatchIn(name) && MR_IS_SLOW.containsMatchIn(name)) -> SLOW
            COATED_WORDS.containsMatchIn(name) || COATED_MARKS.containsMatchIn(name) -> COATED
            CAPSULES.containsMatchIn(name) -> CAPSULE
            TABLETS.containsMatchIn(name) -> ASK
            else -> null
        }

        /** A line of a strip that names the tablet or tells how to swallow it, and not a licence number that holds the letters "CR". */
        fun isNameOrAdvice(line: String) = TABLETS.containsMatchIn(line) || CAPSULES.containsMatchIn(line) || ADVICE.containsMatchIn(line)

        /** The print that says it must be swallowed whole, such as "SR" or "Prolonged-release". Null when there is none. */
        fun mark(name: String): String? {
            ADVICE.find(name)?.let { return it.value }
            val rules = when (of(name)) {
                SLOW -> listOf(SLOW_WORDS, SLOW_MARKS, MR)
                COATED -> listOf(COATED_WORDS, COATED_MARKS)
                else -> return null
            }
            val at = rules.firstNotNullOf { it.find(name) }.range
            // The rules know only the start of some words: "prolonged releas".
            return name.substring(at.first, at.last + 1 + name.substring(at.last + 1).takeWhile(Char::isLetter).length)
        }

        /** The strengths printed in the name, such as "20 mg + 10 mg". Null when there are none, or too many to be sure. */
        fun strength(name: String): String? = strengths(name).takeIf { it.size in 1..3 }?.joinToString(" + ")

        fun strengths(name: String): List<String> =
            STRENGTH.findAll(name).map { "${it.groupValues[1]} ${it.groupValues[2].lowercase()}" }.distinct().toList()

        private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

        /** Letters printed on their own, in capitals. */
        private fun marks(letters: String) = Regex("(?<![A-Za-z0-9])($letters)(?![A-Za-z0-9])")

        private val LIQUID = rx("\\b(syrup|suspension|injections?|inj|infusion|drops?|cream|ointment|gel|lotion|linctus|solution|spray|inhaler|soap|powder)\\b")
        private val TABLETS = rx("\\btab(let)?s?\\b")
        private val CAPSULES = rx("\\bcap(sule)?s?\\b")
        private val SLOW_WORDS = rx("\\b(sustain(ed)?|prolonged|extended|modified|controlled|slow|timed)\\W{0,4}releas|\\bretard\\b")
        private val ADVICE = rx("\\bswallow(ed)?\\s+(it\\s+|the\\s+\\w+\\s+)?whole\\b|\\b(do\\s+not|not\\s+to\\s+be|don't)\\s+(break|broken|crush(ed)?|chew(ed)?|split)\\b")
        private val COATED_WORDS = rx("\\b(gastro|acid)\\W{0,4}resist|\\benteric|\\bdelayed\\W{0,4}releas")

        // XL, XT, LA and OD are left out: on Indian packs they are mostly part of a brand name.
        private val SLOW_MARKS = marks("SR|PR|ER|XR|CR|DSR")
        private val COATED_MARKS = marks("EC|GR")

        // MR mostly means "muscle relaxant" on Indian packs. With these medicines it means "modified release".
        private val MR = marks("MR")
        private val MR_IS_SLOW = rx("gliclazide|trimetazidine")
        private val STRENGTH = rx("(?<![\\d.])(\\d+(?:\\.\\d+)?)\\s*(mg|mcg|g|iu)\\b(?!\\s*/)")
    }
}
