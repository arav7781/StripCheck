package com.stripcheck.app.data.alerts

import android.content.Context
import androidx.room.withTransaction
import com.stripcheck.app.data.db.AlertEntity
import com.stripcheck.app.data.db.AlertHit
import com.stripcheck.app.data.db.AlertRow
import com.stripcheck.app.data.db.AppDatabase
import com.stripcheck.app.data.db.ImportedMonth
import com.stripcheck.app.data.match.BatchMatcher
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.data.match.MatchKind
import com.stripcheck.app.data.match.MatchRow
import com.stripcheck.app.data.match.ResultState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class CheckedHit(val hit: AlertHit, val kind: MatchKind, val score: Double, val confirmed: Boolean)

data class CheckResult(val query: BatchQuery, val state: ResultState, val hits: List<CheckedHit>, val coverage: Coverage) {
    val top get() = hits.firstOrNull()

    /** After the user held a close batch against the strip and it was another one, only the very same number counts. */
    fun sameNumberOnly(): CheckResult {
        val same = hits.filter { it.kind == MatchKind.EXACT }
        return if (same.isEmpty()) copy(state = ResultState.NOT_LISTED, hits = same) else copy(hits = same)
    }
}

data class NameSearch(val hits: List<AlertHit>, val total: Int, val coverage: Coverage)

/** Everything the app knows about batches. Works without a network. */
class AlertRepository(private val context: Context, private val db: AppDatabase) {
    private val dao = db.alerts()
    private val lock = Mutex()
    private var matcher: BatchMatcher? = null

    val alerts: Flow<List<AlertEntity>> = dao.alerts()
    val coverage: Flow<Coverage> = alerts.map(Coverage::of)

    suspend fun coverageNow() = Coverage.of(dao.alertsNow())

    suspend fun check(query: BatchQuery): CheckResult {
        val outcome = withContext(Dispatchers.Default) { matcher().search(query) }
        val rows = dao.hits(outcome.matches.map { it.row.id }).associateBy { it.row.id }
        val hits = outcome.matches.mapNotNull { m ->
            rows[m.row.id]?.let { CheckedHit(it, m.kind, m.score, m.confirmed) }
        }
        return CheckResult(query, outcome.state, hits, coverageNow())
    }

    suspend fun searchNames(text: String, from: String? = null, to: String? = null, limit: Int = 20): NameSearch {
        val match = ftsQuery(text) ?: return NameSearch(emptyList(), 0, coverageNow())
        val first = from ?: "0000-00"
        val last = to ?: "9999-99"
        return NameSearch(dao.searchNames(match, first, last, limit), dao.countNames(match, first, last), coverageNow())
    }

    suspend fun hits(rowIds: List<Long>): List<AlertHit> = dao.hits(rowIds)

    suspend fun alert(id: Long): AlertEntity? = dao.alert(id)

    suspend fun rows(alertId: Long): List<AlertRow> = dao.rows(alertId)

    /** Loads the sample rows when the APK was built without alerts.db. */
    suspend fun ensureSeeded() {
        if (dao.alertsNow().isNotEmpty()) return
        val seed = AppJson.decodeFromString<SeedFile>(asset("seed/sample_rows.json"))
        for (file in seed.alerts) import(file, "seed")
    }

    suspend fun imported(): Set<Pair<String, String>> = dao.imported().map { it.month to it.kind }.toSet()

    /** Adds one month in a single transaction. Returns only its rows, or null when it was imported before. */
    suspend fun import(file: AlertFile, sha256: String): List<MatchRow>? = lock.withLock {
        val added = db.withTransaction {
            if (dao.imported().any { it.month == file.month && it.kind == file.kind }) return@withTransaction null
            val rows = file.rowsFor(dao.insertAlert(file.alert()))
            val ids = dao.insertRows(rows)
            dao.insertImported(ImportedMonth(file.month, file.kind, sha256, System.currentTimeMillis()))
            rows.zip(ids) { row, id -> row.toMatchRow(id) }
        }
        if (added != null) matcher = null
        added
    }

    /** Takes a month out again, so the live demo can be repeated. */
    suspend fun forget(month: String, kind: String) = lock.withLock {
        db.withTransaction {
            dao.deleteRows(month, kind)
            dao.deleteAlert(month, kind)
            dao.deleteImported(month, kind)
        }
        matcher = null
    }

    suspend fun asset(path: String): String =
        withContext(Dispatchers.IO) { context.assets.open(path).bufferedReader().use { it.readText() } }

    private suspend fun matcher(): BatchMatcher =
        lock.withLock { matcher ?: BatchMatcher(dao.matchRows()).also { matcher = it } }

    private fun AlertRow.toMatchRow(id: Long) =
        MatchRow(id, batchNorm, batchSkeleton, product, brand, maker, isSpurious)

    companion object {
        private val WORD = Regex("[\\p{L}\\p{N}]+")

        /** "Telmisartan 40" becomes "telmisartan* 40*": all words, each allowed to be cut short. */
        internal fun ftsQuery(text: String): String? =
            WORD.findAll(text.lowercase()).map { it.value + "*" }.toList().takeIf { it.isNotEmpty() }?.joinToString(" ")
    }
}
