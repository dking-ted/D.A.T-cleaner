package com.dat.cleaner.ui

import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dat.cleaner.MainViewModel
import com.dat.cleaner.UiState
import com.dat.cleaner.core.dataWithoutCache
import com.dat.cleaner.core.formatBytes
import com.dat.cleaner.data.AppRecord
import com.dat.cleaner.data.ScanRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val Blue = Color(0xFF0A84FF)

private enum class Tab(val title: String) { HOME("Home"), STATS("Stats"), MORE("More") }

private enum class Sort(val title: String) {
    MOST_CACHE("Most cache"),
    CLEANED("Recently cleaned"),
    LEAST_CACHE("Least cache"),
    NAME("Name"),
}

@Composable
fun AppScreen(
    model: MainViewModel,
    onShizuku: () -> Unit,
    onNotificationSettings: () -> Unit,
    onGrantAccess: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenApp: (String) -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val apps by model.apps.collectAsStateWithLifecycle()
    val scan by model.lastScan.collectAsStateWithLifecycle()
    val cleans by model.cleans.collectAsStateWithLifecycle()
    val scans by model.scans.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var cleaning by rememberSaveable { mutableStateOf(false) }
    var showApps by rememberSaveable { mutableStateOf(false) }
    // Only attempts that really freed something count as a cleaning.
    val lastCleaned = remember(cleans) {
        cleans.filter { it.freedBytes > 0 }.groupBy { it.packageName }.mapValues { e -> e.value.maxOf { it.time } }
    }

    LaunchedEffect(state.openClean) {
        if (state.openClean) {
            cleaning = true
            model.setOpenClean(false)
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                Tab.entries.forEach { item ->
                    val icon = when (item) {
                        Tab.HOME -> Icons.Filled.Home
                        Tab.STATS -> Icons.AutoMirrored.Filled.List
                        Tab.MORE -> Icons.Filled.MoreVert
                    }
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item; cleaning = false },
                        icon = { Icon(icon, contentDescription = null) },
                        label = { Text(item.title) },
                    )
                }
            }
        },
    ) { padding ->
        val content = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)
        if (cleaning) {
            CleanScreen(state, apps, content, { model.clean(it, onOpenApp) }, model::cleanAll, onOpenStorage) { cleaning = false }
        } else {
            when (tab) {
                Tab.HOME -> Home(state, apps, content, model, onGrantAccess) { cleaning = true }
                Tab.STATS -> Column(content) {
                    Text("Stats", fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !showApps, onClick = { showApps = false }, label = { Text("Overview") })
                        FilterChip(selected = showApps, onClick = { showApps = true }, label = { Text("Apps") })
                    }
                    if (showApps) {
                        Stats(state, apps, scan, lastCleaned, Modifier.weight(1f), onGrantAccess) {
                            model.clean(it, onOpenApp)
                        }
                    } else {
                        Overview(state, cleans, scans, Modifier.weight(1f))
                    }
                }
                Tab.MORE -> More(state, content, model, onShizuku, onNotificationSettings)
            }
        }
    }
}

@Composable
private fun AccessCard(onGrantAccess: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Usage access needed", fontWeight = FontWeight.Bold)
            Text("Android hides other apps' storage sizes until you allow it.")
            Spacer(Modifier.height(8.dp))
            Button(onClick = onGrantAccess) { Text("Open settings") }
        }
    }
}

@Composable
private fun Home(
    state: UiState,
    apps: List<AppRecord>,
    modifier: Modifier,
    model: MainViewModel,
    onGrantAccess: () -> Unit,
    onClear: () -> Unit,
) {
    Column(modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(16.dp))
        Text("D.A.T", color = Blue, fontSize = 40.sp, fontWeight = FontWeight.Black)
        Text("CLEANER", color = Blue, letterSpacing = 8.sp, fontWeight = FontWeight.Bold)
        if (!state.hasUsageAccess) AccessCard(onGrantAccess)

        RotaryKnob(state.intensity, model::setIntensity, Modifier.size(280.dp))
        val limit = state.intensity.thresholdBytes
        Text("${state.intensity.label}: flags caches over ${formatBytes(limit)}")
        val over = apps.count { (it.cacheBytes ?: 0) > limit }
        Text(
            if (state.scanning) "Scanning…" else "$over apps over this limit",
            color = Blue,
            modifier = Modifier.clickable(onClick = onClear).padding(12.dp),
        )

        Button(onClick = onClear, modifier = Modifier.fillMaxWidth().height(60.dp)) {
            Text("CLEAR", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Text("You confirm each app in Android. D.A.T checks what was really cleared.", fontSize = 12.sp, color = Color.Gray)
        state.cleanResult?.let { Text(it, color = Blue) }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        state.device?.let { device ->
            val used = device.totalBytes - device.freeBytes
            val fraction = if (device.totalBytes > 0) used.toFloat() / device.totalBytes else 0f
            Card(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Storage used ${(fraction * 100).toInt()}%", fontWeight = FontWeight.Bold)
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    Text("${formatBytes(used)} of ${formatBytes(device.totalBytes)} · ${formatBytes(device.freeBytes)} free")
                }
            }
        }
    }
}

