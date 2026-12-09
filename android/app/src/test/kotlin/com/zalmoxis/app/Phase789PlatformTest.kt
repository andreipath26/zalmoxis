package com.zalmoxis.app

import com.zalmoxis.app.platform.CrossPlatformSkillRegistry
import com.zalmoxis.app.platform.DefenseAirGapProfile
import com.zalmoxis.app.platform.DeploymentProfile
import com.zalmoxis.app.platform.FederatedRecord
import com.zalmoxis.app.platform.HardwareBackendSelector
import com.zalmoxis.app.platform.InferenceBackend
import com.zalmoxis.app.platform.MemoryFederationSync
import com.zalmoxis.app.platform.SkillManifest
import com.zalmoxis.app.platform.TargetPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase789PlatformTest {

    @Test
    fun `hardware backend selector adapts across android, desktop, pwa, and critical thermal`() {
        assertEquals(
            InferenceBackend.LITERT_LM_CPU,
            HardwareBackendSelector.selectBackend(TargetPlatform.ANDROID, 8.0, ThermalTier.NOMINAL, false, true),
        )
        assertEquals(
            InferenceBackend.KILN_LLAMA_CPP,
            HardwareBackendSelector.selectBackend(TargetPlatform.DESKTOP_JVM, 16.0, ThermalTier.NOMINAL, true, true),
        )
        assertEquals(
            InferenceBackend.INSTANT_SKILLS_ONLY,
            HardwareBackendSelector.selectBackend(TargetPlatform.ANDROID, 8.0, ThermalTier.CRITICAL, false, true),
        )
        assertEquals(
            InferenceBackend.MCP_BRIDGE_RELAY,
            HardwareBackendSelector.selectBackend(TargetPlatform.WEB_PWA, 4.0, ThermalTier.NOMINAL, false, true, remoteInferenceAuthorized = true),
        )
    }

    @Test
    fun `network availability is not authorization for remote inference`() {
        assertEquals(InferenceBackend.INSTANT_SKILLS_ONLY,
            HardwareBackendSelector.selectBackend(TargetPlatform.WEB_PWA, 4.0, ThermalTier.NOMINAL, false, true))
        assertEquals(InferenceBackend.INSTANT_SKILLS_ONLY,
            HardwareBackendSelector.selectBackend(TargetPlatform.ANDROID, 4.0, ThermalTier.NOMINAL, false, true))
    }

    @Test
    fun `memory federation delta sync detects new and updated revisions`() {
        val local = listOf(
            FederatedRecord("n1", revision = 2, updatedAtMillis = 2000L, payloadSha256 = "sha2"),
            FederatedRecord("n2", revision = 1, updatedAtMillis = 1000L, payloadSha256 = "sha-new"),
        )
        val remote = listOf(
            FederatedRecord("n1", revision = 1, updatedAtMillis = 1000L, payloadSha256 = "sha1"),
        )
        val delta = MemoryFederationSync.computeDelta(local, remote)
        assertEquals(2, delta.size)
    }

    @Test
    fun `skill manifest verification, deployment profiles, and defense air-gap audit work`() {
        val valid = SkillManifest(
            id = "calendar-local-skill",
            version = "1.0.0",
            personaName = "F.R.I.D.A.Y.",
            requiredCapabilities = setOf("calendar"),
            checksumSha256 = "a".repeat(64),
        )
        assertTrue(CrossPlatformSkillRegistry.verifyManifest(valid))
        assertFalse(DeploymentProfile.FIELD_OFFLINE.allowCloudBridge)
        assertTrue(DeploymentProfile.TEAM_MANAGED.requireBiometricForAct)

        val compliant = DefenseAirGapProfile.verifyAirGapCompliance(
            networkDisabledOrBlocked = true,
            telemetryDisabled = true,
            backupDisabled = true,
            encryptionAtRestActive = true,
            auditChainIntact = true,
        )
        assertTrue(compliant.compliant)

        val nonCompliant = DefenseAirGapProfile.verifyAirGapCompliance(
            networkDisabledOrBlocked = false,
            telemetryDisabled = true,
            backupDisabled = true,
            encryptionAtRestActive = true,
            auditChainIntact = true,
        )
        assertFalse(nonCompliant.compliant)
    }
}
