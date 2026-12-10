package com.spyderwatch.bandung.data.local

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

@Entity(tableName = "favorite_cameras")
data class FavoriteCameraEntity(
    @PrimaryKey val uuid: String,
    val addedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampIso: String,
    val action: String,
    val resource: String,
    val actor: String,
    val status: String,
    val details: String,
    val prevHash: String,
    val recordHash: String
)

@Entity(tableName = "security_incidents")
data class SecurityIncidentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampIso: String,
    val title: String,
    val severity: String,
    val category: String,
    val description: String,
    val status: String = "OPEN"
)

@Entity(tableName = "recorded_media")
data class RecordedMediaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val filename: String,
    val cameraName: String,
    val recordMode: String,
    val sizeBytes: Long,
    val sha256Hash: String,
    val contentUri: String,
    val recordedAtIso: String
)

@Dao
interface FavoriteDao {
    @Query("SELECT uuid FROM favorite_cameras")
    fun observeFavoriteUuids(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entity: FavoriteCameraEntity)

    @Query("DELETE FROM favorite_cameras WHERE uuid = :uuid")
    suspend fun removeFavorite(uuid: String)
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs ORDER BY id DESC LIMIT 100")
    fun observeRecentLogs(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs ORDER BY id ASC")
    suspend fun getAllLogsAscending(): List<AuditLogEntity>

    @Query("SELECT * FROM audit_logs ORDER BY id DESC LIMIT 1")
    suspend fun getLatestLog(): AuditLogEntity?

    @Insert
    suspend fun insert(entity: AuditLogEntity)
}

@Dao
interface SecurityIncidentDao {
    @Query("SELECT * FROM security_incidents ORDER BY id DESC")
    fun observeIncidents(): Flow<List<SecurityIncidentEntity>>

    @Insert
    suspend fun insert(entity: SecurityIncidentEntity)

    @Query("UPDATE security_incidents SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)
}

@Dao
interface RecordedMediaDao {
    @Query("SELECT * FROM recorded_media ORDER BY id DESC")
    fun observeRecordings(): Flow<List<RecordedMediaEntity>>

    @Insert
    suspend fun insert(entity: RecordedMediaEntity)

    @Query("SELECT * FROM recorded_media WHERE sha256Hash = :hash LIMIT 1")
    suspend fun findBySha256(hash: String): RecordedMediaEntity?
}

@Database(
    entities = [
        FavoriteCameraEntity::class,
        AuditLogEntity::class,
        SecurityIncidentEntity::class,
        RecordedMediaEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SpyderWatchDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun incidentDao(): SecurityIncidentDao
    abstract fun recordedMediaDao(): RecordedMediaDao

    companion object {
        @Volatile
        private var instance: SpyderWatchDatabase? = null

        fun getInstance(context: Context): SpyderWatchDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SpyderWatchDatabase::class.java,
                    "spyder_watch_bandung.db"
                ).build().also { instance = it }
            }
        }
    }
}
