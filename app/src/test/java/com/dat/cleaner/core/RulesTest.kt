package com.dat.cleaner.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RulesTest {
    @Test
    fun knobPositionsMapToIntensity() {
        Intensity.entries.forEach { assertEquals(it, Intensity.fromPosition(it.position)) }
    }

    @Test
    fun touchAnglesMapToDial() {
        assertEquals(0f, angleToPosition(135f), 0.001f)
        assertEquals(0.5f, angleToPosition(270f), 0.001f)
        assertEquals(1f, angleToPosition(45f), 0.001f)
        assertEquals(1f, angleToPosition(60f), 0.001f)
        assertEquals(0f, angleToPosition(120f), 0.001f)
    }

    @Test
    fun formatsSizes() {
        assertEquals("512 B", formatBytes(512))
        assertEquals("1.0 KB", formatBytes(1024))
        assertEquals("250.0 MB", formatBytes(250 * MB))
        assertEquals("1.5 GB", formatBytes(1536 * MB))
    }

    @Test
    fun cacheIsNotCountedAsData() {
        assertEquals(70, dataWithoutCache(100, 30))
        assertEquals(0, dataWithoutCache(10, 30))
    }

    @Test
    fun intervalsRespectAndroidMinimum() {
        assertEquals(0, sanitizeInterval(0))
        assertEquals(15, sanitizeInterval(5))
        assertEquals(60, sanitizeInterval(60))
    }
}
