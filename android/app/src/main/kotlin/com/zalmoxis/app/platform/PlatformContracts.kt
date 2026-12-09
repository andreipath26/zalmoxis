package com.zalmoxis.app.platform

import com.zalmoxis.app.ThermalTier

/**
 * Phase 8 & 9: Cross-Platform KMP Domain Contracts, Memory Federation,
 * Hardware-Adaptive Backend Selection, Compact Deployment Personas, and Defense Air-Gap Verification.
 */

enum class TargetPlatform {
    ANDROID,
    DESKTOP_JVM,
    LINUX_SERVER,
    WEB_PWA,
}

enum class InferenceBackend {
    LITERT_LM_CPU,
    LITERT_LM_NPU,
    KILN_LLAMA_CPP,
    MCP_BRIDGE_RELAY,
    INSTANT_SKILLS_ONLY,
}

object HardwareBackendSelector {
    fun selectBackend(
        platform: TargetPlatform,
        ramGb: Double,
        thermalTier: ThermalTier,
        kilnNativeAvailable: Boolean,
        networkAvailable: Boolean,
        remoteInferenceAuthorized: Boolean = false,
    ): InferenceBackend {
        if (thermalTier == ThermalTier.CRITICAL) return InferenceBackend.INSTANT_SKILLS_ONLY
        return when (platform) {
            TargetPlatform.ANDROID -> when {
                ramGb >= 5.5 -> InferenceBackend.LITERT_LM_CPU
                networkAvailable && remoteInferenceAuthorized -> InferenceBackend.MCP_BRIDGE_RELAY
                else -> InferenceBackend.INSTANT_SKILLS_ONLY
            }
            TargetPlatform.DESKTOP_JVM, TargetPlatform.LINUX_SERVER -> when {
                kilnNativeAvailable && ramGb >= 6.0 -> InferenceBackend.KILN_LLAMA_CPP
                ramGb >= 6.0 -> InferenceBackend.LITERT_LM_CPU
                else -> InferenceBackend.INSTANT_SKILLS_ONLY
            }
            TargetPlatform.WEB_PWA -> if (networkAvailable && remoteInferenceAuthorized) InferenceBackend.MCP_BRIDGE_RELAY else InferenceBackend.INSTANT_SKILLS_ONLY
        }
    }
}

data class FederatedRecord(
    val id: String,
    val revision: Int,
    val updatedAtMillis: Long,
    val payloadSha256: String,
)

interface StorageAgnosticMemoryPort {
    fun listFederatedRecords(scopeUser: String, scopeClient: String): List<FederatedRecord>
    fun upsertFederatedRecord(scopeUser: String, scopeClient: String, record: FederatedRecord)
    fun deleteFederatedRecord(scopeUser: String, scopeClient: String, id: String): Boolean
}

object MemoryFederationSync {
    fun computeDelta(
        local: List<FederatedRecord>,
        remote: List<FederatedRecord>,
    ): List<FederatedRecord> {
        val remoteById = remote.associateBy { it.id }
        return local.filter { loc ->
            val rem = remoteById[loc.id]
            rem == null || loc.revision > rem.revision ||
                (loc.revision == rem.revision && loc.updatedAtMillis > rem.updatedAtMillis && loc.payloadSha256 != rem.payloadSha256)
        }
    }
}

enum class DeploymentProfile(
    val label: String,
    val allowCloudBridge: Boolean,
    val maxGrantTtlMinutes: Long,
    val requireBiometricForAct: Boolean,
) {
    SOLO_PERSONAL("Solo Personal", true, 60L, false),
    FIELD_OFFLINE("Field Offline / Air-Gapped", false, 15L, true),
    TEAM_MANAGED("Team / Enterprise Managed", true, 30L, true),
}

data class SkillManifest(
    val id: String,
    val version: String,
    val personaName: String,
    val requiredCapabilities: Set<String>,
    val checksumSha256: String,
)

object CrossPlatformSkillRegistry {
    fun verifyManifest(manifest: SkillManifest): Boolean {
        return manifest.id.matches(Regex("^[a-z0-9][a-z0-9._-]{2,64}$")) &&
            manifest.version.isNotBlank() &&
            manifest.checksumSha256.matches(Regex("^[a-fA-F0-9]{64}$"))
    }
}

data class AirGapAuditResult(
    val compliant: Boolean,
    val violations: List<String>,
)

object DefenseAirGapProfile {
    fun verifyAirGapCompliance(
        networkDisabledOrBlocked: Boolean,
        telemetryDisabled: Boolean,
        backupDisabled: Boolean,
        encryptionAtRestActive: Boolean,
        auditChainIntact: Boolean,
    ): AirGapAuditResult {
        val violations = mutableListOf<String>()
        if (!networkDisabledOrBlocked) violations.add("Network egress must be disabled or blocked in air-gapped profile.")
        if (!telemetryDisabled) violations.add("Telemetry must be disabled.")
        if (!backupDisabled) violations.add("OS cloud backup must be disabled.")
        if (!encryptionAtRestActive) violations.add("Keystore/AES-GCM encryption at rest must be active.")
        if (!auditChainIntact) violations.add("Sasana audit hash chain must be intact.")
        return AirGapAuditResult(compliant = violations.isEmpty(), violations = violations)
    }
}

object FederationSyncClient {
    fun buildEncryptedDeltaEnvelope(
        local: List<FederatedRecord>,
        remote: List<FederatedRecord>,
        pairingSecret: String,
    ): com.zalmoxis.app.bridge.EncryptedEnvelope {
        val delta = MemoryFederationSync.computeDelta(local, remote)
        val payload = delta.joinToString("\n") { "${it.id}|${it.revision}|${it.updatedAtMillis}|${it.payloadSha256}" }
        val key = com.zalmoxis.app.bridge.NectarLinkCryptoPolicy.deriveSharedKey(pairingSecret)
        return com.zalmoxis.app.bridge.NectarLinkCryptoPolicy.encrypt(payload.ifBlank { "EMPTY_DELTA" }, key)
    }
}
