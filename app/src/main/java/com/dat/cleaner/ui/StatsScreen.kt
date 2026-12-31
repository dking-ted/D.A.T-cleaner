package com.dat.cleaner.ui

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dat.cleaner.UiState
import com.dat.cleaner.core.Period
import com.dat.cleaner.core.Point
import com.dat.cleaner.core.formatBytes
import com.dat.cleaner.core.summarize
import com.dat.cleaner.data.CleanRecord
import com.dat.cleaner.data.ScanRecord
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun Overview(state: UiState, cleans: List<CleanRecord>, scans: List<ScanRecord>, modifier: Modifier) {
    var period by rememberSaveable { mutableStateOf(Period.WEEK) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val today = LocalDate.now()
    val summary = remember(period, today, cleans, scans) {
        summarize(
            period,
            today,
            ZoneId.systemDefault(),
            cleans.map { Point(it.time, it.freedBytes) },
            scans.map { Point(it.time, it.cacheBytes) },
        )
    }

    Column(modifier.verticalScroll(rememberScrollState())) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Period.entries.forEach {
                FilterChip(selected = period == it, onClick = { period = it }, label = { Text(it.title) })
            }
        }

        Panel {
            Text("Total cache cleared")
            Text(formatBytes(summary.cleared), fontSize = 32.sp, fontWeight = FontWeight.Black)
            if (summary.previousCleared > 0) {
                val percent = (summary.cleared - summary.previousCleared) * 100 / summary.previousCleared
                Text("${if (percent >= 0) "+" else ""}$percent% vs previous ${period.title.lowercase()}", fontSize = 13.sp)
            }
            Bars(summary.buckets.map { it.label to it.clearedBytes }, period)
        }

        Panel {
            Text("App cache measured", fontWeight = FontWeight.Bold)
            val measured = summary.buckets.mapNotNull { it.cacheBytes }
            if (measured.isEmpty()) {
                Text("No measurements yet.")
            } else {
                val change = measured.last() - measured.first()
                val sign = if (change >= 0) "+" else "−"
                Text("Latest ${formatBytes(measured.last())} · change $sign${formatBytes(kotlin.math.abs(change))}")
                Bars(summary.buckets.map { it.label to (it.cacheBytes ?: 0) }, period)
            }
        }

        state.device?.let { device ->
            val free = if (device.totalBytes > 0) device.freeBytes.toFloat() / device.totalBytes else 0f
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(90.dp).padding(6.dp)) {
                        val ring = Stroke(width = 12.dp.toPx())
                        drawArc(Blue, 0f, 360f, false, style = ring)
                        drawArc(Color(0xFF22C55E), -90f, 360f * free, false, style = ring)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("Remaining storage")
                        Text(formatBytes(device.freeBytes), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text("${(free * 100).toInt()}% free")
                    }
                }
            }
        }

        Panel {
            Text("Cleaning history", fontWeight = FontWeight.Bold)
            if (cleans.isEmpty()) Text("Nothing yet. Tap CLEAR on the Home screen.")
            (if (showAll) cleans.take(100) else cleans.take(3)).forEach {
                val date = DateFormat.format("d MMM, HH:mm", it.time)
                val result = if (it.freedBytes > 0) "✓ ${formatBytes(it.freedBytes)}" else "No change"
                Text("$date · ${it.label} · $result", modifier = Modifier.padding(top = 8.dp))
                Text(it.method, fontSize = 12.sp, color = Color.Gray)
            }
            if (cleans.size > 3) {
                TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "Show less" else "View all") }
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun Bars(values: List<Pair<String, Long>>, period: Period) {
    val largest = values.maxOfOrNull { it.second } ?: 0
    Row(
        Modifier.fillMaxWidth().height(120.dp).padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        values.forEach { (_, bytes) ->
            val fraction = if (largest > 0) bytes.toFloat() / largest else 0f
            Box(
                Modifier.weight(1f)
                    .height((100 * fraction).dp)
                    .background(Blue, RoundedCornerShape(3.dp)),
            )
        }
    }
    // 30 day labels would not fit, so Month shows only its two ends.
    val labels = if (period == Period.MONTH) {
        listOf("${values.size} days ago", "Today")
    } else {
        values.map { it.first.take(if (period == Period.YEAR) 1 else 3) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        labels.forEach { Text(it, fontSize = 11.sp) }
    }
}
