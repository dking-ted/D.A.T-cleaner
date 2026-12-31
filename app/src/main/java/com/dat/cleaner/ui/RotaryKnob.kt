package com.dat.cleaner.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import com.dat.cleaner.core.DIAL_START
import com.dat.cleaner.core.DIAL_SWEEP
import com.dat.cleaner.core.Intensity
import com.dat.cleaner.core.angleToPosition
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val dialColors = listOf(Color(0xFF22C55E), Color(0xFFFACC15), Color(0xFFF97316), Color(0xFFEF4444))

private fun dialColor(t: Float): Color {
    val scaled = t * (dialColors.size - 1)
    val index = scaled.toInt().coerceAtMost(dialColors.size - 2)
    return lerp(dialColors[index], dialColors[index + 1], scaled - index)
}

private fun pointOn(center: Offset, radius: Float, degrees: Float): Offset {
    val radians = Math.toRadians(degrees.toDouble())
    return Offset(center.x + radius * cos(radians).toFloat(), center.y + radius * sin(radians).toFloat())
}

@Composable
fun RotaryKnob(intensity: Intensity, onChange: (Intensity) -> Unit, modifier: Modifier = Modifier) {
    val position by animateFloatAsState(intensity.position, label = "knob")
    val currentOnChange by rememberUpdatedState(onChange)

    fun select(touch: Offset, width: Int, height: Int) {
        val degrees = Math.toDegrees(atan2(touch.y - height / 2f, touch.x - width / 2f).toDouble()).toFloat()
        currentOnChange(Intensity.fromPosition(angleToPosition(degrees)))
    }

    Canvas(
        modifier
            .semantics {
                contentDescription = "Cleaning intensity"
                stateDescription = intensity.label
                progressBarRangeInfo = ProgressBarRangeInfo(intensity.position, 0f..1f, 1)
                setProgress { currentOnChange(Intensity.fromPosition(it)); true }
            }
            .pointerInput(Unit) { detectTapGestures { select(it, size.width, size.height) } }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    select(change.position, size.width, size.height)
                }
            },
    ) {
        val radius = size.minDimension / 2
        val ticks = 27
        repeat(ticks) { i ->
            val t = i / (ticks - 1f)
            val angle = DIAL_START + t * DIAL_SWEEP
            drawLine(
                color = dialColor(t),
                start = pointOn(center, radius * 0.82f, angle),
                end = pointOn(center, radius * 0.96f, angle),
                strokeWidth = radius * 0.035f,
                cap = StrokeCap.Round,
            )
        }
        drawCircle(Color(0x22000000), radius * 0.68f, center + Offset(0f, radius * 0.05f))
        drawCircle(
            Brush.linearGradient(
                listOf(Color.White, Color(0xFFD9DEE7)),
                start = center - Offset(radius * 0.5f, radius * 0.5f),
                end = center + Offset(radius * 0.5f, radius * 0.5f),
            ),
            radius * 0.66f,
        )
        val angle = DIAL_START + position * DIAL_SWEEP
        drawLine(
            color = Color.White,
            start = pointOn(center, radius * 0.30f, angle),
            end = pointOn(center, radius * 0.55f, angle),
            strokeWidth = radius * 0.09f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = dialColor(position),
            start = pointOn(center, radius * 0.33f, angle),
            end = pointOn(center, radius * 0.52f, angle),
            strokeWidth = radius * 0.035f,
            cap = StrokeCap.Round,
        )
    }
}
