package com.zalmoxis.app.air

import java.security.MessageDigest

/**
 * Air-Adapted Packaging, Content-Bound Approvals, Checkpointing & Resident Metrics (#4, #21, #22, #24).
 */

// #4: Content-Bound Skill Approval & Instant Revocation
class ContentBoundSkillApprovals {
    private val approvedHashesByName = linkedMapOf<String, String>()

    fun approveSkill(name: String, contentSha256: String) {
        approvedHashesByName[name] = contentSha256
    }

    fun isApproved(name: String, currentContentSha256: String): Boolean =
        approvedHashesByName[name]?.equals(currentContentSha256, ignoreCase = true) == true

    fun revokeSkill(name: String) {
        approvedHashesByName.remove(name)
    }
}

// #21: Portable SHA-256-Verified Knowledge / Classifier Package (.zalmoxispkg)
data class KnowledgePackageManifest(val packageId: String, val version: String, val payloadSha256: String)

object PortableKnowledgePackage {
    fun verifyManifest(manifest: KnowledgePackageManifest, payloadBytes: ByteArray): Boolean {
        val actual = MessageDigest.getInstance("SHA-256").digest(payloadBytes).joinToString("") { "%02x".format(it) }
        return actual.equals(manifest.payloadSha256, ignoreCase = true)
    }
}

// #22: Incremental State Checkpointing
data class IngestionCheckpoint(val jobId: String, val cursorIndex: Int, val updatedAtMs: Long)

class IncrementalCheckpointStore {
    private val checkpoints = linkedMapOf<String, IngestionCheckpoint>()

    fun save(checkpoint: IngestionCheckpoint) {
        checkpoints[checkpoint.jobId] = checkpoint
    }

    fun load(jobId: String): IngestionCheckpoint? = checkpoints[jobId]
}

// #24: Resident Runtime Metrics (fast-path hit rate, SLM calls, abstentions)
class ResidentRuntimeMetrics {
    var totalRequests: Int = 0
        private set
    var fastPathHits: Int = 0
        private set
    var slmCalls: Int = 0
        private set
    var abstentions: Int = 0
        private set

    fun recordFastPathHit() { totalRequests++; fastPathHits++ }
    fun recordSlmCall() { totalRequests++; slmCalls++ }
    fun recordAbstention() { totalRequests++; abstentions++ }

    val fastPathHitRate: Double
        get() = if (totalRequests == 0) 0.0 else fastPathHits.toDouble() / totalRequests
}
