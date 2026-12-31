package com.dat.cleaner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertsTest {
    @Test
    fun onlyNewAppsAlert() {
        assertEquals(setOf("b"), newAlerts(setOf("a", "b"), setOf("a", "c")))
        assertTrue(newAlerts(setOf("a"), setOf("a")).isEmpty())
    }

    @Test
    fun totalAlertCanBeOff() {
        assertFalse(totalIsOver(5000 * MB, 0))
        assertFalse(totalIsOver(1024 * MB, 1024))
        assertTrue(totalIsOver(1025 * MB, 1024))
    }
}
