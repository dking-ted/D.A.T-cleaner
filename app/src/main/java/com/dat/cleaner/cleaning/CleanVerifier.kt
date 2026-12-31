package com.dat.cleaner.cleaning

import android.content.Context
import com.dat.cleaner.core.formatBytes
import com.dat.cleaner.data.AppDatabase
import com.dat.cleaner.data.CleanRecord
import com.dat.cleaner.monitoring.StorageMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The user clears the cache in Android's own screen. We measure the app before and
 * after, and only record what Android reports as actually gone.
 */
object CleanVerifier {
    private const val METHOD = "Manual (Android settings)"
    private const val EXPIRY = 30 * 60 * 1000L

    private fun prefs(context: Context) = context.getSharedPreferences("pending_clean", Context.MODE_PRIVATE)

    /** Saved to disk because Android may close D.A.T while Settings is open. */
    suspend fun start(context: Context, packageName: String, label: String) = withContext(Dispatchers.IO) {
        val before = StorageMonitor.cacheOf(context, packageName)
        val editor = prefs(context).edit().clear()
        if (before != null) {
            editor.putString("package", packageName)
                .putString("label", label)
                .putLong("before", before)
                .putLong("time", System.currentTimeMillis())
        }
        editor.commit()
    }

    /** Returns a message to show, or null if nothing was waiting to be checked. */
    suspend fun finish(context: Context): String? = withContext(Dispatchers.IO) {
        val saved = prefs(context)
        val packageName = saved.getString("package", null) ?: return@withContext null
        val label = saved.getString("label", null) ?: packageName
        val before = saved.getLong("before", 0)
        val started = saved.getLong("time", 0)
        saved.edit().clear().commit()
        if (System.currentTimeMillis() - started > EXPIRY) return@withContext null

        delay(800) // give Android a moment to update its figures
        val after = StorageMonitor.cacheOf(context, packageName)
            ?: return@withContext "$label: could not check the result."
        val freed = (before - after).coerceAtLeast(0)
        AppDatabase.get(context).dao().addClean(
            CleanRecord(
                time = System.currentTimeMillis(),
                packageName = packageName,
                label = label,
                freedBytes = freed,
                method = METHOD,
            ),
        )
        if (freed > 0) "$label: ${formatBytes(freed)} cleared." else "$label: no change in cache."
    }
}