@Composable
private fun Stats(
    state: UiState,
    apps: List<AppRecord>,
    scan: ScanRecord?,
    lastCleaned: Map<String, Long>,
    modifier: Modifier,
    onGrantAccess: () -> Unit,
    onClean: (AppRecord) -> Unit,
) {
    var sort by rememberSaveable { mutableStateOf(Sort.MOST_CACHE) }
    val sorted = remember(apps, sort, lastCleaned) {
        when (sort) {
            Sort.MOST_CACHE -> apps.sortedByDescending { it.cacheBytes ?: -1 }
            Sort.CLEANED -> apps.sortedByDescending { lastCleaned[it.packageName] ?: 0 }
            Sort.LEAST_CACHE -> apps.sortedBy { it.cacheBytes ?: Long.MAX_VALUE }
            Sort.NAME -> apps.sortedBy { it.label.lowercase() }
        }
    }
    val largest = remember(apps) { apps.maxOfOrNull { it.cacheBytes ?: 0 } ?: 0 }

    LazyColumn(modifier) {
        item {
            if (!state.hasUsageAccess) AccessCard(onGrantAccess)
            if (scan != null && scan.measuredCount > 0) {
                Text("Total app cache: ${formatBytes(scan.cacheBytes)}", fontWeight = FontWeight.Bold)
                Text("Total app storage: ${formatBytes(scan.totalBytes)}")
                Text("Measured ${scan.measuredCount} of ${scan.appCount} apps, ${ago(scan.time)}")
            } else {
                Text("Cache totals unavailable")
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Sort.entries.forEach {
                    FilterChip(selected = sort == it, onClick = { sort = it }, label = { Text(it.title) })
                }
            }
        }
        items(sorted, key = { it.packageName }) { app ->
            AppRow(app, largest, state.intensity.thresholdBytes, lastCleaned[app.packageName]) { onClean(app) }
            HorizontalDivider()
        }
    }
}

@Composable
private fun AppRow(app: AppRecord, largestCache: Long, limit: Long, cleaned: Long?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
        AppIcon(app.packageName)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, fontWeight = FontWeight.Bold)
            Text(app.packageName, fontSize = 12.sp, color = Color.Gray)
            val cache = app.cacheBytes
            val data = app.dataBytes
            val code = app.appBytes
            if (cache == null || data == null || code == null) {
                Text("Status: sizes unavailable", fontSize = 13.sp)
            } else {
                Text("Cache ${formatBytes(cache)} · Data ${formatBytes(dataWithoutCache(data, cache))}", fontSize = 13.sp)
                Text("Total ${formatBytes(code + data)}", fontSize = 13.sp)
                val change = app.previousCacheBytes?.let { cache - it } ?: 0
                if (change != 0L) {
                    val sign = if (change > 0) "+" else "−"
                    Text("Cache change: $sign${formatBytes(kotlin.math.abs(change))}", fontSize = 13.sp)
                }
                if (largestCache > 0) {
                    LinearProgressIndicator(
                        progress = { cache.toFloat() / largestCache },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    )
                }
                Text(
                    if (cache > limit) "Status: monitored · over your limit" else "Status: monitored · under your limit",
                    fontSize = 13.sp,
                    color = if (cache > limit) Color(0xFFDC2626) else Color.Gray,
                )
            }
            Text("Checked ${ago(app.lastMonitored)} · Last cleaned: ${cleaned?.let { ago(it) } ?: "never by D.A.T"}", fontSize = 12.sp, color = Color.Gray)
        }
    }
}

@Composable
internal fun AppIcon(packageName: String) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96).asImageBitmap()
            }.getOrNull()
        }
    }
    Column(Modifier.size(40.dp)) {
        icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(40.dp)) }
    }
}

private val intervals = listOf(
    0L to "Off", 15L to "15 min", 30L to "30 min", 60L to "1 hour", 180L to "3 hours",
    360L to "6 hours", 720L to "12 hours", 1440L to "24 hours",
)

@Composable
private fun More(state: UiState, modifier: Modifier, model: MainViewModel, onShizuku: () -> Unit, onNotificationSettings: () -> Unit) {
    var custom by rememberSaveable { mutableStateOf("") }
    Column(modifier.verticalScroll(rememberScrollState())) {
        Text("Monitoring", fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 12.dp))
        Text("Android may delay checks to save battery, so times are approximate.")
        intervals.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (minutes, label) ->
                    FilterChip(
                        selected = state.intervalMinutes == minutes,
                        onClick = { model.setInterval(minutes) },
                        label = { Text(label) },
                    )
                }
            }
        }
        OutlinedTextField(
            value = custom,
            onValueChange = { text -> custom = text.filter(Char::isDigit).take(5) },
            label = { Text("Custom minutes (15 or more)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        Button(
            enabled = (custom.toLongOrNull() ?: 0) >= 15,
            onClick = { model.setInterval(custom.toLong()) },
        ) { Text("Use custom schedule") }
        val current = if (state.intervalMinutes == 0L) "off" else "about every ${state.intervalMinutes} minutes"
        Text("Background monitoring is $current.", modifier = Modifier.padding(vertical = 12.dp))
        SilentCleaning(state, onShizuku, model::setAutoClean)
        NotificationSettings(state, model::setNotify, onNotificationSettings)
    }
}

private fun ago(time: Long): String =
    DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
