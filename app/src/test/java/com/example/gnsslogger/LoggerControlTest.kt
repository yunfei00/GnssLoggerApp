package com.example.gnsslogger

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class LoggerControlTest {
    @Test
    fun deletionRequiresStoppedInactiveRun() {
        assertTrue(canDeleteTestRun("STOPPED", false))
        assertFalse(canDeleteTestRun("STARTED", false))
        assertFalse(canDeleteTestRun("STOPPING", false))
        assertFalse(canDeleteTestRun("STOPPED", true))
        assertFalse(canDeleteTestRun("INTERRUPTED", false))
    }

    @Test
    fun coldStartIsAnExplicitOptionalStartFlag() {
        assertTrue(validStartOptions(emptyList()))
        assertTrue(validStartOptions(listOf("status_only", "cold_start")))
        assertTrue(validStartOptions(listOf("nmea", "cold_start")))
        assertFalse(validStartOptions(listOf("cold_start", "cold_start")))
        assertFalse(validStartOptions(listOf("unknown")))
    }

    @Test
    fun acceptsOnlyCanonicalRunIds() {
        assertTrue(validId(UUID.randomUUID().toString()))
        assertFalse(validId("1-1-1-1-1"))
        assertFalse(validId("../../gnss"))
        assertFalse(validId("00000000-0000-0000-0000-000000000000/satellites.csv"))
    }
}
