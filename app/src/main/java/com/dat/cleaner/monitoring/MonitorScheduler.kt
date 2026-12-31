package com.dat.cleaner.monitoring

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dat.cleaner.core.sanitizeInterval
import com.dat.cleaner.notification.Notifier
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class MonitorWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        StorageMonitor.scan(applicationContext)
        Notifier.afterScan(applicationContext)
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
}

object MonitorScheduler {
    private const val NAME = "storage-monitor"

    /**
     * 0 turns monitoring off. Android treats the interval as approximate: Doze and
     * manufacturer battery rules can delay a run.
     */
    fun schedule(context: Context, minutes: Long, replace: Boolean) {
        val work = WorkManager.getInstance(context)
        val interval = sanitizeInterval(minutes)
        if (interval == 0L) {
            work.cancelUniqueWork(NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<MonitorWorker>(interval, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        val policy = if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP
        work.enqueueUniquePeriodicWork(NAME, policy, request)
    }
}
