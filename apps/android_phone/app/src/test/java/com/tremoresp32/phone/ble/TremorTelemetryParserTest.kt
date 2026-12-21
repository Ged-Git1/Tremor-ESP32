package com.tremoresp32.phone.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TremorTelemetryParserTest {

    @Test
    fun parseAndSerializeCsvRow() {
        val sample = TremorTelemetryParser.parseCsv(
            "0.85,5.92,1,45,350,1,210,79.8,1,0,1,0,1,0\n"
        )
        assertNotNull(sample)
        sample!!
        assertEquals(0.85f, sample.tremorAcc, 0.001f)
        assertEquals(5.92f, sample.trackedHz, 0.001f)
        assertTrue(sample.locked)
        assertTrue(sample.neuromodMode)
        assertTrue(sample.paused)
        assertFalse(sample.suspended)

        val rowCols = sample.toCsvRow().split(',')
        val headerCols = TelemetrySample.CSV_HEADER.split(',')
        assertEquals(headerCols.size, rowCols.size)
        assertEquals(19, rowCols.size)
        assertEquals(-1, sample.battMv)
        assertEquals(-1, sample.battPct)
        assertEquals(0, sample.chgState)
        assertEquals(900, sample.sessionRemSec)
        assertEquals("15:00", sample.sessionRemainingFormatted)
    }

    @Test
    fun parseV82SeventeenFieldCsvWithBatteryAndCharging() {
        val sample = TremorTelemetryParser.parseCsv(
            "0.20,5.50,1,45,350,0,0,0.0,0,1,0,1,0,1,4190,100,2\n"
        )
        assertNotNull(sample)
        sample!!
        assertEquals(4190, sample.battMv)
        assertEquals(100, sample.battPct)
        assertEquals(2, sample.chgState)
        assertEquals(900, sample.sessionRemSec)
        assertTrue(sample.hasBatteryGauge)
        assertTrue(sample.isChargeFull)
        assertTrue(sample.isUsbConnected)
        assertTrue(sample.toCsvRow().endsWith(",4190,100,2,900"))
    }

    @Test
    fun parseV826EighteenFieldCsvWithSessionCountdown() {
        val sample = TremorTelemetryParser.parseCsv(
            "0.40,5.20,1,45,200,1,120,79.5,1,0,0,0,0,0,3980,82,0,125\n"
        )
        assertNotNull(sample)
        sample!!
        assertEquals(125, sample.sessionRemSec)
        assertEquals("02:05", sample.sessionRemainingFormatted)
        assertTrue(sample.toCsvRow().endsWith(",3980,82,0,125"))
    }
}
