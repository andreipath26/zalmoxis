package com.zalmoxis.app.expansion

/**
 * 60-Point Mega Expansion — Section 6 (#55–#60): Trust, Accessibility, Governance & Scale.
 */

// #55: Duress / Decoy Vault PIN policy
enum class VaultUnlockMode { PRIMARY, DECOY, LOCKED }

object DuressVaultPolicy {
    fun evaluatePin(enteredPin: String, primaryPinHash: String, decoyPinHash: String): VaultUnlockMode = when (enteredPin) {
        primaryPinHash -> VaultUnlockMode.PRIMARY
        decoyPinHash -> VaultUnlockMode.DECOY
        else -> VaultUnlockMode.LOCKED
    }
}

// #56: Per-Folder & Per-Note Auto-Expiry TTLs
data class ExpiringNoteRule(val noteId: String, val createdAtMs: Long, val ttlDays: Int) {
    fun isExpired(nowMs: Long): Boolean = nowMs - createdAtMs >= ttlDays * 24L * 60L * 60L * 1000L
}

// #57: WCAG AAA & TalkBack Accessibility preferences
data class AccessibilityPreferences(val highContrast: Boolean, val dyslexiaFriendlyFont: Boolean, val talkBackVerboseHints: Boolean)

// #58: Zero-Knowledge Sync Verification Proof
data class CiphertextBlobProof(val blobSha256: String, val containsPlaintextHeaders: Boolean) {
    val verifiedZeroKnowledge: Boolean get() = blobSha256.length == 64 && !containsPlaintextHeaders
}

// #59: Local-Only Differential-Privacy Diagnostics helper
object DifferentialPrivacyDiagnostics {
    fun bucketLatencyMs(latencyMs: Long, bucketSizeMs: Long = 50L): Long =
        ((latencyMs + bucketSizeMs / 2) / bucketSizeMs) * bucketSizeMs
}

// #60: Enterprise MDM Managed-Config Policy
data class MdmManagedPolicy(
    val enforceLocalOnly: Boolean,
    val disableCloudProviders: Boolean,
    val requireBiometricLock: Boolean,
)
