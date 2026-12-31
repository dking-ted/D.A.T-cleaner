package com.dat.cleaner.core

import java.util.Locale

/** Pure logic with no Android imports, so it can be unit tested on any JVM. */

const val MB = 1024L * 1024L

/** The knob's three positions. Each sets the cache size above which an app is flagged. */
enum class Intensity(val label: String, val thresholdBytes: Long) {
    LIGHT("Light", 100 * MB),
    MEDIUM("Medium", 250 * MB),
    DEEP("Deep", 500 * MB);

    /** Knob position from 0 (left, green) to 1 (right, red). */
    val position: Float get() = ordinal / (entries.size - 1f)

    companion object {
        fun fromPosition(position: Float): Intensity = when {
            position < 0.25f -> LIGHT
            position < 0.75f -> MEDIUM
            else -> DEEP
        }
    }
}

/** The dial covers 270 degrees, from bottom-left (135) clockwise to bottom-right (45). */
const val DIAL_START = 135f
const val DIAL_SWEEP = 270f

/** Converts a touch angle in screen degrees (0 = right, clockwise) to a 0..1 knob position. */
fun angleToPosition(degrees: Float): Float {
    val fromStart = ((degrees - DIAL_START) % 360f + 360f) % 360f
    return when {
        fromStart <= DIAL_SWEEP -> fromStart / DIAL_SWEEP
        // In the gap at the bottom: snap to the nearer end.
        fromStart < DIAL_SWEEP + (360f - DIAL_SWEEP) / 2 -> 1f
        else -> 0f
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes / 1024.0
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return String.format(Locale.US, "%.1f %s", value, units[unit])
}

/** Android counts cache inside data, so subtract it to avoid showing it twice. */
fun dataWithoutCache(dataBytes: Long, cacheBytes: Long): Long = (dataBytes - cacheBytes).coerceAtLeast(0)

/** Android will not run periodic work more often than every 15 minutes. */
const val MIN_INTERVAL_MINUTES = 15L

fun sanitizeInterval(minutes: Long): Long =
    if (minutes <= 0) 0 else minutes.coerceAtLeast(MIN_INTERVAL_MINUTES)
