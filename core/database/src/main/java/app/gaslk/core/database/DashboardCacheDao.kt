package app.gaslk.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface DashboardCacheDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DashboardCacheEntity)

    @Query("SELECT * FROM dashboard_cache WHERE accountKey = :accountKey LIMIT 1")
    suspend fun get(accountKey: String): DashboardCacheEntity?

    @Query("SELECT * FROM dashboard_cache ORDER BY fetchedAtEpochMillis DESC LIMIT 1")
    suspend fun latest(): DashboardCacheEntity?

    @Query("DELETE FROM dashboard_cache")
    suspend fun clear()
}
