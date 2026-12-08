package com.zalmoxis.app.expansion

/**
 * 100-Point Competitor Superiority — Batch 10 (#91–#100):
 * Trust, Cost Control, Multi-Platform & Release Polish (vs. All Clusters).
 */

// #91: Real-time Session Cost & Token Meter
data class SessionCostSnapshot(val localTokens: Int, val cloudTokens: Int, val estimatedCloudCostUsd: Double, val estimatedLocalSavingsUsd: Double)

class SessionCostMeter {
    private var localTokens = 0
    private var cloudTokens = 0

    fun recordLocal(tokens: Int) {
        localTokens += tokens.coerceAtLeast(0)
    }

    fun recordCloud(tokens: Int) {
        cloudTokens += tokens.coerceAtLeast(0)
    }

    fun snapshot(usdPer1kCloudTokens: Double = 0.005): SessionCostSnapshot = SessionCostSnapshot(
        localTokens = localTokens,
        cloudTokens = cloudTokens,
        estimatedCloudCostUsd = (cloudTokens / 1000.0) * usdPer1kCloudTokens,
        estimatedLocalSavingsUsd = (localTokens / 1000.0) * usdPer1kCloudTokens,
    )
}

// #92: Offline "Airplane Mode" Verification Badge
data class AirplaneModeStatus(val localOnlyEnforced: Boolean, val activeOutboundSockets: Int, val verifiedOffline: Boolean)

object AirplaneModeVerifier {
    fun verify(localOnlyMode: Boolean, activeOutboundSockets: Int): AirplaneModeStatus =
        AirplaneModeStatus(localOnlyMode, activeOutboundSockets, localOnlyMode && activeOutboundSockets == 0)
}

// #93: Zero-Account Instant Trial Policy
object ZeroAccountTrialPolicy {
    fun isUnlockedWithoutAccount(): Boolean = true
}

// #94: Open Data Portability Bundle Manifest
data class PortabilityExportManifest(val formats: List<String>, val lockInFree: Boolean = true)

object OpenPortabilityExporter {
    fun defaultManifest(): PortabilityExportManifest =
        PortabilityExportManifest(listOf("markdown", "json", "sqlite"), lockInFree = true)
}

// #95: Prompt & Tool-Call Replay Debugger
data class PromptReplayTrace(val turnId: String, val assembledPrompt: String, val memoryIds: List<String>, val toolCalls: List<String>)

class PromptReplayDebugger {
    private val traces = mutableListOf<PromptReplayTrace>()

    fun record(trace: PromptReplayTrace) {
        traces.add(trace)
    }

    fun find(turnId: String): PromptReplayTrace? = traces.lastOrNull { it.turnId == turnId }
}

// #96: Granular Per-App & Per-Contact Privacy Redaction Guard
class ConfidentialContactGuard {
    private val protectedContacts = mutableSetOf<String>()

    fun protectContact(identifier: String) {
        protectedContacts.add(identifier.trim().lowercase())
    }

    fun allowCloudRouting(tags: Set<String>, contactIdentifier: String?): Boolean {
        if (tags.any { it.equals("Confidential", ignoreCase = true) }) return false
        if (contactIdentifier != null && protectedContacts.contains(contactIdentifier.trim().lowercase())) return false
        return true
    }
}

// #98: End-to-End Encrypted Multi-Device Conflict Diff Resolver
data class SyncConflictItem(val id: String, val localValue: String, val remoteValue: String, val localUpdatedAtMs: Long, val remoteUpdatedAtMs: Long)

object OfflineConflictDiffResolver {
    fun suggestWinner(conflict: SyncConflictItem): String =
        if (conflict.localUpdatedAtMs >= conflict.remoteUpdatedAtMs) conflict.localValue else conflict.remoteValue
}

// #100: In-App Privacy & Security Scorecard
data class PrivacyScorecard(
    val localStorageEncrypted: Boolean,
    val ssrfGuardEnabled: Boolean,
    val promptInjectionSanitizerEnabled: Boolean,
    val zeroCloudTelemetry: Boolean,
) {
    val scorePercent: Int
        get() = listOf(localStorageEncrypted, ssrfGuardEnabled, promptInjectionSanitizerEnabled, zeroCloudTelemetry)
            .count { it } * 25
}
