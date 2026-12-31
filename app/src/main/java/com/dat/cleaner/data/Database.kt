package com.dat.cleaner.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Latest reading for each app. Sizes are null when Android would not report them. */
@Entity(tableName = "apps")
data class AppRecord(
    @PrimaryKey val packageName: String,
    val label: String,
    val appBytes: Long?,
    val dataBytes: Long?,
    val cacheBytes: Long?,
    val previousCacheBytes: Long?,
    val lastMonitored: Long,
)

/** History, written only when an app's cache or total changes noticeably. */
@Entity(tableName = "app_history", primaryKeys = ["packageName", "time"])
data class AppHistory(
    val packageName: String,
    val time: Long,
    val cacheBytes: Long,
    val totalBytes: Long,
)

/** One row per monitoring session. Monitoring records never count as cleaning. */
@Entity(tableName = "scans")
data class ScanRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val appCount: Int,
    val measuredCount: Int,
    val cacheBytes: Long,
    val totalBytes: Long,
)

@Dao
interface StorageDao {
    @Query("SELECT * FROM apps")
    fun apps(): Flow<List<AppRecord>>

    @Query("SELECT * FROM apps")
    suspend fun appsNow(): List<AppRecord>

    @Query("SELECT * FROM scans ORDER BY time DESC LIMIT 1")
    fun lastScan(): Flow<ScanRecord?>

    @Upsert
    suspend fun upsert(apps: List<AppRecord>)

    @Query("DELETE FROM apps WHERE lastMonitored < :time")
    suspend fun deleteNotSeenSince(time: Long)

    @Insert
    suspend fun addHistory(rows: List<AppHistory>)

    @Insert
    suspend fun addScan(scan: ScanRecord)

    @Query("DELETE FROM app_history WHERE time < :time")
    suspend fun pruneHistory(time: Long)

    @Query("DELETE FROM scans WHERE time < :time")
    suspend fun pruneScans(time: Long)

    @Transaction
    suspend fun saveScan(apps: List<AppRecord>, history: List<AppHistory>, scan: ScanRecord) {
        upsert(apps)
        deleteNotSeenSince(scan.time) // uninstalled apps
        addHistory(history)
        addScan(scan)
        val oneYearAgo = scan.time - 400L * 24 * 60 * 60 * 1000
        pruneHistory(oneYearAgo)
        pruneScans(oneYearAgo)
    }
}

@Database(entities = [AppRecord::class, AppHistory::class, ScanRecord::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): StorageDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "dat.db")
                .build()
                .also { instance = it }
        }
    }
}
