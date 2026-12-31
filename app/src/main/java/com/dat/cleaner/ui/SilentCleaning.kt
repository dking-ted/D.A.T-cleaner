package com.dat.cleaner.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dat.cleaner.UiState
import com.dat.cleaner.cleaning.AutoClean
import com.dat.cleaner.cleaning.ShizukuState

@Composable
fun SilentCleaning(state: UiState, onShizuku: () -> Unit, onChange: (AutoClean) -> Unit) {
    val auto = state.autoClean
    Text("Silent cleaning (optional)", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 12.dp))
    Text(state.shizuku.help)
    if (state.shizuku != ShizukuState.READY) {
        Button(onClick = onShizuku) {
            Text(
                when (state.shizuku) {
                    ShizukuState.NOT_INSTALLED -> "Get Shizuku"
                    ShizukuState.NEEDS_PERMISSION -> "Allow"
                    else -> "Open Shizuku"
                },
            )
        }
    }
    Text("Automatic cleaning. It clears all apps, and runs only if one is over your knob limit.")
    Choices(listOf(0 to "Off", 1 to "Daily", 3 to "Every 3 days", 7 to "Weekly"), auto.days) {
        onChange(auto.copy(days = it))
    }
    if (auto.days > 0) {
        Text("Preferred time (approximate)")
        Choices(listOf(2 to "2 am", 6 to "6 am", 12 to "12 noon", 18 to "6 pm", 22 to "10 pm"), auto.hour) {
            onChange(auto.copy(hour = it))
        }
    }
}

@Composable
private fun Choices(options: List<Pair<Int, String>>, selected: Int, onPick: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = selected == value, onClick = { onPick(value) }, label = { Text(label) })
        }
    }
}
