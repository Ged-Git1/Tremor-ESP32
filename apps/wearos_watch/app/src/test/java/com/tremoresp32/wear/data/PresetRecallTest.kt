package com.tremoresp32.wear.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetRecallTest {

    @Test
    fun recallPacketsRespectOrderingAndSizeLimits() {
        val preset = TremorPreset(
            name = "Preset 1",
            mode = "TPNS_PHASE",
            intensityUs = 190,
            emdMs = 45,
            neuroFreqHz = 10,
            fesPhaseDeg = 270,
            jitterOn = false,
            adaptOn = true,
            medUs = 190,
            radUs = 160,
            ulnUs = 120,
            hasRevE = true,
            targetCurrentMa = 7.5f,
            targetHvVolts = 78,
            openLeadGuard = true
        )

        val noHw = preset.buildRecallPackets(dacPresent = false, adcPresent = false)
        assertEquals(4, noHw.size)
        assertEquals("MODE,TPNS_PHASE;EMD,45;FREQ,10;PHASE,270", noHw[0])
        assertEquals("INT,180;INT_CH,MED,180;INT_CH,RAD,160;INT_CH,ULN,120", noHw[1])
        assertEquals("JITTER,0;ADAPT,1", noHw[2])
        assertFalse(noHw[2].contains("CURR,"))
        assertEquals("GET", noHw[3])
        noHw.forEach { assertTrue("Packet too long: $it", it.length < 120) }

        val fullHw = preset.buildRecallPackets(dacPresent = true, adcPresent = true)
        assertEquals("JITTER,0;ADAPT,1;CURR,7.5;HV,78;OPENLEAD,1", fullHw[2])
        fullHw.forEach { assertTrue("Packet too long: $it", it.length < 120) }

        val fesPreset = preset.copy(mode = "FES", intensityUs = 450)
        val fesPackets = fesPreset.buildRecallPackets(dacPresent = false, adcPresent = false)
        assertTrue(fesPackets[1].startsWith("INT,450;"))
    }
}
