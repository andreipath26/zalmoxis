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
    fun liteRtBackendPolicyUsesGalleryCompatibleAccelerator() {
        assertEquals(
            listOf("GPU", "CPU"),
            LiteRtBackendPolicy.candidateBackendLabels(configuredAccelerators = listOf("gpu", "cpu")),
        )
        assertEquals(
            listOf("CPU", "GPU"),
            LiteRtBackendPolicy.candidateBackendLabels(configuredAccelerators = listOf("cpu", "gpu")),
        )
    }

    @Test
    fun liteRtBackendRecoveryFallsBackOnceForRecoverableGpuFailures() {
        assertTrue(
            LiteRtBackendRecoveryPolicy.shouldFallbackToCpu(
                error = IllegalStateException("Vulkan backend execution failed during generation"),
                activeBackend = "GPU",
                hasEmittedOutput = false,
                recoveryUsed = false,
                hasCpuCandidate = true,
            )
        )
        assertTrue(
            LiteRtBackendRecoveryPolicy.shouldFallbackToCpu(
                error = IllegalStateException(
                    "outer failure",
                    IllegalStateException("generation decode failed: numerical instability"),
                ),
                activeBackend = "GPU",
                hasEmittedOutput = false,
                recoveryUsed = false,
                hasCpuCandidate = true,
            )
        )
    }

    @Test
    fun liteRtBackendRecoveryDoesNotRetryAfterOutputOrOnCpuOrCancellation() {
        val failure = IllegalStateException("Vulkan backend execution failed")
        assertFalse(
            LiteRtBackendRecoveryPolicy.shouldFallbackToCpu(
                failure, "GPU", hasEmittedOutput = true, recoveryUsed = false, hasCpuCandidate = true,
            )
        )
        assertFalse(
            LiteRtBackendRecoveryPolicy.shouldFallbackToCpu(
                failure, "CPU", hasEmittedOutput = false, recoveryUsed = false, hasCpuCandidate = true,
            )
        )
        assertFalse(
            LiteRtBackendRecoveryPolicy.shouldFallbackToCpu(
                failure, "GPU", hasEmittedOutput = false, recoveryUsed = true, hasCpuCandidate = true,
            )
        )
        assertFalse(
            LiteRtBackendRecoveryPolicy.shouldFallbackToCpu(
                kotlinx.coroutines.CancellationException("cancelled"),
                "GPU",
                hasEmittedOutput = false,
                recoveryUsed = false,
                hasCpuCandidate = true,
            )
        )
    }

    @Test
    fun nativeGgufProbeAndCancelFailClosedWithoutThrowingWhenJniLibraryAbsentOnJvm() {
        assertNull(NativeGguf.probeBackend())
        NativeGguf.tryCancel(0L)
        NativeGguf.tryCancel(12345L)
    }
}
