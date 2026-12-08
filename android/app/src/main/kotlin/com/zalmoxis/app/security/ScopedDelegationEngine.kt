package com.zalmoxis.app.security

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

enum class DelegationRiskTier {
    BOUNDED_STANDING,       // Allowed without repeated approval while grant is active & unexpired
    EXPLICIT_LIMITS,        // Allowed only within explicit contact/app/spending limits
    ALWAYS_FRESH_AUTH,      // Always requires fresh biometric/user authorization; never standing
}

enum class DelegationCapability(val label: String, val riskTier: DelegationRiskTier) {
    READ_SELECTED_NOTIFICATIONS("Read selected notifications", DelegationRiskTier.BOUNDED_STANDING),
    SUMMARIZE_APPROVED_FOLDERS("Summarize approved folders", DelegationRiskTier.BOUNDED_STANDING),
    ORGANIZE_LOCAL_NOTES("Organize local notes", DelegationRiskTier.BOUNDED_STANDING),
    RUN_PREAPPROVED_WORKFLOWS("Run preapproved workflows", DelegationRiskTier.BOUNDED_STANDING),

    SEND_TO_SPECIFIED_CONTACTS("Send messages to specified contacts", DelegationRiskTier.EXPLICIT_LIMITS),
    INTERACT_APPROVED_APPS("Interact with approved applications", DelegationRiskTier.EXPLICIT_LIMITS),
    SPENDING_UNDER_CAP("Perform actions under spending cap", DelegationRiskTier.EXPLICIT_LIMITS),

    MONEY_TRANSFER("Transfer money", DelegationRiskTier.ALWAYS_FRESH_AUTH),
    PURCHASE_BEYOND_LIMIT("Purchase beyond limit", DelegationRiskTier.ALWAYS_FRESH_AUTH),
    PUBLISH_SENSITIVE_CONTENT("Publish sensitive content", DelegationRiskTier.ALWAYS_FRESH_AUTH),
    GRANT_PERMISSIONS("Grant permissions", DelegationRiskTier.ALWAYS_FRESH_AUTH),
    EXPORT_CREDENTIALS("Export credentials", DelegationRiskTier.ALWAYS_FRESH_AUTH),
}

data class ScopedGrant(
    val grantId: String,
    val capability: DelegationCapability,
    val scopeLabel: String,
    val targetWhitelist: Set<String> = emptySet(),
    val spendingCapUsd: Double? = null,
    val issuedAtMillis: Long,
    val expiresAtMillis: Long,
    val revoked: Boolean = false,
) {
    fun isActive(nowMillis: Long = System.currentTimeMillis()): Boolean =
        !revoked && nowMillis < expiresAtMillis
}

data class DelegationCheckResult(
    val allowed: Boolean,
    val grantId: String?,
    val requiresFreshAuth: Boolean,
    val reason: String,
)

data class ExecutionOutcomeRecord(
    val grantId: String?,
    val capability: DelegationCapability,
    val authorized: Boolean,
    val executionSucceeded: Boolean,
    val outcomeSummary: String,
    val verificationSha256: String,
    val recordedAtMillis: Long,
)

/**
 * Phase 2.5 Deterministic Policy Engine:
 * - check(action, context)
 * - authorize(grant, scope, expiry)
 * - revoke(grant)
 * - record(event) / verifyExecutionOutcome
 */
object ScopedDelegationPolicy {

    val fullTrustHardProhibitions: List<String> = listOf(
        "Bypass lock screen",
        "Interact with FLAG_SECURE windows",
        "Silently install applications",
        "Silently access camera or microphone",
        "Reboot or wipe device without Device Admin + confirmation",
        "Bypass app-level security or read encrypted content without key",
    )

    fun authorize(
        capability: DelegationCapability,
        scopeLabel: String,
        ttlMillis: Long,
        targetWhitelist: Set<String> = emptySet(),
        spendingCapUsd: Double? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): ScopedGrant {
        require(capability.riskTier != DelegationRiskTier.ALWAYS_FRESH_AUTH) {
            "Capability '${capability.label}' always requires fresh authorization and cannot be standing-delegated."
        }
        require(ttlMillis in 60_000L..(7L * 24 * 3_600_000L)) {
            "Grant TTL must be between 1 minute and 7 days."
        }
        return ScopedGrant(
            grantId = "grant-${UUID.randomUUID().toString().take(8)}",
            capability = capability,
            scopeLabel = scopeLabel.trim().ifBlank { capability.label },
            targetWhitelist = targetWhitelist.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet(),
            spendingCapUsd = spendingCapUsd,
            issuedAtMillis = nowMillis,
            expiresAtMillis = nowMillis + ttlMillis,
            revoked = false,
        )
    }

    fun revoke(grants: List<ScopedGrant>, grantId: String): List<ScopedGrant> =
        grants.map { if (it.grantId == grantId) it.copy(revoked = true) else it }

