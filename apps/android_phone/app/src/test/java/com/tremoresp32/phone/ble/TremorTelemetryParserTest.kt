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
        assertEquals(30, rowCols.size)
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
        assertTrue(sample.toCsvRow().endsWith(",4190,100,2,900,0.0,0.00,2,0,0,0,0,0,0,1,"))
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
        assertTrue(sample.toCsvRow().endsWith(",3980,82,0,125,0.0,0.00,2,0,0,0,0,0,0,1,"))
    }

    @Test
    fun parseV840TwentyFourFieldCsvWithTpnsFeatures() {
        val sample = TremorTelemetryParser.parseCsv(
            "0.55,6.00,1,45,250,1,180,79.4,1,0,1,0,0,0,4010,88,0,640,42.3,1.35,1,2,1,1\n"
        )
        assertNotNull(sample)
        sample!!
        assertEquals(42.3f, sample.gyroMag, 0.01f)
        assertEquals(1.35f, sample.bandPwr, 0.01f)
        assertEquals(1, sample.domAxis)
        assertEquals(2, sample.muxCh)
        assertEquals("RAD", sample.muxChannelName)
        assertTrue(sample.jitterOn)
        assertTrue(sample.adaptOn)

        val stamped = sample.copy(deviceId = "A4F2")
        assertTrue(stamped.toCsvRow().endsWith(",0,0,0,1,A4F2"))
    }

    @Test
    fun parseV860TwentyEightFieldCsvWithRevEHardware() {
        val sample = TremorTelemetryParser.parseCsv(
            "0.55,6.00,1,45,250,1,180,76.0,1,0,1,0,0,0,4010,88,0,640,42.3,1.35,1,2,1,1,1,1,1420,0\n"
        )
        assertNotNull(sample)
        sample!!
        assertTrue(sample.dacPresent)
        assertTrue(sample.adcPresent)
        assertEquals(1420, sample.senseTapMv)
        assertFalse(sample.contactOk)
        val stamped = sample.copy(deviceId = "E123")
        assertTrue(stamped.toCsvRow().endsWith(",1,1,1420,0,E123"))
    }
}
