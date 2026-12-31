package com.dat.cleaner.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dat.cleaner.MainActivity
import com.dat.cleaner.R
import com.dat.cleaner.core.Intensity
import com.dat.cleaner.core.formatBytes
import com.dat.cleaner.core.newAlerts
import com.dat.cleaner.core.totalIsOver
import com.dat.cleaner.data.AppDatabase
import com.dat.cleaner.monitoring.StorageMonitor

data class NotifyPrefs(
    val highCache: Boolean = true,
    val scanDone: Boolean = false,
    val accessNeeded: Boolean = true,
    val totalLimitMb: Long = 0,
)

object Notifier {
    const val EXTRA_OPEN_CLEAN = "open_clean"

    private fun settings(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(context: Context): NotifyPrefs {
        val p = settings(context)
        return NotifyPrefs(
            highCache = p.getBoolean("notify_high", true),
            scanDone = p.getBoolean("notify_done", false),
            accessNeeded = p.getBoolean("notify_access", true),
            totalLimitMb = p.getLong("total_limit_mb", 0),
        )
    }

    fun save(context: Context, value: NotifyPrefs) {
        settings(context).edit()
            .putBoolean("notify_high", value.highCache)
            .putBoolean("notify_done", value.scanDone)
            .putBoolean("notify_access", value.accessNeeded)
            .putLong("total_limit_mb", value.totalLimitMb)
            .apply()
    }

    fun allowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Called after a background check only; on screen the user can already see the results. */
    suspend fun afterScan(context: Context) {
        if (!allowed(context)) return
        val wanted = load(context)
        val p = settings(context)

        if (!StorageMonitor.hasUsageAccess(context)) {
            // Say it once, until access is granted again.
            if (wanted.accessNeeded && !p.getBoolean("told_access", false)) {
                show(context, 1, "access", "Permission needed", "Allow Usage access so D.A.T can measure storage.", false)
                p.edit().putBoolean("told_access", true).apply()
            }
            return
        }

        val apps = AppDatabase.get(context).dao().appsNow()
        val limit = Intensity.entries.getOrElse(p.getInt("intensity", 1)) { Intensity.MEDIUM }.thresholdBytes
        val total = apps.sumOf { it.cacheBytes ?: 0 }
        val over = apps.filter { (it.cacheBytes ?: 0) > limit }
        val editor = p.edit().putBoolean("told_access", false)

        if (wanted.highCache) {
            val fresh = newAlerts(over.map { it.packageName }.toSet(), p.getStringSet("told_apps", null).orEmpty())
            if (fresh.isNotEmpty()) {
                val names = over.filter { it.packageName in fresh }
                    .sortedByDescending { it.cacheBytes }
                    .joinToString { "${it.label} ${formatBytes(it.cacheBytes ?: 0)}" }
                show(context, 2, "high", "High cache: ${fresh.size} app(s)", names, true)
            }
            editor.putStringSet("told_apps", over.map { it.packageName }.toSet())
        }

        val totalOver = totalIsOver(total, wanted.totalLimitMb)
        if (totalOver && !p.getBoolean("told_total", false)) {
            show(context, 3, "high", "Total cache is ${formatBytes(total)}", "Tap to review apps over your limit.", true)
        }
        editor.putBoolean("told_total", totalOver)

        if (wanted.scanDone) {
            show(context, 4, "done", "Storage checked", "${formatBytes(total)} of app cache found. Nothing was deleted.", false)
        }
        editor.apply()
    }

    private fun show(context: Context, id: Int, channel: String, title: String, text: String, openClean: Boolean) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val name = when (channel) {
            "high" -> "High cache"
            "access" -> "Permission needed"
            else -> "Monitoring completed"
        }
        manager.createNotificationChannel(NotificationChannel(channel, name, NotificationManager.IMPORTANCE_DEFAULT))
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_OPEN_CLEAN, openClean)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val tap = PendingIntent.getActivity(
            context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            id,
            NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build(),
        )
    }
}
