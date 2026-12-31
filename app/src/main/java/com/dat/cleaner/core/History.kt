package com.dat.cleaner.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Period(val title: String) { WEEK("Week"), MONTH("Month"), YEAR("Year") }

/** A value recorded at a moment in time (milliseconds). */
data class Point(val time: Long, val bytes: Long)

/** One bar. cacheBytes is null when nothing was measured in that day or month. */
data class Bucket(val label: String, val clearedBytes: Long, val cacheBytes: Long?)

data class Summary(val buckets: List<Bucket>, val cleared: Long, val previousCleared: Long)

/**
 * Week = last 7 days, Month = last 30 days, Year = last 12 calendar months.
 * Cleared amounts are added up; cache is the latest measurement in each bucket.
 */
fun summarize(period: Period, today: LocalDate, zone: ZoneId, cleans: List<Point>, scans: List<Point>): Summary {
    fun date(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()

    val monthly = period == Period.YEAR
    val count = when (period) {
        Period.WEEK -> 7
        Period.MONTH -> 30
        Period.YEAR -> 12
    }
    fun key(day: LocalDate): LocalDate = if (monthly) day.withDayOfMonth(1) else day
    fun back(steps: Int): LocalDate =
        if (monthly) key(today).minusMonths(steps.toLong()) else today.minusDays(steps.toLong())

    val pattern = when (period) {
        Period.WEEK -> "EEE"
        Period.MONTH -> "d"
        Period.YEAR -> "MMM"
    }
    val format = DateTimeFormatter.ofPattern(pattern, Locale.US)
    val clearedBy = cleans.groupBy { key(date(it.time)) }
    val scansBy = scans.groupBy { key(date(it.time)) }

    val buckets = (count - 1 downTo 0).map { steps ->
        val start = back(steps)
        Bucket(
            label = start.format(format),
            clearedBytes = clearedBy[start]?.sumOf { it.bytes } ?: 0,
            cacheBytes = scansBy[start]?.maxByOrNull { it.time }?.bytes,
        )
    }
    val previous = (count until count * 2).sumOf { steps -> clearedBy[back(steps)]?.sumOf { it.bytes } ?: 0L }
    return Summary(buckets, buckets.sumOf { it.clearedBytes }, previous)
}
