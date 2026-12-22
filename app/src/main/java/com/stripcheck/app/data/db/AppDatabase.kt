package com.stripcheck.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Alerts and the family's cabinet. The alerts come ready-made in assets/database/alerts.db, written by
 * tools/alert_pipeline/build_db.py from the schema exported to app/schemas.
 */
@Database(
    entities = [
        AlertEntity::class, AlertRow::class, AlertRowFts::class, ImportedMonth::class,
        Member::class, SavedMedicine::class,
    ],
    version = 1,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun alerts(): AlertDao
    abstract fun cabinet(): CabinetDao

    companion object {
        private const val ASSET = "database/alerts.db"

        fun open(context: Context, name: String = "stripcheck.db"): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name)
                .apply { if (hasBundledAlerts(context)) createFromAsset(ASSET) }
                .build()

        fun hasBundledAlerts(context: Context) = context.assets.list("database").orEmpty().contains("alerts.db")
    }
}
