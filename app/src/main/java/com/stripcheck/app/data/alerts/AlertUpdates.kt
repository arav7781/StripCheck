package com.stripcheck.app.data.alerts

import com.stripcheck.app.data.db.CabinetDao
import com.stripcheck.app.data.db.Member
import com.stripcheck.app.data.match.BatchNormalizer
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.data.settings.SettingsStore
import com.stripcheck.app.data.db.SavedMedicine
import com.stripcheck.app.data.match.ResultState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What a tap on "Load new alert" or a daily run did. */
data class UpdateSummary(val imported: List<AlertFile>, val warnings: Int)

/** Brings new monthly lists in, from the network or, in demo mode, from the APK. */
class AlertUpdates(
    private val alerts: AlertRepository,
    private val watch: AlertWatch,
    private val source: DataSource,
    private val cabinet: CabinetDao,
    private val settings: SettingsStore,
) {
    suspend fun loadNew(): UpdateSummary = if (settings.current().demoMode) loadDemo() else fetchNew()

    suspend fun fetchNew(): UpdateSummary {
        // The live demo shows a list arriving, so nothing may arrive by itself before it.
        if (settings.current().demoMode) return UpdateSummary(emptyList(), 0)
        val have = alerts.imported()
        val index = withContext(Dispatchers.IO) { source.index() }
        val imported = mutableListOf<AlertFile>()
        var warnings = 0
        for (entry in index.alerts.sortedBy { it.month }) {
            if (entry.month to entry.kind in have) continue
            val file = withContext(Dispatchers.IO) { source.alert(entry) }
            if (file.month != entry.month || file.kind != entry.kind) continue
            watch.import(file, entry.sha256)?.let { imported += file; warnings += it.size }
        }
        return UpdateSummary(imported, warnings)
    }

    private suspend fun loadDemo(): UpdateSummary {
        val text = alerts.asset(DEMO_ALERT)
        val file = AppJson.decodeFromString<AlertFile>(text)
        val warnings = watch.import(file, DataSource.sha256(text.toByteArray())) ?: return UpdateSummary(emptyList(), 0)
        return UpdateSummary(listOf(file), warnings.size)
    }

    /** Sets the stage: takes the held-back list out and puts the demo family's medicines in. */
    suspend fun startDemo() {
        stopDemo()
        val held = AppJson.decodeFromString<AlertFile>(alerts.asset(DEMO_ALERT))
        alerts.forget(held.month, held.kind)
        watch.recheck()

        val family = AppJson.decodeFromString<DemoCabinet>(alerts.asset("demo/cabinet.json"))
        val medicines = mutableSetOf<Long>()
        val added = mutableSetOf<Long>()
        for (person in family.members) {
            val memberId = cabinet.membersNow().firstOrNull { it.relation == person.relation }?.id
                ?: cabinet.insertMember(Member(name = "", relation = person.relation)).also { added += it }
            for (item in person.medicines) {
                val check = alerts.check(BatchQuery(item.batch, item.product, item.brand, item.maker))
                medicines += cabinet.insert(
                    SavedMedicine(
                        memberId = memberId, product = item.product, brand = item.brand, maker = item.maker,
                        batchRaw = item.batch, batchNorm = BatchNormalizer.norm(item.batch),
                        batchSkeleton = BatchNormalizer.skeleton(item.batch), exp = item.exp, photoPath = null,
                        addedAt = System.currentTimeMillis(), status = check.state.name,
                        matchedRowId = check.top?.hit?.row?.id, lastCheckedMonth = null,
                    ),
                )
            }
        }
        settings.setDemo(true, medicines, added)
    }

    suspend fun stopDemo() {
        val state = settings.current()
        state.demoMedicines.forEach { cabinet.delete(it) }
        val used = cabinet.medicinesNow().map { it.memberId }.toSet()
        cabinet.membersNow().filter { it.id in state.demoMembers && it.id !in used }.forEach { cabinet.deleteMember(it) }
        settings.setDemo(false, emptySet(), emptySet())
    }

    @Serializable
    private data class DemoCabinet(val members: List<Person>) {
        @Serializable
        data class Person(val relation: String, val medicines: List<Item>)

        @Serializable
        data class Item(val product: String, val brand: String, val maker: String, val batch: String, @SerialName("exp") val exp: String)
    }

    private companion object {
        const val DEMO_ALERT = "demo/new_alert.json"
    }
}
