package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AdaptiveModelLoadPolicyTest {
    private val pixel = DeviceSnapshot(11.3, 1646, false, 74, false, false, ThermalTier.NOMINAL)
    private val gemma = 2_588_147_712L
    private val qwen = 1_597_922_856L

    @Before
    fun resetBreakerAndHooks() {
        AdaptiveModelLoadPolicy.ModelLoadCircuitBreaker.reset()
        AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.clearHooksForTesting()
    }

    @Test
    fun reportedPixelFailureUsesBoundedCpuInsteadOfFileSizeRejection() {
        val plan = AdaptiveModelLoadPolicy.plan(pixel, gemma, 8, true)
        assertEquals(listOf("CPU"), plan.backends)
        assertEquals(1024, plan.contextTokens)
        assertEquals(2, plan.threadCount)
        assertTrue(plan.reducedMemory)
        assertEquals("litertlm", plan.modelFormat)
    }

    @Test
    fun normalMemoryUsesGpuWithCpuFallback() {
        val plan = AdaptiveModelLoadPolicy.plan(pixel.copy(availableRamMb = 5000), gemma, 8, true)
        assertEquals(listOf("GPU", "CPU"), plan.backends)
        assertEquals(2048, plan.contextTokens)
        assertEquals(4, plan.threadCount)
        assertFalse(plan.reducedMemory)
    }

    @Test
    fun actualPressureAndIncompatibleDevicesAreRejectedWithActionableFallback() {
        for (snapshot in listOf(
            pixel.copy(lowMemory = true),
            pixel.copy(availableRamMb = 600),
            pixel.copy(lowMemoryThresholdMb = 1700),
            pixel.copy(totalRamGb = 6.0),
            pixel.copy(thermalTier = ThermalTier.CRITICAL),
            pixel.copy(batteryPercent = 5),
            pixel.copy(availableRamMb = 0),
        )) {
            val ex = assertThrows(IllegalStateException::class.java) {
                AdaptiveModelLoadPolicy.plan(snapshot, gemma, 8, true)
            }
            assertTrue(ex.message.orEmpty().isNotBlank())
        }
    }

    @Test
    fun recommendsSmallerCompatibleModelWhenLargerModelFailsUnderPixelMemoryPressure() {
        val fallback = AdaptiveModelLoadPolicy.recommendSmallerModel(pixel, gemma)
        assertNotNull(fallback)
        assertEquals("qwen2.5-1.5b-instruct", fallback!!.id)

        val message = AdaptiveModelLoadPolicy.formatLoadFailureMessage(
            "Local CPU initialization ran out of memory.",
            pixel,
            gemma,
        )
        assertTrue(message.contains("Qwen 2.5 1.5B Instruct"))
    }

    @Test
    fun circuitBreakerStopsRepeatedOomAllocationLoopsUntilHeadroomRecovers() {
        val modelKey = "/data/models/gemma-4-E2B-it.litertlm:$gemma"
        AdaptiveModelLoadPolicy.ModelLoadCircuitBreaker.checkAllowed(modelKey, pixel, gemma, nowMs = 1_000L)
        AdaptiveModelLoadPolicy.ModelLoadCircuitBreaker.recordFailure(modelKey, pixel.availableRamMb, nowMs = 1_000L)
        AdaptiveModelLoadPolicy.ModelLoadCircuitBreaker.checkAllowed(modelKey, pixel, gemma, nowMs = 2_000L)
        AdaptiveModelLoadPolicy.ModelLoadCircuitBreaker.recordFailure(modelKey, pixel.availableRamMb, nowMs = 2_000L)

        // Third immediate attempt under unchanged RAM must fail fast without retrying allocation
        val blockedEx = assertThrows(IllegalStateException::class.java) {
            AdaptiveModelLoadPolicy.ModelLoadCircuitBreaker.checkAllowed(modelKey, pixel, gemma, nowMs = 5_000L)
        }
        assertTrue(blockedEx.message.orEmpty().contains("Paused repeated load attempts"))
        assertTrue(blockedEx.message.orEmpty().contains("Qwen 2.5 1.5B Instruct"))

        val diag = AdaptiveModelLoadPolicy.diagnose(
            snapshot = pixel,
            modelBytes = gemma,
            catalogMinimumGb = 8,
            gpuEligible = true,
            modelKey = modelKey,
            priorResourcesReleased = true,
            nowMs = 5_000L,
        )
        assertTrue(diag.blockedByCircuitBreaker)
        assertEquals(2, diag.failureCount)
        assertEquals("qwen2.5-1.5b-instruct", diag.recommendedFallbackId)

        // Substantial headroom recovery unblocks retry (or process recreation cleanly resets state)
        val recoveredSnapshot = pixel.copy(availableRamMb = pixel.availableRamMb + 700L)
        AdaptiveModelLoadPolicy.ModelLoadCircuitBreaker.checkAllowed(modelKey, recoveredSnapshot, gemma, nowMs = 6_000L)
    }

    @Test
    fun trimMemoryClassifiesSeverityAndReleasesPriorEnginesAndCompetingVoiceCaches() {
        var auxReleased = 0
        var runtimeReleased = 0
        AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.registerAuxiliaryReleaser { auxReleased++ }
        AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.registerRuntimeReleaser { runtimeReleased++ }

        assertEquals(
            AdaptiveModelLoadPolicy.TrimAction.NONE,
            AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.handleTrimMemory(AdaptiveModelLoadPolicy.TRIM_RUNNING_MODERATE),
        )
        assertEquals(0, auxReleased)
        assertEquals(0, runtimeReleased)

        assertEquals(
            AdaptiveModelLoadPolicy.TrimAction.RELEASE_AUXILIARY_CACHES,
            AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.handleTrimMemory(AdaptiveModelLoadPolicy.TRIM_RUNNING_LOW),
        )
        assertEquals(1, auxReleased)
        assertEquals(0, runtimeReleased)

        assertEquals(
            AdaptiveModelLoadPolicy.TrimAction.RELEASE_ALL_RUNTIMES,
            AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.handleTrimMemory(AdaptiveModelLoadPolicy.TRIM_RUNNING_CRITICAL),
        )
        assertEquals(2, auxReleased)
        assertEquals(1, runtimeReleased)

        AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.releaseAllBeforeModelLoad()
        assertEquals(3, auxReleased)
        assertEquals(2, runtimeReleased)
    }

    @Test
    fun oversizedImportedModelIsRejectedAndReturnsNullRecommendationIfEverythingTooBig() {
        assertThrows(IllegalStateException::class.java) {
            AdaptiveModelLoadPolicy.plan(pixel, 10L * 1024 * 1024 * 1024, null, false)
        }
        assertNull(AdaptiveModelLoadPolicy.recommendSmallerModel(pixel, 100_000_000L))
    }

    @Test
    fun compactModelPowerSaverAndGgufFormatHeadroomUseBoundedCpu() {
        val qwenPlan = AdaptiveModelLoadPolicy.plan(
            pixel.copy(powerSaveMode = true),
            qwen,
            6,
            true,
        )
        assertEquals(listOf("CPU"), qwenPlan.backends)
        assertTrue(qwenPlan.reducedMemory)

        // GGUF requires slightly less extra overhead than LiteRT-LM (640 vs 768 MB)
        val ggufPlan = AdaptiveModelLoadPolicy.plan(
            pixel.copy(availableRamMb = 1524 + 700),
            qwen,
            null,
            false,
            modelFormat = "gguf",
            availableProcessors = 8,
        )
        assertEquals("gguf", ggufPlan.modelFormat)
        assertFalse(ggufPlan.reducedMemory)
        assertEquals(2048, ggufPlan.contextTokens)
        assertEquals(4, ggufPlan.threadCount)
    }
}
