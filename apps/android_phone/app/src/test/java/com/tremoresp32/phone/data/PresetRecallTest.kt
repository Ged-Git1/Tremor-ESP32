package com.tremoresp32.phone.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetRecallTest {

    @Test
    fun recallPacketsRespectOrderingAndSizeLimits() {
        val preset = TremorPreset(
            name = "Gentle TPNS3",
            mode = "TPNS3",
            intensityUs = 210,
            emdMs = 55,
            neuroFreqHz = 12,
            fesPhaseDeg = 180,
            jitterOn = true,
            adaptOn = false,
            medUs = 210,
            radUs = 180,
            ulnUs = 130,
            hasRevE = true,
            targetCurrentMa = 6.5f,
            targetHvVolts = 76,
            openLeadGuard = true
        )

        val noHw = preset.buildRecallPackets(dacPresent = false, adcPresent = false)
        assertEquals(4, noHw.size)
        assertEquals("MODE,TPNS3;EMD,55;FREQ,12;PHASE,180", noHw[0])
        assertEquals("INT,180;INT_CH,MED,180;INT_CH,RAD,180;INT_CH,ULN,130", noHw[1])
        assertEquals("JITTER,1;ADAPT,0", noHw[2])
        assertFalse(noHw[2].contains("CURR,"))
        assertFalse(noHw[2].contains("HV,"))
        assertFalse(noHw[2].contains("OPENLEAD,"))
        assertEquals("GET", noHw[3])
        noHw.forEach { assertTrue("Packet too long: $it", it.length < 120) }

        val fullHw = preset.buildRecallPackets(dacPresent = true, adcPresent = true)
        assertEquals("JITTER,1;ADAPT,0;CURR,6.5;HV,76;OPENLEAD,1", fullHw[2])
        fullHw.forEach { assertTrue("Packet too long: $it", it.length < 120) }

        val fesPreset = preset.copy(mode = "FES", intensityUs = 450)
        val fesPackets = fesPreset.buildRecallPackets(dacPresent = false, adcPresent = false)
        assertTrue(fesPackets[1].startsWith("INT,450;"))

        val crPreset = preset.copy(mode = "TPNS_CR", intensityUs = 200, ulnUs = 150)
        val crPackets = crPreset.buildRecallPackets(dacPresent = false, adcPresent = false)
        assertTrue(crPackets[0].startsWith("MODE,TPNS_CR;"))
        assertEquals("INT,180;INT_CH,MED,180;INT_CH,RAD,180;INT_CH,ULN,150", crPackets[1])
    }
}
