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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

/** A cleaning attempt, checked by measuring before and after. freedBytes 0 = nothing changed. */
@Entity(tableName = "cleans")
data class CleanRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val packageName: String,
    val label: String,
    val freedBytes: Long,
    val method: String,
)

/** Adds the cleaning table without losing stage 1 data. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `cleans` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`time` INTEGER NOT NULL, `packageName` TEXT NOT NULL, `label` TEXT NOT NULL, " +
                "`freedBytes` INTEGER NOT NULL, `method` TEXT NOT NULL)",
        )
    }
}

@Dao
interface StorageDao {
    @Query("SELECT * FROM apps")
    fun apps(): Flow<List<AppRecord>>

    @Query("SELECT * FROM apps")
    suspend fun appsNow(): List<AppRecord>

    @Query("SELECT * FROM scans ORDER BY time DESC LIMIT 1")
    fun lastScan(): Flow<ScanRecord?>

    @Query("SELECT * FROM scans WHERE time >= :since AND measuredCount > 0 ORDER BY time")
    fun scansSince(since: Long): Flow<List<ScanRecord>>

    @Query("SELECT * FROM cleans ORDER BY time DESC")
    fun cleans(): Flow<List<CleanRecord>>

    @Insert
    suspend fun addClean(record: CleanRecord)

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

@Database(entities = [AppRecord::class, AppHistory::class, ScanRecord::class, CleanRecord::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): StorageDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "dat.db")
                .addMigrations(MIGRATION_1_2)
                .build()
                .also { instance = it }
        }
    }
}
