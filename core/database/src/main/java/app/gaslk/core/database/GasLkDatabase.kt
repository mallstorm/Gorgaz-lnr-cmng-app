package app.gaslk.core.database

import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.RoomDatabase

@Entity(tableName = "dashboard_cache")
data class DashboardCacheEntity(
    @PrimaryKey val accountKey: String,
    val payloadCiphertext: String,
    val fetchedAtEpochMillis: Long,
)

@Database(
    entities = [DashboardCacheEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class GasLkDatabase : RoomDatabase() {
    abstract fun dashboardCacheDao(): DashboardCacheDao
}
