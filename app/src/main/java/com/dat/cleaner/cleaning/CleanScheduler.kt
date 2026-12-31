package com.dat.cleaner.cleaning

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dat.cleaner.core.Intensity
import com.dat.cleaner.core.minutesUntil
import com.dat.cleaner.data.AppDatabase
import com.dat.cleaner.monitoring.StorageMonitor
import com.dat.cleaner.notification.Notifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** days = 0 means automatic cleaning is off. */
data class AutoClean(val days: Int = 0, val hour: Int = 2)

class CleanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        run()
        Result.success()
    } catch (e: TimeoutCancellationException) {
        Notifier.cleaning(applicationContext, "Cleaning failed", "Shizuku did not respond.")
        Result.failure()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Notifier.cleaning(applicationContext, "Cleaning failed", e.message ?: e.javaClass.simpleName)
        Result.failure()
    }

    private suspend fun run() {
        val context = applicationContext
        // Shizuku connects a moment after our process starts.
        var tries = 0
        while (ShizukuCleaner.state(context) != ShizukuState.READY && tries++ < 10) delay(500)
        val state = ShizukuCleaner.state(context)
        if (state != ShizukuState.READY) {
            Notifier.cleaning(context, "Cleaning skipped", state.help)
            return
        }
        // Only clean when at least one app is over the knob limit.
        StorageMonitor.scan(context)
        val saved = context.getSharedPreferences("settings", Context.MODE_PRIVATE).getInt("intensity", 1)
        val limit = Intensity.entries.getOrElse(saved) { Intensity.MEDIUM }.thresholdBytes
        val apps = AppDatabase.get(context).dao().appsNow()
        if (apps.none { (it.cacheBytes ?: 0) > limit }) return

        val outcome = ShizukuCleaner.clean(context)
        Notifier.cleaning(context, outcome.title, outcome.message)
    }
}

object CleanScheduler {
    private const val NAME = "auto-clean"

    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(context: Context) =
        AutoClean(prefs(context).getInt("clean_days", 0), prefs(context).getInt("clean_hour", 2))

    fun save(context: Context, value: AutoClean) {
        prefs(context).edit().putInt("clean_days", value.days).putInt("clean_hour", value.hour).apply()
        val work = WorkManager.getInstance(context)
        if (value.days == 0) {
            work.cancelUniqueWork(NAME)
            return
        }
        val now = LocalTime.now()
        val request = PeriodicWorkRequestBuilder<CleanWorker>(value.days.toLong(), TimeUnit.DAYS)
            .setInitialDelay(minutesUntil(now.hour, now.minute, value.hour), TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        // Start over so that a new preferred time takes effect.
        work.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
    }
}
