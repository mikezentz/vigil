package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_hazards")
data class CachedHazardEntity(
    @PrimaryKey val id: String,
    val title: String,
    val headline: String,
    val description: String,
    val instruction: String?,
    val categoryName: String,
    val severityName: String,
    val sourceName: String,
    val sourceUrl: String?,
    val latitude: Double?,
    val longitude: Double?,
    val distanceKm: Double?,
    val bearingDegrees: Double?,
    val magnitudeOrMetric: String?,
    val threatValue: Int,
    val issuedAtEpochMs: Long,
    val expiresAtEpochMs: Long?,
    val cachedAtEpochMs: Long
)

@Entity(tableName = "cached_snapshots")
data class CachedSnapshotMetaEntity(
    @PrimaryKey val key: String = "latest",
    val latitude: Double,
    val longitude: Double,
    val displayName: String,
    val adminArea: String,
    val countryCode: String,
    val isDeviceGps: Boolean,
    val radiusKm: Int,
    val conditionsJson: String?,
    val agiProgressJson: String? = null,
    val syncedAtEpochMs: Long
)

@Entity(tableName = "cached_terrain_sectors")
data class CachedTerrainSectorEntity(
    @PrimaryKey val sectorId: String,
    val centerLat: Double,
    val centerLon: Double,
    val displayName: String,
    val radiusMiles: Int,
    val tileCount: Int,
    val sizeBytes: Long,
    val downloadedAtEpochMs: Long,
    val elevationGridCsv: String? = null
)

@Dao
interface SituationalCacheDao {
    @Query("SELECT * FROM cached_hazards ORDER BY issuedAtEpochMs DESC")
    fun observeHazards(): Flow<List<CachedHazardEntity>>

    @Query("SELECT * FROM cached_hazards ORDER BY issuedAtEpochMs DESC")
    suspend fun getHazardsOnce(): List<CachedHazardEntity>

    @Query("DELETE FROM cached_hazards")
    suspend fun clearHazards()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHazards(hazards: List<CachedHazardEntity>)

    @Query("SELECT * FROM cached_snapshots WHERE `key` = 'latest' LIMIT 1")
    suspend fun getLatestSnapshotMeta(): CachedSnapshotMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshotMeta(meta: CachedSnapshotMetaEntity)

    @Query("SELECT * FROM cached_terrain_sectors ORDER BY downloadedAtEpochMs DESC")
    fun observeTerrainSectors(): Flow<List<CachedTerrainSectorEntity>>

    @Query("SELECT * FROM cached_terrain_sectors ORDER BY downloadedAtEpochMs DESC")
    suspend fun getTerrainSectorsOnce(): List<CachedTerrainSectorEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTerrainSector(sector: CachedTerrainSectorEntity)

    @Query("DELETE FROM cached_terrain_sectors")
    suspend fun clearTerrainSectors()
}

@Database(
    entities = [
        CachedHazardEntity::class,
        CachedSnapshotMetaEntity::class,
        CachedTerrainSectorEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class VigilDatabase : RoomDatabase() {
    abstract fun situationalCacheDao(): SituationalCacheDao

    companion object {
        @Volatile
        private var instance: VigilDatabase? = null

        fun getInstance(context: Context): VigilDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    VigilDatabase::class.java,
                    "vigil_cache.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
