package com.stripcheck.app.data.match

/** One place in two batch numbers put next to each other. Null means that one has nothing there. */
data class BatchPair(val yours: Char?, val listed: Char?) {
    val same get() = yours != null && listed != null && yours.uppercaseChar() == listed.uppercaseChar()
}

/** Shows where two batch numbers differ, so a person can compare them character by character. */
object BatchCompare {
    /** Lines the two up with the fewest differences. "0T-25" and "OT-25" differ in the first place only. */
    fun align(yours: String, listed: String): List<BatchPair> {
        val a = yours.trim()
        val b = listed.trim()
        // steps[i][j] is the number of differences between the rest of a from i and the rest of b from j.
        val steps = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in a.length downTo 0) for (j in b.length downTo 0) steps[i][j] = when {
            i == a.length -> b.length - j
            j == b.length -> a.length - i
            else -> minOf(steps[i + 1][j + 1] + cost(a[i], b[j]), steps[i + 1][j] + 1, steps[i][j + 1] + 1)
        }
        return buildList {
            var i = 0
            var j = 0
            while (i < a.length || j < b.length) when {
                i < a.length && j < b.length && steps[i][j] == steps[i + 1][j + 1] + cost(a[i], b[j]) -> add(BatchPair(a[i++], b[j++]))
                i < a.length && steps[i][j] == steps[i + 1][j] + 1 -> add(BatchPair(a[i++], null))
                else -> add(BatchPair(null, b[j++]))
            }
        }
    }

    /** The one place where a character was swapped for another, or null when the two differ in any other way. */
    fun onlySwap(yours: String, listed: String): BatchPair? {
        // Dashes, spaces and dots do not count: labs print them as they like.
        val pairs = align(yours, listed).filterNot { it.same || (it.yours.isFiller() && it.listed.isFiller()) }
        return pairs.singleOrNull()?.takeIf { !it.yours.isFiller() && !it.listed.isFiller() }
    }

    private fun cost(a: Char, b: Char) = if (a.uppercaseChar() == b.uppercaseChar()) 0 else 1

    /** Nothing at all, or a character that [BatchNormalizer] drops. */
    private fun Char?.isFiller() = this == null || BatchNormalizer.norm(toString()).isEmpty()
}