    fun check(
        capability: DelegationCapability,
        grants: List<ScopedGrant>,
        target: String? = null,
        amountUsd: Double? = null,
        emergencyStopActive: Boolean = false,
        nowMillis: Long = System.currentTimeMillis(),
    ): DelegationCheckResult {
        if (emergencyStopActive) {
            return DelegationCheckResult(
                allowed = false,
                grantId = null,
                requiresFreshAuth = true,
                reason = "Emergency stop is active; all delegated actions are halted.",
            )
        }
        if (capability.riskTier == DelegationRiskTier.ALWAYS_FRESH_AUTH) {
            return DelegationCheckResult(
                allowed = false,
                grantId = null,
                requiresFreshAuth = true,
                reason = "'${capability.label}' always requires fresh biometric/user authorization.",
            )
        }
        val activeGrant = grants.firstOrNull { it.capability == capability && it.isActive(nowMillis) }
            ?: return DelegationCheckResult(
                allowed = false,
                grantId = null,
                requiresFreshAuth = true,
                reason = "No active, unexpired scoped grant for '${capability.label}'.",
            )

        if (activeGrant.targetWhitelist.isNotEmpty()) {
            val normalizedTarget = target?.trim()?.lowercase().orEmpty()
            if (normalizedTarget.isEmpty() || normalizedTarget !in activeGrant.targetWhitelist) {
                return DelegationCheckResult(
                    allowed = false,
                    grantId = activeGrant.grantId,
                    requiresFreshAuth = true,
                    reason = "Target '$target' is outside the grant's explicit whitelist.",
                )
            }
        }

        if (amountUsd != null) {
            val cap = activeGrant.spendingCapUsd ?: 0.0
            if (amountUsd > cap) {
                return DelegationCheckResult(
                    allowed = false,
                    grantId = activeGrant.grantId,
                    requiresFreshAuth = true,
                    reason = "Requested amount $$amountUsd exceeds grant cap ($$cap).",
                )
            }
        }

        return DelegationCheckResult(
            allowed = true,
            grantId = activeGrant.grantId,
            requiresFreshAuth = false,
            reason = "Authorized by active scoped grant ${activeGrant.grantId}.",
        )
    }

    fun recordOutcome(
        grantId: String?,
        capability: DelegationCapability,
        authorized: Boolean,
        executionSucceeded: Boolean,
        outcomeSummary: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): ExecutionOutcomeRecord {
        val canonical = "$grantId|${capability.name}|$authorized|$executionSucceeded|$outcomeSummary|$nowMillis"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return ExecutionOutcomeRecord(
            grantId = grantId,
            capability = capability,
            authorized = authorized,
            executionSucceeded = executionSucceeded,
            outcomeSummary = outcomeSummary,
            verificationSha256 = digest,
            recordedAtMillis = nowMillis,
        )
    }
}

class ScopedDelegationStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("zalmoxis_delegation", Context.MODE_PRIVATE)

    fun listGrants(): List<ScopedGrant> {
        val raw = prefs.getString("grants_json", "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<ScopedGrant>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val cap = runCatching { DelegationCapability.valueOf(obj.getString("capability")) }.getOrNull() ?: continue
            val wlArr = obj.optJSONArray("target_whitelist") ?: JSONArray()
            val wl = buildSet {
                for (j in 0 until wlArr.length()) add(wlArr.optString(j))
            }
            out.add(
                ScopedGrant(
                    grantId = obj.getString("grant_id"),
                    capability = cap,
                    scopeLabel = obj.optString("scope_label", cap.label),
                    targetWhitelist = wl,
                    spendingCapUsd = if (obj.has("spending_cap_usd") && !obj.isNull("spending_cap_usd")) obj.getDouble("spending_cap_usd") else null,
                    issuedAtMillis = obj.getLong("issued_at_ms"),
                    expiresAtMillis = obj.getLong("expires_at_ms"),
                    revoked = obj.optBoolean("revoked", false),
                )
            )
        }
        return out
    }

    fun saveGrants(grants: List<ScopedGrant>) {
        val arr = JSONArray()
        for (g in grants) {
            val obj = JSONObject()
                .put("grant_id", g.grantId)
                .put("capability", g.capability.name)
                .put("scope_label", g.scopeLabel)
                .put("target_whitelist", JSONArray(g.targetWhitelist.toList()))
                .put("issued_at_ms", g.issuedAtMillis)
                .put("expires_at_ms", g.expiresAtMillis)
                .put("revoked", g.revoked)
            if (g.spendingCapUsd != null) obj.put("spending_cap_usd", g.spendingCapUsd)
            arr.put(obj)
        }
        prefs.edit().putString("grants_json", arr.toString()).apply()
    }

    fun addGrant(grant: ScopedGrant): List<ScopedGrant> {
        val next = listGrants().filter { it.isActive() } + grant
        saveGrants(next)
        return next
    }

    fun revokeGrant(grantId: String): List<ScopedGrant> {
        val next = ScopedDelegationPolicy.revoke(listGrants(), grantId)
        saveGrants(next)
        return next
    }

    fun revokeAll(): List<ScopedGrant> {
        val next = listGrants().map { it.copy(revoked = true) }
        saveGrants(next)
        return next
    }
}
