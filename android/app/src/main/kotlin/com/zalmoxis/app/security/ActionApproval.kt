package com.zalmoxis.app.security

import java.security.MessageDigest

/**
 * Payload-bound authorization for consequential actions (P0/P1 ReadyWhen + Phase 2.5/6).
 *
 * Approval is cryptographically bound to the exact action type, destination, and payload.
 * Any mutation to payload or destination invalidates the approval and requires fresh review.
 */
enum class ConsequentialActionType(val label: String, val isExternalOrConsequential: Boolean) {
    SCHEDULE_CALENDAR("Schedule local calendar event", false),
    SET_REMINDER("Schedule local reminder", false),
    CREATE_EMAIL_DRAFT("Create local email draft (no send)", false),
    SEND_EMAIL_DRAFT("Send email draft", true),
    EXPORT_PORTABLE_DATA("Export local memory & commitments", true),
    PUBLIC_WEB_RESEARCH("Search public web sources", false),
    WRITE_LOCAL_FILE("Write a private workspace file", false),
    SEND_AGENT_MESSAGE("Send message to paired agent", true),
    EXTERNAL_MODEL_CALL("Send prompt to external AI provider", true),
}

data class ActionPreviewRequest(
    val actionType: ConsequentialActionType,
    val title: String,
    val destination: String,
    val payloadSummary: String,
    val scopeDescription: String,
    val expectedEffect: String,
    val undoOrCompensatingAction: String,
    val requestedAmount: Double? = null,
    val sourceRef: String? = null,
) {
    val requiresBiometric: Boolean
        get() = BiometricAuthManager.requiresBiometricGate(
            isConsequential = actionType.isExternalOrConsequential,
            requestedAmount = requestedAmount,
        )

    fun computePayloadHash(): String {
        val canonical = listOf(
            actionType.name,
            title.trim(),
            destination.trim(),
            payloadSummary.trim(),
            scopeDescription.trim(),
            requestedAmount?.toString() ?: "",
        ).joinToString("|")
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(canonical.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}

data class ActionApprovalRecord(
    val approvedPayloadHash: String,
    val approvedAtMillis: Long,
    val biometricVerified: Boolean,
)

object ActionApprovalPolicy {

    fun issueApproval(
        request: ActionPreviewRequest,
        biometricVerified: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
    ): ActionApprovalRecord {
        require(!request.requiresBiometric || biometricVerified) {
            "Biometric or device credential verification is required for '${request.actionType.label}'."
        }
        return ActionApprovalRecord(
            approvedPayloadHash = request.computePayloadHash(),
            approvedAtMillis = nowMillis,
            biometricVerified = biometricVerified,
        )
    }

    fun verifyApproval(
        request: ActionPreviewRequest,
        approval: ActionApprovalRecord?,
    ): Pair<Boolean, String> {
        if (approval == null) return false to "Explicit user approval is required."
        if (request.requiresBiometric && !approval.biometricVerified) {
            return false to "Biometric/device credential verification is required."
        }
        val currentHash = request.computePayloadHash()
        if (!currentHash.equals(approval.approvedPayloadHash, ignoreCase = true)) {
            return false to "Payload or destination changed after approval; fresh review is required."
        }
        return true to "Approval verified for exact payload."
    }
}
