package com.zalmoxis.app

import com.zalmoxis.app.bridge.NectarLinkCryptoPolicy
import com.zalmoxis.app.expansion.OfflineAuditLog
import com.zalmoxis.app.federated.DifferentialPrivacyConfig
import com.zalmoxis.app.federated.FederatedDeltaPackager
import com.zalmoxis.app.federated.LocalAdapterWeights
import com.zalmoxis.app.federated.LocalPreferenceTrainer
import com.zalmoxis.app.federated.PreferenceTrainingSample
import com.zalmoxis.app.fusion.MultimodalContextFusionEngine
import com.zalmoxis.app.fusion.SensorFusionConfig
import com.zalmoxis.app.fusion.SensorSignalInput
import com.zalmoxis.app.security.ActionApprovalPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

class MultimodalFusionAndFederatedTest {

    private fun nominalSnapshot(battery: Int = 80, thermal: ThermalTier = ThermalTier.NOMINAL) =
        DeviceSnapshot(
            totalRamGb = 8.0,
            availableRamMb = 4096L,
            lowMemory = false,
            batteryPercent = battery,
            isCharging = false,
            powerSaveMode = false,
            thermalTier = thermal,
        )

    @Test
    fun track1_failClosedWhenDisabledOrThermallyThrottled() {
        val audit = OfflineAuditLog()
        val engine = MultimodalContextFusionEngine(audit)
        val rawFrame = byteArrayOf(1, 2, 3, 4)

        // Disabled by default -> fail-closed & zero volatile frame buffer
        val resDisabled = engine.processSignal(
            config = SensorFusionConfig(enabled = false),
            snapshot = nominalSnapshot(),
            signal = SensorSignalInput(1000L, cameraFrameBytes = rawFrame),
        ) { _, _, _ -> "unused" }
        assertNull(resDisabled)
        assertTrue(rawFrame.all { it == 0.toByte() })

        // Thermal SEVERE / low battery -> paused by ThermalBatteryGovernor
        val enabledConfig = SensorFusionConfig(
            enabled = true,
            audioEnabled = true,
            cameraEnabled = true,
            micPermissionGranted = true,
            cameraPermissionGranted = true,
            foregroundServiceActive = true,
        )
        assertFalse(engine.evaluateSchedule(enabledConfig, nominalSnapshot(battery = 10)).allowed)
        assertFalse(engine.evaluateSchedule(enabledConfig, nominalSnapshot(thermal = ThermalTier.CRITICAL)).allowed)
        assertEquals(15_000L, engine.evaluateSchedule(enabledConfig, nominalSnapshot(thermal = ThermalTier.WARM)).effectiveFrameIntervalMs)
    }

    @Test
    fun track1_endToEndMultimodalTriggerToActionPreviewAndAuditLog() {
        val audit = OfflineAuditLog()
        val engine = MultimodalContextFusionEngine(audit)
        val config = SensorFusionConfig(
            enabled = true,
            audioEnabled = true,
            cameraEnabled = true,
            micPermissionGranted = true,
            cameraPermissionGranted = true,
            foregroundServiceActive = true,
        )
        val speechSamples = ShortArray(16) { 5000 }
        val frame = byteArrayOf(10, 20, 30, 40)

        val ctx = engine.processSignal(
            config = config,
            snapshot = nominalSnapshot(),
            signal = SensorSignalInput(
                timestampMs = 5_000L,
                audioPcmSamples = speechSamples,
                cameraFrameBytes = frame,
                calendarContext = "Standup at 10:00",
                commuteContext = "Office Wi-Fi",
            ),
        ) { audioCue, visualCue, deviceCue ->
            assertNotNull(audioCue)
            assertNotNull(visualCue)
            assertTrue(deviceCue.contains("Standup"))
            "Remind me to send Q4 notes after Standup"
        }

        assertNotNull(ctx)
        assertNotNull(ctx?.suggestedAction)
        // Buffers wiped immediately after inference
        assertTrue(frame.all { it == 0.toByte() })
        assertTrue(speechSamples.all { it == 0.toShort() })

        // Verify ActionPreviewRequest can be approved via ActionApprovalPolicy
        val approval = ActionApprovalPolicy.issueApproval(ctx!!.suggestedAction!!, biometricVerified = false)
        assertTrue(ActionApprovalPolicy.verifyApproval(ctx.suggestedAction!!, approval).first)
        assertTrue(audit.list().any { it.target == "action_preview_proposed" && it.allowed })
    }

    @Test
    fun track2_localTrainingDpClippingNoiseAndEncryptedPackaging() {
        assertFalse(LocalPreferenceTrainer.canRunLocalTraining(isCharging = false, isDeviceIdle = true, batteryPercent = 80))
        assertTrue(LocalPreferenceTrainer.canRunLocalTraining(isCharging = true, isDeviceIdle = true, batteryPercent = 50))

        val initial = LocalAdapterWeights("router_v1", 1, doubleArrayOf(0.0, 0.0), 0)
        val trained = LocalPreferenceTrainer.trainStep(
            initial,
            listOf(PreferenceTrainingSample(doubleArrayOf(1.0, 0.5), 1.0)),
        )
        assertEquals(2, trained.version)
        assertTrue(trained.weights[0] > 0.0)

        // L2 norm clipping
        val largeDelta = doubleArrayOf(3.0, 4.0) // norm = 5.0
        val clipped = FederatedDeltaPackager.clipByL2Norm(largeDelta, maxL2Norm = 1.0)
        assertEquals(1.0, FederatedDeltaPackager.l2Norm(clipped), 0.0001)

        // Fail-closed when opt-in is false
        var optInBlocked = false
        try {
            FederatedDeltaPackager.packageUpdate(
                DifferentialPrivacyConfig(federatedOptIn = false),
                "router_v1",
                1,
                largeDelta,
                "https://bridge.example.com/federated/submit",
                "secret",
            )
        } catch (_: IllegalArgumentException) {
            optInBlocked = true
        }
        assertTrue(optInBlocked)

        // Fail-closed on SSRF private IP
        var ssrfBlocked = false
        try {
            FederatedDeltaPackager.packageUpdate(
                DifferentialPrivacyConfig(federatedOptIn = true),
                "router_v1",
                1,
                largeDelta,
                "http://169.254.169.254/latest/meta-data",
                "secret",
            )
        } catch (_: IllegalArgumentException) {
            ssrfBlocked = true
        }
        assertTrue(ssrfBlocked)

        // Valid opt-in HTTPS packaging + NectarLink E2EE decrypt round-trip
        val pkg = FederatedDeltaPackager.packageUpdate(
            config = DifferentialPrivacyConfig(federatedOptIn = true, maxL2Norm = 1.0, noiseScale = 0.02),
            adapterId = "router_v1",
            baseVersion = 1,
            rawDelta = largeDelta,
            aggregatorEndpointUrl = "https://bridge.example.com/federated/submit",
            pairingSecret = "test-pairing-secret",
            random = SecureRandom.getInstanceStrong(),
        )
        assertEquals(1.0, pkg.clippedL2Norm, 0.0001)
        val decrypted = NectarLinkCryptoPolicy.decrypt(
            pkg.encryptedEnvelope,
            NectarLinkCryptoPolicy.deriveSharedKey("test-pairing-secret"),
        )
        assertTrue(decrypted.contains("\"adapter_id\":\"router_v1\""))
    }
}
