package com.stripcheck.app.data.alerts

import com.stripcheck.app.data.db.AlertEntity
import com.stripcheck.app.data.db.AlertRow
import com.stripcheck.app.data.match.BatchNormalizer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val AppJson = Json { ignoreUnknownKeys = true }

/** One month's list as published by build_db.py. */
@Serializable
data class AlertFile(
    val month: String,
    val kind: String,
    val title: String,
    @SerialName("source_url") val sourceUrl: String,
    val rows: List<Row>,
) {
    @Serializable
    data class Row(
        val product: String,
        val brand: String? = null,
        @SerialName("batch_raw") val batch: String,
        val maker: String,
        val mfg: String? = null,
        val exp: String? = null,
        val result: String,
        @SerialName("is_spurious") val isSpurious: Int = 0,
        val lab: String,
        val state: String? = null,
    )

    fun alert() = AlertEntity(month = month, kind = kind, title = title, sourceUrl = sourceUrl, rowCount = rows.size)

    fun rowsFor(alertId: Long) = rows.map {
        AlertRow(
            alertId = alertId, product = it.product, brand = it.brand, batchRaw = it.batch,
            batchNorm = BatchNormalizer.norm(it.batch), batchSkeleton = BatchNormalizer.skeleton(it.batch),
            maker = it.maker, mfg = it.mfg, exp = it.exp, result = it.result, isSpurious = it.isSpurious == 1,
            lab = it.lab, state = it.state,
        )
    }
}

@Serializable
data class SeedFile(val alerts: List<AlertFile>)

/** index.json: every monthly file on offer, with the hash the app checks before importing it. */
@Serializable
data class FeedIndex(val alerts: List<Entry>) {
    @Serializable
    data class Entry(val month: String, val kind: String, val file: String, val sha256: String)
}
