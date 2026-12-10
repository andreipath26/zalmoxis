package com.zalmoxis.app.autonomy

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.zalmoxis.app.CommitmentEngine
import com.zalmoxis.app.CommitmentRecord
import com.zalmoxis.app.CommitmentSourceType
import com.zalmoxis.app.LocalMemoryCore
import com.zalmoxis.app.MemoryScopePolicy
import com.zalmoxis.app.expansion.AuditLogEntry
import com.zalmoxis.app.expansion.OfflineAuditLog
import com.zalmoxis.app.security.ActionApprovalPolicy
import com.zalmoxis.app.security.ActionApprovalRecord
import com.zalmoxis.app.security.ActionPreviewRequest
import com.zalmoxis.app.security.ConsequentialActionType
import com.zalmoxis.app.security.PromptInjectionDefense
import com.zalmoxis.app.service.ZalmoxisNotificationListenerService
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Explicit end-to-end state taxonomy for device autonomy actions.
 * Never conflates INITIATED (e.g., OS intent handed off) with COMPLETED.
 */
enum class AutonomyExecutionStatus {
    PROPOSED,
    APPROVED,
    INITIATED,
    COMPLETED,
    FAILED,
    AWAITING_EXTERNAL_CONFIRMATION,
    DENIED,
    EMERGENCY_STOPPED,
}

enum class AutonomyPipelineStage {
    INTENT,
    PLAN,
    CAPABILITY_CHECK,
    RISK_ASSESSMENT,
    PERMISSION_CHECK,
    USER_APPROVAL,
    EXECUTION,
    VERIFICATION,
    AUDIT,
}

data class AutonomyActionRequest(
    val actionId: String = "act-${UUID.randomUUID().toString().take(8)}",
    val intentText: String,
    val requiredCapability: String,
    val requiredPermission: String?,
    val isPlayEdition: Boolean,
    val requiresAccessibility: Boolean,
    val previewRequest: ActionPreviewRequest,
)

data class AutonomyPipelineTrace(
    val actionId: String,
    val status: AutonomyExecutionStatus,
    val stagesReached: List<AutonomyPipelineStage>,
    val detail: String,
    val outcomeDigest: String,
    val timestampMs: Long,
)

/**
 * 9-stage fail-closed autonomy execution pipeline:
 * Intent -> Plan -> Capability -> Risk -> Permission -> Approval -> Execution -> Verification -> Audit
 */
