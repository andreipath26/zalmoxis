package com.zalmoxis.app

import com.zalmoxis.app.expansion.NativeRuntimeBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeRuntimeHardeningTest {

    @Test
    fun nativeRuntimeBridgeRequiresActualJniInitializationNotJustSoFilePresence() {
        // Presence of libzalmoxis_gguf.so without JNI init must report readyForInference = false
        val uninitialized = NativeRuntimeBridge.inspect(
            supportedAbis = listOf("arm64-v8a"),
            nativeLibraryDirFiles = setOf("libzalmoxis_gguf.so"),
            runtimeInitialized = false,
        )
        assertEquals("libzalmoxis_gguf.so", uninitialized.expectedLibraryName)
        assertTrue(uninitialized.libraryFound)
        assertFalse(uninitialized.readyForInference)
        assertTrue(uninitialized.diagnosticMessage.contains("Not verified"))

        // Incompatible ABI must fail closed even if runtimeInitialized flag is true
        val wrongAbi = NativeRuntimeBridge.inspect(
            supportedAbis = listOf("armeabi-v7a"),
            nativeLibraryDirFiles = setOf("libzalmoxis_gguf.so"),
            runtimeInitialized = true,
        )
        assertFalse(wrongAbi.readyForInference)
        assertTrue(wrongAbi.diagnosticMessage.contains("lacks arm64-v8a"))

        // Missing library must fail closed
        val missingLib = NativeRuntimeBridge.inspect(
            supportedAbis = listOf("arm64-v8a"),
            nativeLibraryDirFiles = emptySet(),
            runtimeInitialized = false,
        )
        assertFalse(missingLib.libraryFound)
        assertFalse(missingLib.readyForInference)

        // Only arm64-v8a + file present + verified JNI init marks ready
        val ready = NativeRuntimeBridge.inspect(
            supportedAbis = listOf("arm64-v8a"),
            nativeLibraryDirFiles = setOf("libzalmoxis_gguf.so"),
            runtimeInitialized = true,
        )
        assertTrue(ready.readyForInference)
        assertTrue(ready.diagnosticMessage.contains("Ready"))
    }

    @Test
    fun liteRtBackendPolicySelectsGpuThenCpuWhenNominalAndCpuOnlyUnderConstraints() {
        val nominal = DeviceSnapshot(
            totalRamGb = 8.0,
            availableRamMb = 3500L,
            lowMemory = false,
            batteryPercent = 80,
            isCharging = false,
            powerSaveMode = false,
            thermalTier = ThermalTier.NOMINAL,
        )
        val nominalCandidates = LiteRtBackendPolicy.candidateBackends(nominal)
        assertEquals(listOf("GPU", "CPU"), nominalCandidates.map { it.second })

        val warmThrottled = nominal.copy(thermalTier = ThermalTier.THROTTLED)
        assertEquals(listOf("CPU"), LiteRtBackendPolicy.candidateBackends(warmThrottled).map { it.second })

        val lowBattery = nominal.copy(batteryPercent = 18)
        assertEquals(listOf("CPU"), LiteRtBackendPolicy.candidateBackends(lowBattery).map { it.second })

        val powerSave = nominal.copy(powerSaveMode = true)
        assertEquals(listOf("CPU"), LiteRtBackendPolicy.candidateBackends(powerSave).map { it.second })

        val lowMemory = nominal.copy(lowMemory = true)
        assertEquals(listOf("CPU"), LiteRtBackendPolicy.candidateBackends(lowMemory).map { it.second })
    }

    @Test
    fun nativeGgufProbeAndCancelFailClosedWithoutThrowingWhenJniLibraryAbsentOnJvm() {
        assertNull(NativeGguf.probeBackend())
        NativeGguf.tryCancel(0L)
        NativeGguf.tryCancel(12345L)
    }
}
