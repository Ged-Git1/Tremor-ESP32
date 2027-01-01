package com.tremoresp32.wear.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TremorTelemetryParserTest {

    @Test
    fun parseV81FourteenFieldCsv() {
        val sample = TremorTelemetryParser.parseCsv(
            "0.85,5.92,1,45,350,1,210,79.8,1,0,1,0,1,0\n"
        )
        assertNotNull(sample)
        sample!!
        assertEquals(0.85f, sample.tremorAcc, 0.001f)
        assertEquals(5.92f, sample.trackedHz, 0.001f)
        assertTrue(sample.locked)
        assertEquals(45, sample.emdMs)
        assertEquals(350, sample.intensityLimitUs)
        assertTrue(sample.triggering)
        assertEquals(210, sample.activePulseWidthUs)
        assertEquals(79.8f, sample.hvBusVolts, 0.01f)
        assertTrue(sample.armed)
        assertFalse(sample.fault)
        assertTrue(sample.neuromodMode)
        assertFalse(sample.standby)
        assertTrue(sample.paused)
        assertFalse(sample.suspended)
    }

    @Test
    fun parseLegacyTenFieldV6Csv() {
        val sample = TremorTelemetryParser.parseCsv(
            "0.42,6.10,1,45,300,0,0,80.1,1,0"
        )
        assertNotNull(sample)
        sample!!
        assertEquals(6.10f, sample.trackedHz, 0.001f)
        assertFalse(sample.neuromodMode)
        assertFalse(sample.paused)
        assertFalse(sample.suspended)
        assertEquals(-1, sample.battMv)
        assertEquals(-1, sample.battPct)
        assertEquals(0, sample.chgState)
    }

    @Test
    fun parseV82SeventeenFieldCsvWithBatteryAndCharging() {
        val sample = TremorTelemetryParser.parseCsv(
            "0.00,0.00,0,45,350,0,0,0.0,0,1,0,1,0,1,4120,94,1\n"
        )
        assertNotNull(sample)
        sample!!
        assertEquals(4120, sample.battMv)
        assertEquals(94, sample.battPct)
        assertEquals(1, sample.chgState)
        assertTrue(sample.hasBatteryGauge)
        assertTrue(sample.isCharging)
        assertTrue(sample.isUsbConnected)
        assertFalse(sample.isChargeFull)
    }

    @Test
    fun parseV82UsbChargingWithoutFuelGauge() {
        val sample = TremorTelemetryParser.parseCsv(
            "0.00,0.00,0,45,350,0,0,0.0,0,1,0,1,0,1,-1,-1,1\n"
        )
        assertNotNull(sample)
        sample!!
        assertFalse(sample.hasBatteryGauge)
        assertTrue(sample.isCharging)
        assertEquals(-1, sample.battPct)
        assertEquals(900, sample.sessionRemSec)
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
    }

    @Test
    fun parseV840TwentyFourFieldCsvWithTpnsFeatures() {
        val sample = TremorTelemetryParser.parseCsv(
            "0.55,6.00,1,45,250,1,180,79.4,1,0,1,0,0,0,4010,88,0,640,42.3,1.35,1,3,1,1\n"
        )
        assertNotNull(sample)
        sample!!
        assertEquals(42.3f, sample.gyroMag, 0.01f)
        assertEquals(1.35f, sample.bandPwr, 0.01f)
        assertEquals(1, sample.domAxis)
        assertEquals(3, sample.muxCh)
        assertEquals("ULN", sample.muxChannelName)
        assertTrue(sample.jitterOn)
        assertTrue(sample.adaptOn)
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
        assertFalse(sample.hasAdaptLive)
    }

    @Test
    fun parseV861ThirtyFieldCsvWithAdaptV2() {
        val sample = TremorTelemetryParser.parseCsv(
            "0.55,6.00,1,45,250,1,180,76.0,1,0,1,0,0,0,4010,88,0,640,42.3,1.35,1,2,1,1,1,1,1420,1,70,2\n"
        )
        assertNotNull(sample)
        sample!!
        assertTrue(sample.hasAdaptLive)
        assertEquals(70, sample.adaptPct)
        assertEquals(2, sample.adaptSt)
        assertEquals("DECAY", sample.adaptStateName)
    }

    @Test
    fun adaptStateLabelsAndClamping() {
        assertEquals("INIT", TelemetrySample.adaptStateLabel(0))
        assertEquals("ATTACK", TelemetrySample.adaptStateLabel(1))
        assertEquals("DECAY", TelemetrySample.adaptStateLabel(2))
        assertEquals("HOLD", TelemetrySample.adaptStateLabel(3))
        assertEquals("BACKOFF", TelemetrySample.adaptStateLabel(4))
        assertEquals("STEADY", TelemetrySample.adaptStateLabel(5))
        assertEquals("INIT", TelemetrySample.adaptStateLabel(99))

        val clamped = TremorTelemetryParser.parseCsv(
            "0.55,6.00,1,45,250,1,180,76.0,1,0,1,0,0,0,4010,88,0,640,42.3,1.35,1,2,1,1,1,1,1420,1,120,9\n"
        )!!
        assertTrue(clamped.hasAdaptLive)
        assertEquals(100, clamped.adaptPct)
        assertEquals(5, clamped.adaptSt)
        assertEquals("STEADY", clamped.adaptStateName)
    }
}
