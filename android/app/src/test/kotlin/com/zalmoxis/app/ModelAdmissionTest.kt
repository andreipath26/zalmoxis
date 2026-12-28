package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAdmissionTest {
    private fun snapshot(
        totalRamGb: Double = 8.0,
        availableRamMb: Long = 4096,
        thermalTier: ThermalTier = ThermalTier.NOMINAL,
    ) = DeviceSnapshot(
        totalRamGb = totalRamGb,
        availableRamMb = availableRamMb,
        lowMemory = false,
        batteryPercent = 80,
        isCharging = false,
        powerSaveMode = false,
        thermalTier = thermalTier,
    )

    @Test
    fun `catalog preflight is admissible and exposes a fit report`() {
        val entry = ModelCatalog.find("gemma-4-e2b-it")!!

        val report = ModelImportPreflight.inspect(entry, snapshot())

        assertTrue(report.admissible)
        assertTrue(report.fit.level != ModelFitLevel.DOES_NOT_FIT)
        assertEquals(entry.id, report.artifact.pinnedCatalogId)
        assertTrue(report.estimatedResidentMemoryBytes!! > entry.sizeBytes)
        assertTrue(report.candidateBackends.isNotEmpty())
    }

    @Test
    fun `preflight rejects low memory and gives a typed reason`() {
        val entry = ModelCatalog.find("gemma-4-e2b-it")!!

        val report = ModelImportPreflight.inspect(entry, snapshot(availableRamMb = 500))

        assertFalse(report.admissible)
        assertTrue(report.rejectionReasons.any { it.code == ModelPreflightRejection.LOW_MEMORY_PRESSURE })
        assertEquals(ModelFitLevel.DOES_NOT_FIT, report.fit.level)
    }

    @Test
    fun `advisor chooses a smaller compatible model over an oversized entry`() {
        val candidates = ModelFitAdvisor.rank(snapshot(availableRamMb = 2300))

        assertEquals("gemma3-1b-it", candidates.first().entry.id)
        assertTrue(candidates.first().preflight.admissible)
        assertTrue(candidates.first().fit.score >= candidates.last().fit.score)
    }

    @Test
    fun `critical thermal state is never presented as admissible`() {
        val entry = ModelCatalog.find("gemma3-1b-it")!!

        val report = ModelImportPreflight.inspect(entry, snapshot(thermalTier = ThermalTier.CRITICAL))

        assertFalse(report.admissible)
        assertTrue(report.rejectionReasons.any { it.code == ModelPreflightRejection.THERMAL_CRITICAL })
    }
}
