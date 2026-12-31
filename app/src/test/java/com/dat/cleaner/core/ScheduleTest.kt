package com.dat.cleaner.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduleTest {
    @Test
    fun waitsForTheNextTargetHour() {
        assertEquals(60, minutesUntil(1, 0, 2))
        assertEquals(23 * 60 + 30, minutesUntil(2, 30, 2))
        assertEquals(24 * 60, minutesUntil(2, 0, 2))
    }
}