object DeviceAutonomyPipeline {
    fun execute(
        request: AutonomyActionRequest,
        permissionGranted: Boolean,
        emergencyStopActive: Boolean,
        approval: ActionApprovalRecord?,
        auditLog: OfflineAuditLog = OfflineAuditLog(),
        executor: (AutonomyActionRequest) -> Pair<AutonomyExecutionStatus, String>,
    ): AutonomyPipelineTrace {
        val now = System.currentTimeMillis()
        val stages = mutableListOf(
            AutonomyPipelineStage.INTENT,
            AutonomyPipelineStage.PLAN,
        )

        fun finish(status: AutonomyExecutionStatus, detail: String): AutonomyPipelineTrace {
            stages.add(AutonomyPipelineStage.AUDIT)
            val digest = sha256("${request.actionId}|$status|${stages.joinToString(",")}|$detail")
            auditLog.record(
                AuditLogEntry(
                    timestampMs = now,
                    category = "device_autonomy",
                    target = request.requiredCapability,
                    allowed = status == AutonomyExecutionStatus.COMPLETED ||
                        status == AutonomyExecutionStatus.AWAITING_EXTERNAL_CONFIRMATION,
                    detail = "status=${status.name} stages=${stages.size} :: $detail",
                )
            )
            return AutonomyPipelineTrace(
                actionId = request.actionId,
                status = status,
                stagesReached = stages.toList(),
                detail = detail,
                outcomeDigest = digest,
                timestampMs = now,
            )
        }

        if (emergencyStopActive) {
            return finish(
                AutonomyExecutionStatus.EMERGENCY_STOPPED,
                "Blocked by active Emergency Stop switch.",
            )
        }

        // Stage 3: Capability check (Play edition prohibits Accessibility autonomy)
        stages.add(AutonomyPipelineStage.CAPABILITY_CHECK)
        if (request.isPlayEdition && request.requiresAccessibility) {
            return finish(
                AutonomyExecutionStatus.DENIED,
                "Accessibility-driven UI automation is excluded in the Google Play edition.",
            )
        }

        // Stage 4: Risk assessment
        stages.add(AutonomyPipelineStage.RISK_ASSESSMENT)
        val scan = PromptInjectionDefense.scanAndEncapsulate(request.intentText, "autonomy_intent")
        if (!scan.isSafe) {
            return finish(
                AutonomyExecutionStatus.DENIED,
                "Blocked prompt-injection pattern in action intent.",
            )
        }

        // Stage 5: OS / Runtime permission check
        stages.add(AutonomyPipelineStage.PERMISSION_CHECK)
        if (request.requiredPermission != null && !permissionGranted) {
            return finish(
                AutonomyExecutionStatus.DENIED,
                "Missing required permission '${request.requiredPermission}'.",
            )
        }

        // Stage 6: Explicit payload-bound user approval check
        stages.add(AutonomyPipelineStage.USER_APPROVAL)
        val (approved, reason) = ActionApprovalPolicy.verifyApproval(request.previewRequest, approval)
        if (!approved) {
            return finish(AutonomyExecutionStatus.PROPOSED, reason)
        }

        // Stage 7: Execution
        stages.add(AutonomyPipelineStage.EXECUTION)
        val (execStatus, execMsg) = runCatching { executor(request) }.getOrElse {
            AutonomyExecutionStatus.FAILED to (it.message ?: "Execution failed")
        }

        // Stage 8: Post-execution verification
        stages.add(AutonomyPipelineStage.VERIFICATION)
        val finalStatus = when (execStatus) {
            AutonomyExecutionStatus.INITIATED -> AutonomyExecutionStatus.AWAITING_EXTERNAL_CONFIRMATION
            else -> execStatus
        }
        return finish(finalStatus, execMsg)
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}

/**
 * Connects ZalmoxisNotificationListenerService output cleanly into a triage queue
 * and LocalMemoryCore commitment proposals, while respecting OTP redaction, allowlists,
 * and emergency-stop cutoff.
 */
data class TriagedNotificationItem(
    val id: String,
    val sourcePackage: String,
    val summary: String,
    val commitmentTitle: String?,
    val receivedAtMs: Long,
)

object NotificationCommitmentTriage {
    private const val MAX_QUEUE = 50
    private val queue = CopyOnWriteArrayList<TriagedNotificationItem>()
    private val allowedPackages = CopyOnWriteArrayList<String>()

    fun setAllowedPackages(packages: Set<String>) {
        allowedPackages.clear()
        allowedPackages.addAll(packages.map { it.trim().lowercase() }.filter { it.isNotEmpty() })
    }

    fun attachListener(context: Context) {
        val appContext = context.applicationContext
        ZalmoxisNotificationListenerService.setNotificationCallback { pkg, title, text ->
            processIncoming(appContext, pkg, title, text)
        }
    }

