package com.stripcheck.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

/** One monthly CDSCO list. [kind] is central, state or spurious. */
@Entity(tableName = "alerts")
data class AlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val month: String,
    val kind: String,
    val title: String,
    @ColumnInfo(name = "source_url") val sourceUrl: String,
    @ColumnInfo(name = "row_count") val rowCount: Int,
)

@Entity(tableName = "alert_rows", indices = [Index("batch_norm"), Index("batch_skeleton"), Index("alert_id")])
data class AlertRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "alert_id") val alertId: Long,
    val product: String,
    val brand: String?,
    @ColumnInfo(name = "batch_raw") val batchRaw: String,
    @ColumnInfo(name = "batch_norm") val batchNorm: String,
    @ColumnInfo(name = "batch_skeleton") val batchSkeleton: String,
    val maker: String,
    val mfg: String?,
    val exp: String?,
    val result: String,
    @ColumnInfo(name = "is_spurious") val isSpurious: Boolean,
    val lab: String,
    val state: String?,
)

/** Full-text index over the names in [AlertRow]. Room keeps it in step with triggers. */
@Fts4(contentEntity = AlertRow::class)
@Entity(tableName = "alert_rows_fts")
data class AlertRowFts(val product: String, val brand: String?, val maker: String)

/** An alert row together with the list it came from. */
data class AlertHit(
    @Embedded val row: AlertRow,
    @ColumnInfo(name = "alert_month") val month: String,
    @ColumnInfo(name = "alert_kind") val kind: String,
    @ColumnInfo(name = "alert_title") val title: String,
    @ColumnInfo(name = "alert_source_url") val sourceUrl: String,
)

@Entity(tableName = "imported_months", primaryKeys = ["month", "kind"])
data class ImportedMonth(
    val month: String,
    val kind: String,
    val sha256: String,
    @ColumnInfo(name = "imported_at") val importedAt: Long,
)

/** [relation] is self, mother, father or other. An empty [name] is shown as the relation, in the app's language. */
@Entity(tableName = "members")
data class Member(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val relation: String,
) {
    companion object {
        const val SELF = "self"
        const val MOTHER = "mother"
        const val FATHER = "father"
        const val OTHER = "other"
    }
}

@Entity(tableName = "saved_medicines", indices = [Index("member_id")])
data class SavedMedicine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "member_id") val memberId: Long,
    val product: String,
    val brand: String,
    val maker: String,
    @ColumnInfo(name = "batch_raw") val batchRaw: String,
    @ColumnInfo(name = "batch_norm") val batchNorm: String,
    @ColumnInfo(name = "batch_skeleton") val batchSkeleton: String,
    val exp: String,
    @ColumnInfo(name = "photo_path") val photoPath: String?,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    /** A ResultState name. */
    val status: String,
    @ColumnInfo(name = "matched_row_id") val matchedRowId: Long?,
    @ColumnInfo(name = "last_checked_month") val lastCheckedMonth: String?,
) {
    /** What the family calls it: the brand when known, else the medicine. */
    val label get() = brand.ifBlank { product }.ifBlank { batchRaw }
}
