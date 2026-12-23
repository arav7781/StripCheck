package com.stripcheck.app

import com.stripcheck.app.data.match.BatchMatcher
import com.stripcheck.app.data.match.BatchNormalizer
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.data.match.FailureReason
import com.stripcheck.app.data.match.MatchRow
import com.stripcheck.app.data.match.ResultState
import java.io.File
import java.sql.DriverManager
import java.util.Locale
import kotlin.random.Random
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Measures the batch check, with the app's own code, on every batch of the lists that ship in the app.
 * It writes build/accuracy.md. The figures in the README come from there.
 */
class AccuracyTest {
    private class Listed(val printed: String, val row: MatchRow, val result: String) {
        val query get() = BatchQuery(printed, row.product, row.brand.orEmpty(), row.maker)
    }

    private fun state(query: BatchQuery) = matcher.search(query).state

    @Test
    fun findsEveryListedBatch() {
        val named = listed.count { item -> matcher.search(item.query).let { it.state in SURE && it.matches.any { match -> match.row.id == item.row.id && match.confirmed } } }
        val alone = listed.count { state(BatchQuery(it.printed)) != ResultState.NOT_LISTED }
        report("Listed batches found, with the name", named, listed.size)
        report("Listed batches found, by the number alone", alone, listed.size)
        assertEquals(listed.size, named)
        assertEquals(listed.size, alone)
    }

    /** O or 0, S or 5: the app must ask, never say that the batch is on no list. */
    @Test
    fun asksWhenOneCharacterLooksLikeAnother() {
        val typed = listed.mapNotNull { item ->
            val text = item.printed.uppercase(Locale.ROOT)
            text.indices.filter { text[it] in TWINS }.randomOrNull(random)?.let { i -> text.replaceRange(i, i + 1, TWINS.getValue(text[i]).toString()) }
        }
        val noticed = typed.count { state(BatchQuery(it)) != ResultState.NOT_LISTED }
        report("Mixed up one look-alike character, noticed", noticed, typed.size)
        assertEquals(typed.size, noticed)
    }

    @Test
    fun asksAfterOneWrongDigit() {
        val typed = listed.mapNotNull { item ->
            val text = item.printed
            text.indices.filter { text[it] in '0'..'9' }.randomOrNull(random)?.let { i -> text.replaceRange(i, i + 1, ((text[i] - '0' + random.nextInt(1, 10)) % 10).toString()) }
        }
        val (long, short) = typed.partition { BatchNormalizer.norm(it).length >= 6 }
        val noticed = long.count { state(BatchQuery(it)) != ResultState.NOT_LISTED }
        report("Typed one wrong digit, noticed (numbers of 6 or more characters)", noticed, long.size)
        report("Typed one wrong digit, noticed (shorter numbers)", short.count { state(BatchQuery(it)) != ResultState.NOT_LISTED }, short.size)
        assertEquals(long.size, noticed)
    }

    /** Numbers in the shape of real ones that belong to no strip. */
    @Test
    fun rarelyRaisesAFalseAlarm() {
        val numbers = listed.mapTo(HashSet()) { it.row.norm }
        val typed = List(20_000) { listed.random(random).printed.uppercase(Locale.ROOT).map { if (it in 'A'..'Z') ('A'..'Z').random(random) else if (it in '0'..'9') ('0'..'9').random(random) else it }.joinToString("") }
        val states = typed.map { it to state(BatchQuery(it)) }
        val alarms = states.filter { it.second in SURE }
        report("Made-up numbers called failed or spurious", alarms.size, typed.size)
        report("Made-up numbers shown as a possible match", states.count { it.second == ResultState.POSSIBLE }, typed.size)
        assertTrue("$alarms", alarms.all { BatchNormalizer.norm(it.first) in numbers && BatchNormalizer.norm(it.first).length >= BatchMatcher.OWN_LENGTH })
        assertTrue("${alarms.size} false alarms", alarms.size <= typed.size / 1000)
    }

    /** For the rest, mostly bandages and water in a powder, the app says that a test failed and quotes the laboratory. */
    @Test
    fun explainsAlmostEveryFailedTest() {
        val explained = listed.count { it.row.isSpurious || FailureReason.of(it.result).isNotEmpty() }
        report("Failed test explained in plain words", explained, listed.size)
        assertTrue("only $explained", explained > listed.size * 9 / 10)
    }

    companion object {
        private val SURE = setOf(ResultState.FAILED, ResultState.SPURIOUS)
        private val TWINS = mapOf('0' to 'O', 'O' to '0', 'Q' to '0', 'D' to '0', '1' to 'I', 'I' to '1', 'L' to '1', '5' to 'S', 'S' to '5', '8' to 'B', 'B' to '8', '2' to 'Z', 'Z' to '2', '6' to 'G', 'G' to '6')
        private val random = Random(1)
        private val figures = sortedMapOf<String, String>()

        private val listed: List<Listed> by lazy {
            DriverManager.getConnection("jdbc:sqlite:src/main/assets/database/alerts.db").use { db ->
                db.createStatement().use { statement ->
                    val r = statement.executeQuery("SELECT id, batch_raw, batch_norm, batch_skeleton, product, brand, maker, is_spurious, result FROM alert_rows ORDER BY id")
                    buildList {
                        while (r.next()) add(Listed(r.getString(2), MatchRow(r.getLong(1), r.getString(3), r.getString(4), r.getString(5), r.getString(6), r.getString(7), r.getInt(8) == 1), r.getString(9)))
                    }
                }
            }
        }
        private val matcher by lazy { BatchMatcher(listed.map { it.row }) }

        private fun report(what: String, count: Int, of: Int) {
            figures[what] = String.format(Locale.ROOT, "| %s | %,d of %,d | %.1f %% |", what, count, of, 100.0 * count / of)
        }

        @AfterClass
        @JvmStatic
        fun write() {
            val lines = listOf("| Batch check on the ${listed.size} batches in the app | Count | Share |", "|---|---|---|") + figures.values
            File("build").mkdirs()
            File("build/accuracy.md").writeText(lines.joinToString("\n", postfix = "\n"))
        }
    }
}
