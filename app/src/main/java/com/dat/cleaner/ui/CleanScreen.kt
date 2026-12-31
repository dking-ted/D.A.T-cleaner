package com.dat.cleaner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dat.cleaner.UiState
import com.dat.cleaner.cleaning.ShizukuState
import com.dat.cleaner.core.formatBytes
import com.dat.cleaner.data.AppRecord

@Composable
fun CleanScreen(
    state: UiState,
    apps: List<AppRecord>,
    modifier: Modifier,
    onClean: (AppRecord) -> Unit,
    onCleanAll: () -> Unit,
    onOpenStorage: () -> Unit,
    onDone: () -> Unit,
) {
    BackHandler(onBack = onDone)
    val limit = state.intensity.thresholdBytes
    val over = apps.filter { (it.cacheBytes ?: 0) > limit }.sortedByDescending { it.cacheBytes }

    LazyColumn(modifier) {
        item {
            TextButton(onClick = onDone) { Text("← Back") }
            Text("Clear cache", fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("1. Tap Clear.\n2. In Android, tap Storage, then Clear cache (not Clear data).\n3. Press Back until you return here.")
            state.cleanResult?.let { Text(it, color = Blue, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp)) }
            if (state.shizuku == ShizukuState.READY) {
                Button(
                    onClick = onCleanAll,
                    enabled = !state.cleaningNow && state.hasUsageAccess,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (state.cleaningNow) "Cleaning…" else "Clear all caches (Shizuku)") }
            }
            if (!state.hasUsageAccess) {
                Text("Grant Usage access on the Home screen first.")
            } else if (over.isEmpty()) {
                Text(
                    if (state.scanning) "Scanning…" else "No app cache is over ${formatBytes(limit)}.",
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        }
        items(over, key = { it.packageName }) { app ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.packageName)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.label, fontWeight = FontWeight.Bold)
                    Text("Cache ${formatBytes(app.cacheBytes ?: 0)}", fontSize = 13.sp)
                }
                Button(onClick = { onClean(app) }) { Text("Clear") }
            }
            HorizontalDivider()
        }
        item { TextButton(onClick = onOpenStorage) { Text("Open Android storage screen") } }
    }
}
