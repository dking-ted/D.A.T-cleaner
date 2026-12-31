package com.dat.cleaner.monitoring

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import com.dat.cleaner.core.MB
import com.dat.cleaner.data.AppDatabase
import com.dat.cleaner.data.AppHistory
import com.dat.cleaner.data.AppRecord
import com.dat.cleaner.data.ScanRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class DeviceStorage(val totalBytes: Long, val freeBytes: Long)

object StorageMonitor {
    /** Shared by manual and background scans so only one runs at a time. */
    private val lock = Mutex()

    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    fun deviceStorage(context: Context): DeviceStorage? = runCatching {
        val stats = context.getSystemService(StorageStatsManager::class.java)
        DeviceStorage(
            stats.getTotalBytes(StorageManager.UUID_DEFAULT),
            stats.getFreeBytes(StorageManager.UUID_DEFAULT),
        )
    }.getOrNull()

    /** Current cache of one app, or null if Android will not say. */
    fun cacheOf(context: Context, packageName: String): Long? = runCatching {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        context.getSystemService(StorageStatsManager::class.java)
            .queryStatsForPackage(info.storageUuid, packageName, Process.myUserHandle())
            .cacheBytes
    }.getOrNull()

    /** Reads every installed app and saves the result. Deletes nothing on the device. */
    suspend fun scan(context: Context) = lock.withLock {
        withContext(Dispatchers.IO) {
            val dao = AppDatabase.get(context).dao()
            val stats = context.getSystemService(StorageStatsManager::class.java)
            val packages = context.packageManager
            val allowed = hasUsageAccess(context)
            val previous = dao.appsNow().associateBy { it.packageName }
            val now = System.currentTimeMillis()

            val records = installedApps(packages).map { info ->
                ensureActive()
                val size = if (allowed) {
                    runCatching {
                        stats.queryStatsForPackage(info.storageUuid, info.packageName, Process.myUserHandle())
                    }.getOrNull()
                } else {
                    null
                }
                AppRecord(
                    packageName = info.packageName,
                    label = packages.getApplicationLabel(info).toString(),
                    appBytes = size?.appBytes,
                    dataBytes = size?.dataBytes,
                    cacheBytes = size?.cacheBytes,
                    previousCacheBytes = previous[info.packageName]?.cacheBytes,
                    lastMonitored = now,
                )
            }

            val history = records.mapNotNull { record ->
                val cache = record.cacheBytes ?: return@mapNotNull null
                val total = (record.appBytes ?: 0) + (record.dataBytes ?: 0)
                val old = previous[record.packageName]
                val oldTotal = (old?.appBytes ?: 0) + (old?.dataBytes ?: 0)
                val changed = old?.cacheBytes == null ||
                    abs(cache - old.cacheBytes) >= MB || abs(total - oldTotal) >= MB
                if (changed) AppHistory(record.packageName, now, cache, total) else null
            }

            val measured = records.filter { it.cacheBytes != null }
            dao.saveScan(
                records,
                history,
                ScanRecord(
                    time = now,
                    appCount = records.size,
                    measuredCount = measured.size,
                    cacheBytes = measured.sumOf { it.cacheBytes ?: 0 },
                    totalBytes = measured.sumOf { (it.appBytes ?: 0) + (it.dataBytes ?: 0) },
                ),
            )
        }
    }

    private fun installedApps(packages: PackageManager): List<ApplicationInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packages.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packages.getInstalledApplications(0)
        }
}
