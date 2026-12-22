package com.stripcheck.app.data.match

import java.util.Locale

/** Compares medicine or maker names, 0 to 100. A name that contains all of the other scores 100. */
object NameSimilarity {
    private val NOISE = setOf(
        "tablet", "tablets", "tab", "tabs", "capsule", "capsules", "cap", "caps", "injection", "inj", "syrup",
        "suspension", "oral", "solution", "drops", "eye", "ointment", "cream", "gel", "ip", "bp", "usp", "mg", "mcg",
        "ml", "gm", "g", "iu", "w", "v", "i", "p", "b", "pr", "sr", "er", "dr", "ec", "and", "with", "of", "the", "for",
        "gastro", "resistant", "prolonged", "release", "sustained", "film", "coated", "dispersible",
        "pvt", "private", "ltd", "limited", "llp", "inc", "co", "company", "m", "s", "pharma", "pharmaceutical",
        "pharmaceuticals", "laboratories", "laboratory", "labs", "lab", "healthcare", "lifesciences", "lifescience",
        "life", "sciences", "remedies", "biotech", "industries", "india",
    )
    private val STRENGTH = Regex("\\d+(mg|mcg|ml|gm|g|iu)?")
    private const val SAME_WORD = 0.75

    fun score(a: String, b: String): Int {
        val left = words(a)
        val right = words(b)
        if (left.isEmpty() || right.isEmpty()) return 0
        val (small, large) = if (left.size <= right.size) left to right else right to left
        val byWord = small.sumOf { word -> large.maxOf { alike(word, it) } } / small.size
        // Catches a brand that the camera split or joined: "Care Panta" and "CarePanta".
        val joined = alike(left.joinToString(""), right.joinToString(""))
        return (maxOf(byWord, joined) * 100).toInt()
    }

    private fun words(text: String): Set<String> {
        val all = text.lowercase(Locale.ROOT).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        return all.filterNot { it in NOISE || STRENGTH.matches(it) }.ifEmpty { all }.toSet()
    }

    private fun alike(a: String, b: String): Double {
        if (a == b) return 1.0
        val short = minOf(a.length, b.length)
        if (short >= 4 && (a.startsWith(b) || b.startsWith(a))) return 0.9
        val ratio = 1.0 - editDistance(a, b).toDouble() / maxOf(a.length, b.length)
        return if (ratio >= SAME_WORD) ratio else 0.0
    }

    private fun editDistance(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val row = IntArray(b.length + 1)
            row[0] = i
            for (j in 1..b.length) {
                val change = previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                row[j] = minOf(change, previous[j] + 1, row[j - 1] + 1)
            }
            previous = row
        }
        return previous[b.length]
    }
}
