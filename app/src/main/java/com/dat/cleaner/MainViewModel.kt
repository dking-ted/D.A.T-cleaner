package com.dat.cleaner

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dat.cleaner.core.Intensity
import com.dat.cleaner.core.sanitizeInterval
import com.dat.cleaner.data.AppDatabase
import com.dat.cleaner.data.AppRecord
import com.dat.cleaner.data.ScanRecord
import com.dat.cleaner.monitoring.DeviceStorage
import com.dat.cleaner.monitoring.MonitorScheduler
import com.dat.cleaner.monitoring.StorageMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class UiState(
    val intensity: Intensity = Intensity.MEDIUM,
    val intervalMinutes: Long = 60,
    val hasUsageAccess: Boolean = false,
    val scanning: Boolean = false,
    val device: DeviceStorage? = null,
    val message: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val dao = AppDatabase.get(app).dao()

    private val _state = MutableStateFlow(
        UiState(
            intensity = Intensity.entries.getOrElse(prefs.getInt("intensity", 1)) { Intensity.MEDIUM },
            intervalMinutes = prefs.getLong("interval", 60),
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    val apps: StateFlow<List<AppRecord>> =
        dao.apps().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val lastScan: StateFlow<ScanRecord?> =
        dao.lastScan().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        MonitorScheduler.schedule(app, _state.value.intervalMinutes, replace = false)
    }

    private var lastRefresh = 0L

    /** Called whenever the app comes back to the front, e.g. after granting access. */
    fun refresh() {
        if (_state.value.scanning) return
        val context = getApplication<Application>()
        // Avoid rescanning on every quick return, unless usage access has just changed.
        val access = StorageMonitor.hasUsageAccess(context)
        val now = SystemClock.elapsedRealtime()
        if (access == _state.value.hasUsageAccess && lastRefresh != 0L && now - lastRefresh < 60_000) return
        lastRefresh = now
        _state.value = _state.value.copy(
            scanning = true,
            hasUsageAccess = access,
            device = StorageMonitor.deviceStorage(context),
            message = null,
        )
        viewModelScope.launch {
            var error: String? = null
            try {
                StorageMonitor.scan(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Scan failed: ${e.message ?: e.javaClass.simpleName}"
            }
            _state.value = _state.value.copy(scanning = false, message = error)
        }
    }

    fun setIntensity(intensity: Intensity) {
        prefs.edit().putInt("intensity", intensity.ordinal).apply()
        _state.value = _state.value.copy(intensity = intensity)
    }

    fun setInterval(minutes: Long) {
        val value = sanitizeInterval(minutes)
        prefs.edit().putLong("interval", value).apply()
        _state.value = _state.value.copy(intervalMinutes = value)
        MonitorScheduler.schedule(getApplication(), value, replace = true)
    }
}
