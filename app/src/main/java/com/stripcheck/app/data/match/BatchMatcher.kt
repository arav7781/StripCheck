package com.stripcheck.app.data.match

/** The columns of an alert row that matching needs. */
data class MatchRow(
    val id: Long,
    val norm: String,
    val skeleton: String,
    val product: String,
    val brand: String?,
    val maker: String,
    val isSpurious: Boolean,
)

data class BatchQuery(val batch: String, val product: String = "", val brand: String = "", val maker: String = "")

enum class MatchKind(val score: Double) { EXACT(1.0), LOOK_ALIKE(0.95), ONE_SLIP(0.85), CUT_OFF(0.75) }

enum class ResultState { FAILED, SPURIOUS, POSSIBLE, NOT_LISTED }

data class BatchMatch(val row: MatchRow, val kind: MatchKind, val score: Double, val nameDiffers: Boolean, val needsName: Boolean = false) {
    /** Only an exact batch whose name agrees, or was not given, counts as the user's medicine. */
    val confirmed get() = kind == MatchKind.EXACT && !nameDiffers && !needsName
}

data class MatchOutcome(val state: ResultState, val matches: List<BatchMatch>)

/** Finds a batch among alert rows: exact hits first, then the near hits that come from misreads. */
class BatchMatcher(private val rows: List<MatchRow>) {
    val size get() = rows.size

    private val byNorm = rows.groupBy { it.norm }
    private val bySkeleton = rows.groupBy { it.skeleton }

    fun search(query: BatchQuery): MatchOutcome {
        val norm = BatchNormalizer.norm(query.batch)
        if (norm.isEmpty()) return MatchOutcome(ResultState.NOT_LISTED, emptyList())
        val skeleton = BatchNormalizer.skeleton(query.batch)

        val found = LinkedHashMap<Long, Pair<MatchRow, MatchKind>>()
        byNorm[norm]?.forEach { found[it.id] = it to MatchKind.EXACT }
        bySkeleton[skeleton]?.forEach { found.putIfAbsent(it.id, it to MatchKind.LOOK_ALIKE) }
        for (row in rows) {
            if (row.id in found) continue
            nearKind(skeleton, row.skeleton)?.let { found[row.id] = row to it }
        }

        val matches = found.values.mapNotNull { (row, kind) -> judge(query, row, kind) }
            .sortedWith(
                compareByDescending<BatchMatch> { it.confirmed }
                    .thenByDescending { it.confirmed && it.row.isSpurious }
                    .thenByDescending { it.score }
                    .thenByDescending { it.row.id },
            )
            .take(MAX_MATCHES)
        val state = when {
            matches.any { it.confirmed && it.row.isSpurious } -> ResultState.SPURIOUS
            matches.any { it.confirmed } -> ResultState.FAILED
            matches.isNotEmpty() -> ResultState.POSSIBLE
            else -> ResultState.NOT_LISTED
        }
        return MatchOutcome(state, matches)
    }

    private fun nearKind(a: String, b: String): MatchKind? = when {
        a.length >= 6 && b.length >= 6 && isOneSlip(a, b) -> MatchKind.ONE_SLIP
        minOf(a.length, b.length) >= 5 && (a.contains(b) || b.contains(a)) -> MatchKind.CUT_OFF
        else -> null
    }

    private fun judge(query: BatchQuery, row: MatchRow, kind: MatchKind): BatchMatch? {
        val names = listOf(query.product, query.brand).filter { it.isNotBlank() }
        val name = names.takeIf { it.isNotEmpty() }
            ?.maxOf { maxOf(NameSimilarity.score(it, row.product), NameSimilarity.score(it, row.brand.orEmpty())) }
        val maker = query.maker.takeIf { it.isNotBlank() && row.maker.lowercase() !in UNKNOWN_MAKER }
            ?.let { NameSimilarity.score(it, row.maker) }

        val differs = listOfNotNull(name, maker).any { it < DIFFERENT }
        if (differs && kind != MatchKind.EXACT) return null
        val agrees = !differs && listOfNotNull(name, maker).any { it >= SAME }
        return BatchMatch(row, kind, kind.score + if (agrees) 0.1 else 0.0, differs, needsName = !agrees && row.norm.length < OWN_LENGTH)
    }

    companion object {
        const val MAX_MATCHES = 20

        /** The lists hold numbers like "35", which many medicines can have. A shorter number than this proves nothing without the name. */
        const val OWN_LENGTH = 5
        private const val SAME = 80
        private const val DIFFERENT = 40
        private val UNKNOWN_MAKER = setOf("under investigation", "not stated")

        /** True when one insert, delete, change or swap of neighbours turns [a] into [b]. */
        internal fun isOneSlip(a: String, b: String): Boolean {
            if (a == b || kotlin.math.abs(a.length - b.length) > 1) return false
            val short = minOf(a.length, b.length)
            var start = 0
            while (start < short && a[start] == b[start]) start++
            var end = 0
            while (end < short - start && a[a.length - 1 - end] == b[b.length - 1 - end]) end++
            val left = a.length - start - end
            val right = b.length - start - end
            if (left <= 1 && right <= 1) return true
            return left == 2 && right == 2 && a[start] == b[start + 1] && a[start + 1] == b[start]
        }
    }
}
