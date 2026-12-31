package com.dat.cleaner.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dat.cleaner.UiState
import com.dat.cleaner.notification.NotifyPrefs

@Composable
fun NotificationSettings(state: UiState, onChange: (NotifyPrefs) -> Unit, onOpenSettings: () -> Unit) {
    val prefs = state.notify
    Text("Notifications", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 12.dp))
    if (!state.notificationsAllowed) {
        Text("Notifications are blocked on this phone.")
        Button(onClick = onOpenSettings) { Text("Allow notifications") }
    }
    if (state.intervalMinutes == 0L) Text("Monitoring is off, so no notifications will be sent.")
    Toggle("App cache passes your knob limit", prefs.highCache) { onChange(prefs.copy(highCache = it)) }
    Toggle("Usage access is missing", prefs.accessNeeded) { onChange(prefs.copy(accessNeeded = it)) }
    Toggle("Automatic cleaning results", prefs.cleaning) { onChange(prefs.copy(cleaning = it)) }
    Toggle("Every completed check", prefs.scanDone) { onChange(prefs.copy(scanDone = it)) }
    Text("Alert when total cache passes")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0L to "Off", 1024L to "1 GB", 2048L to "2 GB", 5120L to "5 GB").forEach { (mb, label) ->
            FilterChip(
                selected = prefs.totalLimitMb == mb,
                onClick = { onChange(prefs.copy(totalLimitMb = mb)) },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
