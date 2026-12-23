package com.stripcheck.app.ui

import com.stripcheck.app.AppContainer
import com.stripcheck.app.data.alerts.severity
import com.stripcheck.app.data.alerts.state
import com.stripcheck.app.data.db.AlertHit
import com.stripcheck.app.data.db.Member
import com.stripcheck.app.data.db.SavedMedicine
import com.stripcheck.app.data.match.ResultState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** A saved medicine that is on a list, or may be. */
data class ListedMedicine(val medicine: SavedMedicine, val state: ResultState, val hit: AlertHit)

/** One person, what is saved for them, and which of it is on a list, worst first. */
data class Person(val member: Member, val medicines: List<SavedMedicine>, val listed: List<ListedMedicine>) {
    /** False when every listed medicine still has to be compared with the strip. */
    val certain get() = listed.any { it.state != ResultState.POSSIBLE }

    fun without(medicine: SavedMedicine) = copy(medicines = medicines.filter { it.id != medicine.id }, listed = listed.filter { it.medicine.id != medicine.id })
}

/** The family, the phone's owner last. Follows every change to the cabinet and to the lists. */
fun AppContainer.family(): Flow<List<Person>> = combine(db.cabinet().members(), db.cabinet().medicines(), alerts.alerts) { members, medicines, _ ->
    val hits = alerts.hits(medicines.filter { it.state() != ResultState.NOT_LISTED }.mapNotNull { it.matchedRowId }).associateBy { it.row.id }
    members.sortedBy { it.relation == Member.SELF }.map { member ->
        val own = medicines.filter { it.memberId == member.id }
        val listed = own.filter { it.state() != ResultState.NOT_LISTED }.mapNotNull { m -> hits[m.matchedRowId]?.let { ListedMedicine(m, m.state(), it) } }
        Person(member, own, listed.sortedByDescending { severity(it.state) })
    }
}
