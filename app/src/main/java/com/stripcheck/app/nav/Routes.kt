package com.stripcheck.app.nav

import com.stripcheck.app.data.db.AlertHit
import com.stripcheck.app.data.db.SavedMedicine
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.ml.StripFields
import kotlinx.serialization.Serializable

// One nested graph per tab, so each tab keeps its place.
@Serializable data object HomeTab
@Serializable data object ScanTab
@Serializable data object ChatTab
@Serializable data object CabinetTab
@Serializable data object SettingsTab

@Serializable data object Home
@Serializable data object Scan
@Serializable data object Chat
@Serializable data object Cabinet
@Serializable data object SettingsPage

// Pages that open on top of any tab.
@Serializable data object Alerts
@Serializable data class AlertPage(val id: Long)
@Serializable data object ChatCamera

/** [savedId] is the cabinet entry this result belongs to, or 0. */
@Serializable
data class ResultRoute(
    val batch: String, val product: String = "", val brand: String = "", val maker: String = "",
    val exp: String = "", val photo: String? = null, val savedId: Long = 0,
) {
    fun query() = BatchQuery(batch, product, brand, maker)
}

/** The medicine as one line, for example "Telmisartan 40 mg". A strength alone says nothing about the name. */
val StripFields.product get() = if (generic.isBlank()) "" else "$generic $strength".trim()

fun StripFields.query() = BatchQuery(batch.trim(), product, brand.trim(), maker.trim())

fun StripFields.route(photo: String?) = ResultRoute(batch.trim(), product, brand.trim(), maker.trim(), exp, photo)

fun AlertHit.route() = ResultRoute(row.batchRaw, row.product, row.brand.orEmpty(), row.maker, row.exp.orEmpty())

fun SavedMedicine.route() = ResultRoute(batchRaw, product, brand, maker, exp, photoPath, id)
