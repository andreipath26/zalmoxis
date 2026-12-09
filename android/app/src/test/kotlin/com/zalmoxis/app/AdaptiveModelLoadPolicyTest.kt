package com.zalmoxis.app

import org.junit.Assert.*
import org.junit.Test

class AdaptiveModelLoadPolicyTest {
    private val pixel = DeviceSnapshot(11.3, 1646, false, 74, false, false, ThermalTier.NOMINAL)
    private val gemma = 2588147712L

    @Test fun reportedPixelFailureUsesBoundedCpuInsteadOfFileSizeRejection() {
        val plan = AdaptiveModelLoadPolicy.plan(pixel, gemma, 8, true)
        assertEquals(listOf("CPU"), plan.backends)
        assertEquals(1024, plan.contextTokens)
        assertTrue(plan.reducedMemory)
    }

    @Test fun normalMemoryUsesGpuWithCpuFallback() {
        val plan = AdaptiveModelLoadPolicy.plan(pixel.copy(availableRamMb = 5000), gemma, 8, true)
        assertEquals(listOf("GPU", "CPU"), plan.backends)
        assertEquals(2048, plan.contextTokens)
    }

    @Test fun actualPressureAndIncompatibleDevicesAreRejected() {
        for (snapshot in listOf(pixel.copy(lowMemory = true), pixel.copy(availableRamMb = 600),
            pixel.copy(lowMemoryThresholdMb = 1700), pixel.copy(totalRamGb = 6.0),
            pixel.copy(thermalTier = ThermalTier.CRITICAL), pixel.copy(batteryPercent = 5),
            pixel.copy(availableRamMb = 0))) {
            assertThrows(IllegalStateException::class.java) {
                AdaptiveModelLoadPolicy.plan(snapshot, gemma, 8, true)
            }
        }
    }

    @Test fun oversizedImportedModelIsRejected() {
        assertThrows(IllegalStateException::class.java) {
            AdaptiveModelLoadPolicy.plan(pixel, 10L * 1024 * 1024 * 1024, null, false)
        }
    }

    @Test fun compactModelAndPowerSaverUseBoundedCpu() {
        assertEquals(listOf("CPU"), AdaptiveModelLoadPolicy.plan(
            pixel.copy(powerSaveMode = true), 1597922856L, 6, true).backends)
    }
}
