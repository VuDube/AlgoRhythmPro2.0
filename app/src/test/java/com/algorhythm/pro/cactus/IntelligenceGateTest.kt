package com.algorhythm.pro.cactus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntelligenceGateTest {

    @Test
    fun `available requires every condition`() {
        val full = IntelligenceSupport(
            abiSupported = true,
            weightsPresent = true,
            deviceCapable = true,
            featureEnabled = true
        )
        assertTrue(full.available)
        assertFalse(full.copy(abiSupported = false).available)
        assertFalse(full.copy(weightsPresent = false).available)
        assertFalse(full.copy(deviceCapable = false).available)
        assertFalse(full.copy(featureEnabled = false).available)
    }

    @Test
    fun `gate evaluation aggregates weights presence from asset list`() {
        val present = IntelligenceGate.evaluate(
            abiSupported = true,
            assetPaths = listOf("models/assistant.cact"),
            deviceCapable = true,
            featureEnabled = true
        )
        assertTrue(present.weightsPresent)
        val absent = IntelligenceGate.evaluate(
            abiSupported = true,
            assetPaths = emptyList(),
            deviceCapable = true,
            featureEnabled = true
        )
        assertFalse(absent.weightsPresent)
        assertFalse(absent.available)
    }
}
