package com.stripcheck.app.data.alerts

import com.stripcheck.app.data.db.AlertHit
import com.stripcheck.app.data.db.CabinetDao
import com.stripcheck.app.data.db.Member
import com.stripcheck.app.data.db.SavedMedicine
import com.stripcheck.app.data.match.BatchMatcher
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.data.match.ResultState

data class Warning(val medicine: SavedMedicine, val member: Member?, val state: ResultState, val alert: AlertFile)

/** Checks the family's saved batches against a new list. The daily worker and the live demo both come through here. */
class AlertWatch(
    private val alerts: AlertRepository,
    private val cabinet: CabinetDao,
    private val warn: (Warning) -> Unit,
) {
    /** Returns the warnings raised, or null when this month was already in the app. */
    suspend fun import(file: AlertFile, sha256: String): List<Warning>? {
        val matcher = BatchMatcher(alerts.import(file, sha256) ?: return null)
        val members = cabinet.membersNow().associateBy { it.id }
        val warnings = mutableListOf<Warning>()
        for (medicine in cabinet.medicinesNow()) {
            val outcome = matcher.search(medicine.query())
            val checked = medicine.copy(lastCheckedMonth = maxOf(file.month, medicine.lastCheckedMonth.orEmpty()))
            if (outcome.state == ResultState.NOT_LISTED) {
                cabinet.update(checked)
                continue
            }
            val worse = severity(outcome.state) > severity(medicine.state())
            cabinet.update(
                if (worse) checked.copy(status = outcome.state.name, matchedRowId = outcome.matches.first().row.id) else checked,
            )
            warnings += Warning(medicine, members[medicine.memberId], outcome.state, file)
        }
        warnings.forEach(warn)
        return warnings
    }

    /** Brings every saved status in line with the lists the app holds now. Raises no warnings. */
    suspend fun recheck() {
        for (medicine in cabinet.medicinesNow()) {
            val check = alerts.check(medicine.query())
            cabinet.update(medicine.copy(status = check.state.name, matchedRowId = check.top?.hit?.row?.id))
        }
    }
}

fun SavedMedicine.query() = BatchQuery(batchRaw, product, brand, maker)

fun SavedMedicine.state(): ResultState =
    ResultState.entries.firstOrNull { it.name == status } ?: ResultState.NOT_LISTED

fun severity(state: ResultState) = when (state) {
    ResultState.NOT_LISTED -> 0
    ResultState.POSSIBLE -> 1
    ResultState.FAILED -> 2
    ResultState.SPURIOUS -> 3
}

val AlertHit.medicineName get() = row.brand?.takeIf { it.isNotBlank() } ?: row.product
