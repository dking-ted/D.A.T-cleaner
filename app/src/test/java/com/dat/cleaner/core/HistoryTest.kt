package com.dat.cleaner.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryTest {
    private val today = LocalDate.of(2026, 12, 31)
    private fun at(date: LocalDate, hour: Int = 12) =
        date.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun weekAddsCleansAndKeepsLatestScan() {
        val cleans = listOf(Point(at(today), 10), Point(at(today), 5), Point(at(today.minusDays(7)), 100))
        val scans = listOf(Point(at(today, 9), 50), Point(at(today, 18), 70))
        val result = summarize(Period.WEEK, today, ZoneOffset.UTC, cleans, scans)
        assertEquals(7, result.buckets.size)
        assertEquals(15, result.cleared)
        assertEquals(100, result.previousCleared)
        assertEquals(70L, result.buckets.last().cacheBytes)
        assertNull(result.buckets.first().cacheBytes)
    }

    @Test
    fun yearGroupsByMonth() {
        val cleans = listOf(Point(at(LocalDate.of(2026, 1, 3)), 4), Point(at(LocalDate.of(2025, 12, 3)), 9))
        val result = summarize(Period.YEAR, today, ZoneOffset.UTC, cleans, emptyList())
        assertEquals(12, result.buckets.size)
        assertEquals("Jan", result.buckets.first().label)
        assertEquals(4, result.cleared)
        assertEquals(9, result.previousCleared)
    }
}
