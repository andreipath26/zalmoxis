package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceQualificationTest {

    @Test
    fun `8gb nominal device recommends gemma4 and allows full turn budget`() {
        val snapshot = DeviceSnapshot(
            totalRamGb = 8.0,
            availableRamMb = 3200,
            lowMemory = false,
            batteryPercent = 82,
            isCharging = false,
            powerSaveMode = false,
            thermalTier = ThermalTier.NOMINAL,
        )
        val budget = DeviceQualificationPolicy.evaluateBudget(snapshot)
        assertEquals(DeviceRamTier.RAM_8GB_PLUS, budget.ramTier)
        assertTrue(budget.allowHeavyInference)
        assertEquals(1024, budget.recommendedMaxTokens)
        assertEquals("gemma-4-e2b-it", budget.recommendedCatalogEntryId)
        assertNull(budget.warningReason)
    }

    @Test
    fun `6gb device recommends Gallery Gemma 3 1B and flags Gemma 4 incompatibility`() {
        val snapshot = DeviceSnapshot(
            totalRamGb = 6.0,
            availableRamMb = 2100,
            lowMemory = false,
            batteryPercent = 65,
            isCharging = false,
            powerSaveMode = false,
            thermalTier = ThermalTier.NOMINAL,
        )
        val budget = DeviceQualificationPolicy.evaluateBudget(snapshot)
        assertEquals(DeviceRamTier.RAM_6_TO_7GB, budget.ramTier)
        assertTrue(budget.allowHeavyInference)
        assertEquals("gemma3-1b-it", budget.recommendedCatalogEntryId)
        val gemma = ModelCatalog.find("gemma-4-e2b-it")!!
        assertFalse(DeviceQualificationPolicy.isModelCompatible(gemma, snapshot))
    }

    @Test
    fun `critical thermal or low uncharging battery pauses heavy inference`() {
        val thermalSnapshot = DeviceSnapshot(
            totalRamGb = 8.0,
            availableRamMb = 3000,
            lowMemory = false,
            batteryPercent = 70,
            isCharging = false,
            powerSaveMode = false,
            thermalTier = ThermalTier.CRITICAL,
        )
        val thermalBudget = DeviceQualificationPolicy.evaluateBudget(thermalSnapshot)
        assertFalse(thermalBudget.allowHeavyInference)
        assertEquals(0, thermalBudget.recommendedMaxTokens)

        val batterySnapshot = thermalSnapshot.copy(
            thermalTier = ThermalTier.NOMINAL,
            batteryPercent = 8,
            isCharging = false,
        )
        val batteryBudget = DeviceQualificationPolicy.evaluateBudget(batterySnapshot)
        assertFalse(batteryBudget.allowHeavyInference)
    }
}