    fun processIncoming(
        context: Context?,
        pkg: String,
        title: String,
        text: String,
        emergencyStopOverride: Boolean? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): TriagedNotificationItem? {
        val stopped = emergencyStopOverride ?: runCatching {
            if (context == null) false
            else LocalMemoryCore(context).use { kotlinx.coroutines.runBlocking { it.getAutonomySettings() }.emergencyStopActive }
        }.getOrDefault(false)
        if (stopped) return null

        if (allowedPackages.isNotEmpty() && pkg.trim().lowercase() !in allowedPackages) {
            return null
        }

        val combined = "$title: $text".trim()
        if (combined.isBlank()) return null
        if (ZalmoxisNotificationListenerService.containsOtpOrSensitiveCode(combined)) {
            return null
        }
        val scan = PromptInjectionDefense.scanAndEncapsulate(combined, "notification_triage")
        if (!scan.isSafe) return null

        val candidateCommitment = CommitmentEngine.parseFromChat(text)?.copy(
            sourceType = CommitmentSourceType.NOTIFICATION_CAPTURE,
            sourceRef = "notif:$pkg",
        )
        if (candidateCommitment != null && context != null) {
            runCatching {
                LocalMemoryCore(context).use { store ->
                    val existing = kotlinx.coroutines.runBlocking { store.listCommitments(
                        MemoryScopePolicy.PERSONAL_USER,
                        MemoryScopePolicy.PERSONAL_CLIENT,
                        includeClosed = false,
                    ) }
                    val conflict = CommitmentEngine.detectDuplicateOrConflict(candidateCommitment, existing)
                    kotlinx.coroutines.runBlocking { store.saveCommitment(
                        MemoryScopePolicy.PERSONAL_USER,
                        MemoryScopePolicy.PERSONAL_CLIENT,
                        proposal = if (conflict != null) candidateCommitment.copy(uncertaintyNote = conflict.reason) else candidateCommitment,
                        conflictWithId = conflict?.existingId,
                    ) }
                }
            }
        }

        val item = TriagedNotificationItem(
            id = "notif-${UUID.randomUUID().toString().take(8)}",
            sourcePackage = pkg,
            summary = "${title.take(80)}: ${text.take(160)}".trim(),
            commitmentTitle = candidateCommitment?.title,
            receivedAtMs = nowMs,
        )
        if (queue.size >= MAX_QUEUE) queue.removeAt(queue.lastIndex)
        queue.add(0, item)
        return item
    }

    fun recent(): List<TriagedNotificationItem> = queue.toList()

    fun clearAll() {
        queue.clear()
    }
}

/**
 * Manages opt-in OS component enablement and revocation after explicit disclosure.
 * Optional OS listeners/services remain disabled by default until user opt-in.
 */
object AutonomyConsentManager {
    private const val PREFS = "zalmoxis_autonomy_consent"

    fun hasNotificationConsent(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean("notification_consent", false)

    fun setNotificationListenerOptIn(context: Context, enabled: Boolean, userDisclosed: Boolean) {
        if (enabled) {
            require(userDisclosed) { "Explicit user disclosure acknowledgment is required before enabling Notification Listener." }
        }
        val appCtx = context.applicationContext
        appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean("notification_consent", enabled).apply()
        if (!enabled) NotificationCommitmentTriage.clearAll()
        val state = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        runCatching {
            appCtx.packageManager.setComponentEnabledSetting(
                ComponentName(appCtx, ZalmoxisNotificationListenerService::class.java),
                state,
                PackageManager.DONT_KILL_APP,
            )
        }
        if (enabled) NotificationCommitmentTriage.attachListener(appCtx)
    }

    fun setOptionalServiceOptIn(
        context: Context,
        serviceClassName: String,
        consentKey: String,
        enabled: Boolean,
        userDisclosed: Boolean,
        playEditionRestricted: Boolean = false,
    ) {
        if (enabled) {
            require(!playEditionRestricted) { "This optional automation service is disabled in the Google Play edition." }
            require(userDisclosed) { "Explicit user disclosure acknowledgment is required before enabling $serviceClassName." }
        }
        val appCtx = context.applicationContext
        appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(consentKey, enabled).apply()
        val state = if (enabled && !playEditionRestricted) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        runCatching {
            appCtx.packageManager.setComponentEnabledSetting(
                ComponentName(appCtx, serviceClassName),
                state,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
