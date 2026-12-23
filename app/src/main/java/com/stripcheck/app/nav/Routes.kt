package com.stripcheck.app.nav

import com.stripcheck.app.data.db.AlertHit
import com.stripcheck.app.data.db.SavedMedicine
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.data.sayback.Question
import com.stripcheck.app.ml.StripFields
import kotlinx.serialization.Serializable

// One nested graph per tab, so each tab keeps its place.
@Serializable data object HomeTab
@Serializable data object FamilyTab
@Serializable data object AlertsTab

@Serializable data object Home
@Serializable data object Family
@Serializable data object Alerts

// Pages that open on top of any tab and cover the tab bar.
@Serializable data object Scan
@Serializable data object Chat
@Serializable data object ChatCamera
@Serializable data class AlertPage(val id: Long)

/** With [key], the page opens at the field for the Groq key. */
@Serializable data class SettingsPage(val key: Boolean = false)

/**
 * "Say it back". [name] is the printed name when it is known, [photo] the picture of the strip. The rest is the batch that was checked,
 * if there was one. [compared] means that the user held a close batch from the list against the strip, and it was another one.
 */
@Serializable
data class SayBackPage(
    val name: String = "", val photo: String? = null, val batch: String = "", val product: String = "", val brand: String = "", val maker: String = "",
    val compared: Boolean = false,
) {
    fun note(said: String = "", mark: String = "", questions: List<Question> = emptyList()) =
        NotePage(name, batch, product, brand, maker, compared, said, mark, questions.joinToString(",") { it.name })
}

/**
 * The page to show a pharmacist: the batch, how the user takes the medicine in their own words ([said]), the print that does not go
 * with it ([mark]), and what to ask.
 */
@Serializable
data class NotePage(
    val name: String = "", val batch: String = "", val product: String = "", val brand: String = "", val maker: String = "",
    val compared: Boolean = false, val said: String = "", val mark: String = "", val ask: String = "",
) {
    fun query() = BatchQuery(batch, product, brand, maker)
    fun questions() = Question.entries.filter { it.name in ask.split(",") }
}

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
