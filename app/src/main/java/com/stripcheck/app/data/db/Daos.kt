package com.stripcheck.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.stripcheck.app.data.match.MatchRow
import kotlinx.coroutines.flow.Flow

private const val HIT =
    "SELECT alert_rows.*, alerts.month AS alert_month, alerts.kind AS alert_kind, alerts.title AS alert_title, " +
        "alerts.source_url AS alert_source_url FROM alert_rows JOIN alerts ON alerts.id = alert_rows.alert_id "

@Dao
interface AlertDao {
    @Query("SELECT * FROM alerts ORDER BY month DESC, kind")
    fun alerts(): Flow<List<AlertEntity>>

    @Query("SELECT * FROM alerts ORDER BY month DESC, kind")
    suspend fun alertsNow(): List<AlertEntity>

    @Query("SELECT * FROM alerts WHERE id = :id")
    suspend fun alert(id: Long): AlertEntity?

    @Query(
        "SELECT id, batch_norm AS norm, batch_skeleton AS skeleton, product, brand, maker, is_spurious AS isSpurious " +
            "FROM alert_rows ORDER BY id",
    )
    suspend fun matchRows(): List<MatchRow>

    @Query(HIT + "WHERE alert_rows.id IN (:ids)")
    suspend fun hits(ids: List<Long>): List<AlertHit>

    @Query("SELECT * FROM alert_rows WHERE alert_id = :alertId ORDER BY id")
    suspend fun rows(alertId: Long): List<AlertRow>

    /** [match] is an FTS expression, see AlertRepository.ftsQuery. */
    @Query(
        HIT + "JOIN alert_rows_fts ON alert_rows_fts.rowid = alert_rows.id " +
            "WHERE alert_rows_fts MATCH :match AND alerts.month >= :from AND alerts.month <= :to " +
            "ORDER BY alerts.month DESC, alert_rows.id LIMIT :limit",
    )
    suspend fun searchNames(match: String, from: String, to: String, limit: Int): List<AlertHit>

    @Query(
        "SELECT COUNT(*) FROM alert_rows JOIN alerts ON alerts.id = alert_rows.alert_id " +
            "JOIN alert_rows_fts ON alert_rows_fts.rowid = alert_rows.id " +
            "WHERE alert_rows_fts MATCH :match AND alerts.month >= :from AND alerts.month <= :to",
    )
    suspend fun countNames(match: String, from: String, to: String): Int

    @Insert
    suspend fun insertAlert(alert: AlertEntity): Long

    @Insert
    suspend fun insertRows(rows: List<AlertRow>): List<Long>

    @Query("SELECT * FROM imported_months")
    suspend fun imported(): List<ImportedMonth>

    @Insert
    suspend fun insertImported(month: ImportedMonth)

    @Query("DELETE FROM alert_rows WHERE alert_id IN (SELECT id FROM alerts WHERE month = :month AND kind = :kind)")
    suspend fun deleteRows(month: String, kind: String)

    @Query("DELETE FROM alerts WHERE month = :month AND kind = :kind")
    suspend fun deleteAlert(month: String, kind: String)

    @Query("DELETE FROM imported_months WHERE month = :month AND kind = :kind")
    suspend fun deleteImported(month: String, kind: String)
}

@Dao
interface CabinetDao {
    @Query("SELECT * FROM members ORDER BY id")
    fun members(): Flow<List<Member>>

    @Query("SELECT * FROM members ORDER BY id")
    suspend fun membersNow(): List<Member>

    @Insert
    suspend fun insertMember(member: Member): Long

    @Update
    suspend fun updateMember(member: Member)

    @Delete
    suspend fun deleteMember(member: Member)

    @Query("SELECT * FROM saved_medicines ORDER BY added_at DESC, id DESC")
    fun medicines(): Flow<List<SavedMedicine>>

    @Query("SELECT * FROM saved_medicines")
    suspend fun medicinesNow(): List<SavedMedicine>

    @Query("SELECT * FROM saved_medicines WHERE id = :id")
    suspend fun medicine(id: Long): SavedMedicine?

    @Insert
    suspend fun insert(medicine: SavedMedicine): Long

    @Update
    suspend fun update(medicine: SavedMedicine)

    @Query("DELETE FROM saved_medicines WHERE id = :id")
    suspend fun delete(id: Long)
}
