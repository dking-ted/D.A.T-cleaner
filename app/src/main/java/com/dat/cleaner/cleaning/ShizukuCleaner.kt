package com.dat.cleaner.cleaning

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.dat.cleaner.core.MB
import com.dat.cleaner.core.formatBytes
import com.dat.cleaner.data.AppDatabase
import com.dat.cleaner.data.CleanRecord
import com.dat.cleaner.monitoring.StorageMonitor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku

enum class ShizukuState(val help: String) {
    NOT_INSTALLED("Shizuku is not installed."),
    NOT_RUNNING("Shizuku is installed but not running. Open it and tap Start (needed after every restart)."),
    NEEDS_PERMISSION("Shizuku is running. D.A.T needs your permission."),
    READY("Shizuku is ready."),
}

data class CleanOutcome(val title: String, val message: String)

object ShizukuCleaner {
    private const val PACKAGE = "moe.shizuku.privileged.api"
    private const val METHOD = "Shizuku (all apps)"

    private val running = Mutex()

    fun state(context: Context): ShizukuState {
        if (Shizuku.pingBinder()) {
            val granted = !Shizuku.isPreV11() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            return if (granted) ShizukuState.READY else ShizukuState.NEEDS_PERMISSION
        }
        val installed = runCatching { context.packageManager.getPackageInfo(PACKAGE, 0) }.isSuccess
        return if (installed) ShizukuState.NOT_RUNNING else ShizukuState.NOT_INSTALLED
    }

    /** Clears every app cache, then records only what measurably disappeared. */
    suspend fun clean(context: Context): CleanOutcome {
        if (!running.tryLock()) return CleanOutcome("Already cleaning", "Please wait.")
        try {
            if (state(context) != ShizukuState.READY) {
                return CleanOutcome("Cleaning not possible", state(context).help)
            }
            if (!StorageMonitor.hasUsageAccess(context)) {
                return CleanOutcome("Cleaning skipped", "Allow Usage access so the result can be checked.")
            }
            val dao = AppDatabase.get(context).dao()
            StorageMonitor.scan(context)
            val before = dao.appsNow()

            val exit = runTrim(context)
            delay(2000) // give Android a moment to update its figures
            StorageMonitor.scan(context)
            val after = dao.appsNow().associateBy { it.packageName }

            val drops = before.mapNotNull { old ->
                val oldCache = old.cacheBytes ?: return@mapNotNull null
                val newCache = after[old.packageName]?.cacheBytes ?: return@mapNotNull null
                if (oldCache > newCache) Triple(old.packageName, old.label, oldCache - newCache) else null
            }
            val freed = drops.sumOf { it.third }
            val now = System.currentTimeMillis()
            // One history row per app that lost at least 1 MB, and one for the small rest.
            drops.filter { it.third >= MB }.forEach { (name, label, bytes) ->
                dao.addClean(CleanRecord(time = now, packageName = name, label = label, freedBytes = bytes, method = METHOD))
            }
            val rest = freed - drops.filter { it.third >= MB }.sumOf { it.third }
            if (rest > 0 || freed == 0L) {
                dao.addClean(CleanRecord(time = now, packageName = "", label = "Other apps", freedBytes = rest, method = METHOD))
            }

            val left = after.values.sumOf { it.cacheBytes ?: 0 }
            return when {
                freed > 0 -> CleanOutcome("Cleaning completed", "${formatBytes(freed)} cleared. ${formatBytes(left)} still cached.")
                exit != 0 -> CleanOutcome("Cleaning failed", "Android refused the command (code $exit).")
                else -> CleanOutcome("Nothing cleared", "Android reported no change in any app cache.")
            }
        } finally {
            running.unlock()
        }
    }

    private suspend fun runTrim(context: Context): Int {
        val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, CacheService::class.java.name))
            .daemon(false)
            .processNameSuffix("cleaner")
            .version(1)
        val connected = CompletableDeferred<ICacheService>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                if (binder != null) connected.complete(ICacheService.Stub.asInterface(binder))
            }

            override fun onServiceDisconnected(name: ComponentName?) = Unit
        }
        return try {
            withContext(Dispatchers.Main) { Shizuku.bindUserService(args, connection) }
            val service = withTimeout(15_000) { connected.await() }
            withContext(Dispatchers.IO) { service.trimCaches() }
        } finally {
            runCatching { Shizuku.unbindUserService(args, connection, true) }
        }
    }
}
