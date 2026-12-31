package com.dat.cleaner

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dat.cleaner.cleaning.AutoClean
import com.dat.cleaner.cleaning.CleanScheduler
import com.dat.cleaner.cleaning.CleanVerifier
import com.dat.cleaner.cleaning.ShizukuCleaner
import com.dat.cleaner.cleaning.ShizukuState
import com.dat.cleaner.core.Intensity
import com.dat.cleaner.core.sanitizeInterval
import com.dat.cleaner.data.AppDatabase
import com.dat.cleaner.data.AppRecord
import com.dat.cleaner.data.CleanRecord
import com.dat.cleaner.data.ScanRecord
import com.dat.cleaner.monitoring.DeviceStorage
import com.dat.cleaner.monitoring.MonitorScheduler
import com.dat.cleaner.monitoring.StorageMonitor
import com.dat.cleaner.notification.Notifier
import com.dat.cleaner.notification.NotifyPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

data class UiState(
    val intensity: Intensity = Intensity.MEDIUM,
    val intervalMinutes: Long = 60,
    val hasUsageAccess: Boolean = false,
    val scanning: Boolean = false,
    val device: DeviceStorage? = null,
    val message: String? = null,
    val cleanResult: String? = null,
    val notify: NotifyPrefs = NotifyPrefs(),
    val notificationsAllowed: Boolean = true,
    val openClean: Boolean = false,
    val shizuku: ShizukuState = ShizukuState.NOT_INSTALLED,
    val autoClean: AutoClean = AutoClean(),
    val cleaningNow: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val dao = AppDatabase.get(app).dao()

    private val _state = MutableStateFlow(
        UiState(
            intensity = Intensity.entries.getOrElse(prefs.getInt("intensity", 1)) { Intensity.MEDIUM },
            intervalMinutes = prefs.getLong("interval", 60),
            notify = Notifier.load(app),
            autoClean = CleanScheduler.load(app),
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    val apps: StateFlow<List<AppRecord>> =
        dao.apps().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val lastScan: StateFlow<ScanRecord?> =
        dao.lastScan().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val cleans: StateFlow<List<CleanRecord>> =
        dao.cleans().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val scans: StateFlow<List<ScanRecord>> =
        dao.scansSince(System.currentTimeMillis() - 366L * 24 * 60 * 60 * 1000)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Shizuku may connect, stop or answer a permission request at any time.
    private val binderReceived = Shizuku.OnBinderReceivedListener { updateShizuku() }
    private val binderDead = Shizuku.OnBinderDeadListener { updateShizuku() }
    private val permissionResult = Shizuku.OnRequestPermissionResultListener { _, _ -> updateShizuku() }

    private fun updateShizuku() {
        _state.value = _state.value.copy(shizuku = ShizukuCleaner.state(getApplication()))
    }

    override fun onCleared() {
        Shizuku.removeBinderReceivedListener(binderReceived)
        Shizuku.removeBinderDeadListener(binderDead)
        Shizuku.removeRequestPermissionResultListener(permissionResult)
    }

    fun requestShizuku() {
        if (Shizuku.pingBinder()) Shizuku.requestPermission(1)
    }

    fun setAutoClean(value: AutoClean) {
        CleanScheduler.save(getApplication(), value)
        _state.value = _state.value.copy(autoClean = value)
    }

    fun cleanAll() {
        if (_state.value.cleaningNow) return
        _state.value = _state.value.copy(cleaningNow = true, cleanResult = null)
        viewModelScope.launch {
            val result = try {
                ShizukuCleaner.clean(getApplication()).let { "${it.title}. ${it.message}" }
            } catch (e: TimeoutCancellationException) {
                "Cleaning failed. Shizuku did not respond."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Cleaning failed. ${e.message ?: e.javaClass.simpleName}"
            }
            _state.value = _state.value.copy(cleaningNow = false, cleanResult = result)
        }
    }

    init {
        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionResult)
        MonitorScheduler.schedule(app, _state.value.intervalMinutes, replace = false)
    }

    private var lastRefresh = 0L

    /** Measures the app, then opens its Android settings page. */
    fun clean(app: AppRecord, open: (String) -> Unit) {
        viewModelScope.launch {
            _state.value = _state.value.copy(cleanResult = null)
            CleanVerifier.start(getApplication(), app.packageName, app.label)
            open(app.packageName)
        }
    }

    /** Called whenever the app comes back to the front. */
    fun onReturn() {
        updateShizuku()
        _state.value = _state.value.copy(notificationsAllowed = Notifier.allowed(getApplication()))
        viewModelScope.launch {
            val result = CleanVerifier.finish(getApplication())
            if (result != null) {
                _state.value = _state.value.copy(cleanResult = result)
                lastRefresh = 0 // rescan so the lists show the new size
            }
            refresh()
        }
    }

    private fun refresh() {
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

    fun setNotify(value: NotifyPrefs) {
        Notifier.save(getApplication(), value)
        _state.value = _state.value.copy(notify = value)
    }

    fun setOpenClean(open: Boolean) {
        _state.value = _state.value.copy(openClean = open)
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
