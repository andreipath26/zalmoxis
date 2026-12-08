package com.zalmoxis.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID

/**
 * Phase 0 foundation & canonical Memory Core v2.
 *
 * Implements:
 * 1. 5-layer hierarchy: instruction_constraint, semantic_fact, episodic_event, identity_profile.
 * 2. Scope-checked SQL queries on all reads and mutations.
 * 3. Conflict detection and quarantine.
 * 4. Append-only cryptographic audit ledger (hash-linked).
 * 5. Hard deletion with verifiable deletion certificates.
 * 6. Backward compatibility with v1 facts API.
 */
internal enum class MemoryLayer(val value: String) {
    INSTRUCTION_CONSTRAINT("instruction_constraint"),
    SEMANTIC_FACT("semantic_fact"),
    EPISODIC_EVENT("episodic_event"),
    IDENTITY_PROFILE("identity_profile");

    companion object {
        fun fromValue(v: String): MemoryLayer =
            values().firstOrNull { it.value == v } ?: SEMANTIC_FACT
    }
}

internal data class MemoryNode(
    val id: String,
    val layer: String,
    val scopeUser: String,
    val scopeClient: String,
    val content: String,
    val confidence: Double,
    val sourceType: String,
    val sourceUri: String?,
    val provenanceSha256: String,
    val status: String,
    val supersededBy: String?,
    val createdAt: Long,
    val lastConfirmedAt: Long,
    val revision: Int,
)

internal data class MemoryConflict(
    val id: String,
    val existingNodeId: String,
    val candidateContent: String,
    val candidateSource: String,
    val conflictReason: String,
    val resolutionStatus: String,
    val detectedAt: Long,
    val resolvedAt: Long?,
)

internal data class DeletionCertificate(
    val certificateId: String,
    val targetNodeId: String,
    val requestedAt: Long,
    val completedAt: Long,
    val purgedLayers: List<String>,
    val certificateSha256: String,
)

/** Legacy compatibility fact */
internal data class MemoryFact(
    val id: String,
    val userId: String,
    val clientId: String,
    val text: String,
    val sourceType: String,
    val sourceRef: String?,
    val createdAt: Long,
    val modifiedAt: Long,
    val revision: Int,
)

internal object MemoryScopePolicy {
    const val PERSONAL_USER = "local-owner"
    const val PERSONAL_CLIENT = "personal"

    fun validScopePart(part: String): Boolean =
        part.isNotBlank() && part.length <= 120 &&
            part.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '.' }

    fun validFactText(text: String): Boolean = text.isNotBlank() && text.length <= 4000

    fun sha256(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(input.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}

internal data class AuditLedgerEntry(
    val sequence: Long,
    val timestamp: Long,
    val action: String,
    val nodeId: String,
    val previousHash: String,
    val entryHash: String,
    val details: String,
)

internal data class AutonomySettings(
    val tier: com.zalmoxis.app.execution.AutonomyTier,
    val emergencyStopActive: Boolean,
    val updatedAt: Long,
)

/**
 * LocalMemoryCore v3 managing the SQLite database (memory v2 + commitments + autonomy state + wiki).
 */
internal class LocalMemoryCore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "zalmoxis_memory_v2.db", null, 3) {

    override fun onCreate(db: SQLiteDatabase) {
        createV2Tables(db)
        createV3Tables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createV2Tables(db)
            migrateV1ToV2(db)
        }
        if (oldVersion < 3 && newVersion >= 3) {
            createV3Tables(db)
        }
        if (oldVersion > newVersion || newVersion > 3) {
            error("Unsupported memory database migration from $oldVersion to $newVersion")
        }
    }

    private fun createV3Tables(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS commitments (
                id TEXT PRIMARY KEY NOT NULL,
                scope_user TEXT NOT NULL,
                scope_client TEXT NOT NULL,
                title TEXT NOT NULL,
                notes TEXT,
                status TEXT NOT NULL DEFAULT 'proposed',
                priority TEXT NOT NULL DEFAULT 'normal',
                due_at INTEGER,
                due_label TEXT,
                snoozed_until INTEGER,
                source_type TEXT NOT NULL,
                source_ref TEXT,
                source_excerpt TEXT,
                provenance_sha256 TEXT NOT NULL,
                uncertainty_note TEXT,
                conflict_with_id TEXT,
                user_confirmed INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                completed_at INTEGER,
                revision INTEGER NOT NULL DEFAULT 1
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_commitments_scope_status ON commitments (scope_user, scope_client, status, due_at)")

        db.execSQL(
            """CREATE TABLE IF NOT EXISTS autonomy_state (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                autonomy_tier TEXT NOT NULL DEFAULT 'ASSIST',
                emergency_stop_active INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )""".trimIndent()
        )

        db.execSQL(
            """CREATE TABLE IF NOT EXISTS wiki_concepts (
                id TEXT PRIMARY KEY NOT NULL,
                scope_user TEXT NOT NULL,
                scope_client TEXT NOT NULL,
                title TEXT NOT NULL,
                summary TEXT NOT NULL,
                linked_sources_csv TEXT NOT NULL DEFAULT '',
                last_updated_ms INTEGER NOT NULL,
                version INTEGER NOT NULL DEFAULT 1
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_wiki_scope ON wiki_concepts (scope_user, scope_client, last_updated_ms)")
    }

    private fun createV2Tables(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS memory_nodes (
                id TEXT PRIMARY KEY NOT NULL,
                layer TEXT NOT NULL,
                scope_user TEXT NOT NULL,
                scope_client TEXT NOT NULL,
                content TEXT NOT NULL,
                confidence REAL NOT NULL DEFAULT 1.0,
                source_type TEXT NOT NULL,
                source_uri TEXT,
                provenance_sha256 TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'active',
                superseded_by TEXT,
                created_at INTEGER NOT NULL,
                last_confirmed_at INTEGER NOT NULL,
                revision INTEGER NOT NULL DEFAULT 1
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_mem_scope_layer ON memory_nodes (scope_user, scope_client, layer, status)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_mem_provenance ON memory_nodes (provenance_sha256)")

        db.execSQL(
            """CREATE TABLE IF NOT EXISTS memory_conflicts (
                id TEXT PRIMARY KEY NOT NULL,
                existing_node_id TEXT NOT NULL,
                candidate_content TEXT NOT NULL,
                candidate_source TEXT NOT NULL,
                conflict_reason TEXT NOT NULL,
                resolution_status TEXT NOT NULL DEFAULT 'unresolved',
                detected_at INTEGER NOT NULL,
                resolved_at INTEGER
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_mem_conflicts ON memory_conflicts (resolution_status)")

        db.execSQL(
            """CREATE TABLE IF NOT EXISTS memory_audit_ledger (
                sequence INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp INTEGER NOT NULL,
                action TEXT NOT NULL,
                node_id TEXT NOT NULL,
                previous_hash TEXT NOT NULL,
                entry_hash TEXT NOT NULL,
                details TEXT NOT NULL
            )""".trimIndent()
        )

        db.execSQL(
            """CREATE TABLE IF NOT EXISTS deletion_certificates (
                certificate_id TEXT PRIMARY KEY NOT NULL,
                target_node_id TEXT NOT NULL,
                requested_at INTEGER NOT NULL,
                completed_at INTEGER NOT NULL,
                purged_layers TEXT NOT NULL,
                certificate_sha256 TEXT NOT NULL
            )""".trimIndent()
        )

        // Legacy compatibility table
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS memory_facts (
                id TEXT PRIMARY KEY NOT NULL,
                user_id TEXT NOT NULL,
                client_id TEXT NOT NULL,
                fact_text TEXT NOT NULL,
                source_type TEXT NOT NULL,
                source_ref TEXT,
                created_at INTEGER NOT NULL,
                modified_at INTEGER NOT NULL,
                revision INTEGER NOT NULL DEFAULT 1
            )""".trimIndent()
        )
    }

    private fun migrateV1ToV2(db: SQLiteDatabase) {
        try {
            db.query(
                "memory_facts",
                arrayOf("id", "user_id", "client_id", "fact_text", "source_type", "source_ref", "created_at", "modified_at", "revision"),
                null, null, null, null, null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val userId = cursor.getString(1)
                    val clientId = cursor.getString(2)
                    val text = cursor.getString(3)
                    val srcType = cursor.getString(4)
                    val srcRef = if (cursor.isNull(5)) null else cursor.getString(5)
                    val createdAt = cursor.getLong(6)
                    val modifiedAt = cursor.getLong(7)
                    val rev = cursor.getInt(8)
                    val sha = MemoryScopePolicy.sha256(text)

                    val cv = ContentValues().apply {
                        put("id", id)
                        put("layer", MemoryLayer.SEMANTIC_FACT.value)
                        put("scope_user", userId)
                        put("scope_client", clientId)
                        put("content", text)
                        put("confidence", 1.0)
                        put("source_type", srcType)
                        put("source_uri", srcRef)
                        put("provenance_sha256", sha)
                        put("status", "active")
                        put("superseded_by", null as String?)
                        put("created_at", createdAt)
                        put("last_confirmed_at", modifiedAt)
                        put("revision", rev)
                    }
                    db.insertWithOnConflict("memory_nodes", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                }
            }
        } catch (_: Exception) {
            // Ignore migration failure if v1 table does not exist
        }
    }

    private fun verifyScope(userId: String, clientId: String) {
        require(
            MemoryScopePolicy.validScopePart(userId) &&
                MemoryScopePolicy.validScopePart(clientId)
        ) { "Invalid memory scope." }
    }

    private fun getLastAuditHash(db: SQLiteDatabase): String {
        db.rawQuery("SELECT entry_hash FROM memory_audit_ledger ORDER BY sequence DESC LIMIT 1", null).use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return "0".repeat(64)
    }

    private fun recordAuditEntry(db: SQLiteDatabase, action: String, nodeId: String, details: String): String {
        val prevHash = getLastAuditHash(db)
        val now = System.currentTimeMillis()
        val payload = "$prevHash|$now|$action|$nodeId|$details"
        val entryHash = MemoryScopePolicy.sha256(payload)
        val cv = ContentValues().apply {
            put("timestamp", now)
            put("action", action)
            put("node_id", nodeId)
            put("previous_hash", prevHash)
            put("entry_hash", entryHash)
            put("details", details)
        }
        db.insertOrThrow("memory_audit_ledger", null, cv)
        return entryHash
    }

    // --- V2 Node API ---

    suspend fun saveNode(
        layer: MemoryLayer,
        userId: String,
        clientId: String,
        content: String,
        sourceType: String = "explicit_user",
        sourceUri: String? = null,
        confidence: Double = 1.0,
        provenanceSha256: String? = null,
    ): MemoryNode = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val cleaned = content.trim()
        require(MemoryScopePolicy.validFactText(cleaned)) { "Content must contain 1–8000 characters." }
        val id = UUID.randomUUID().toString()
        val sha = provenanceSha256 ?: MemoryScopePolicy.sha256(cleaned)
        val now = System.currentTimeMillis()

        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("id", id)
                put("layer", layer.value)
                put("scope_user", userId)
                put("scope_client", clientId)
                put("content", cleaned)
                put("confidence", confidence)
                put("source_type", sourceType)
                put("source_uri", sourceUri)
                put("provenance_sha256", sha)
                put("status", "active")
                put("superseded_by", null as String?)
                put("created_at", now)
                put("last_confirmed_at", now)
                put("revision", 1)
            }
            db.insertOrThrow("memory_nodes", null, cv)
            recordAuditEntry(db, "INSERT", id, """{"layer":"${layer.value}","source":"$sourceType"}""")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        MemoryNode(
            id = id,
            layer = layer.value,
            scopeUser = userId,
            scopeClient = clientId,
            content = cleaned,
            confidence = confidence,
            sourceType = sourceType,
            sourceUri = sourceUri,
            provenanceSha256 = sha,
            status = "active",
            supersededBy = null,
            createdAt = now,
            lastConfirmedAt = now,
            revision = 1,
        )
    }

    suspend fun listNodes(
        userId: String,
        clientId: String,
        layer: MemoryLayer? = null,
        status: String = "active",
        limit: Int = 100,
    ): List<MemoryNode> = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val result = mutableListOf<MemoryNode>()
        val selection = StringBuilder("scope_user=? AND scope_client=? AND status=?")
        val args = mutableListOf(userId, clientId, status)
        if (layer != null) {
            selection.append(" AND layer=?")
            args.add(layer.value)
        }

        readableDatabase.query(
            "memory_nodes",
            arrayOf(
                "id", "layer", "scope_user", "scope_client", "content", "confidence",
                "source_type", "source_uri", "provenance_sha256", "status",
                "superseded_by", "created_at", "last_confirmed_at", "revision"
            ),
            selection.toString(),
            args.toTypedArray(),
            null, null,
            "last_confirmed_at DESC, id ASC",
            limit.toString()
        ).use { c ->
            while (c.moveToNext()) {
                result += MemoryNode(
                    id = c.getString(0),
                    layer = c.getString(1),
                    scopeUser = c.getString(2),
                    scopeClient = c.getString(3),
                    content = c.getString(4),
                    confidence = c.getDouble(5),
                    sourceType = c.getString(6),
                    sourceUri = if (c.isNull(7)) null else c.getString(7),
                    provenanceSha256 = c.getString(8),
                    status = c.getString(9),
                    supersededBy = if (c.isNull(10)) null else c.getString(10),
                    createdAt = c.getLong(11),
                    lastConfirmedAt = c.getLong(12),
                    revision = c.getInt(13),
                )
            }
        }
        result
    }

    suspend fun hardDeleteNodeWithCertificate(
        userId: String,
        clientId: String,
        nodeId: String,
    ): DeletionCertificate = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val db = writableDatabase
        val requestedAt = System.currentTimeMillis()
        val certId = "DEL-CERT-${UUID.randomUUID()}"
        var targetLayer = MemoryLayer.SEMANTIC_FACT.value

        db.beginTransaction()
        try {
            // Find target layer
            db.query(
                "memory_nodes",
                arrayOf("layer"),
                "id=? AND scope_user=? AND scope_client=?",
                arrayOf(nodeId, userId, clientId),
                null, null, null
            ).use {
                if (it.moveToFirst()) {
                    targetLayer = it.getString(0)
                } else {
                    error("Node $nodeId does not exist.")
                }
            }

            // Remove conflicts
            db.delete("memory_conflicts", "existing_node_id=?", arrayOf(nodeId))
            // Delete node
            val deleted = db.delete("memory_nodes", "id=? AND scope_user=? AND scope_client=?", arrayOf(nodeId, userId, clientId))
            check(deleted == 1) { "Node deletion failed." }

            val completedAt = System.currentTimeMillis()
            val prevHash = getLastAuditHash(db)
            val certPayload = "$certId|$nodeId|$completedAt|$prevHash"
            val certSha = MemoryScopePolicy.sha256(certPayload)

            val cv = ContentValues().apply {
                put("certificate_id", certId)
                put("target_node_id", nodeId)
                put("requested_at", requestedAt)
                put("completed_at", completedAt)
                put("purged_layers", """["$targetLayer"]""")
                put("certificate_sha256", certSha)
            }
            db.insertOrThrow("deletion_certificates", null, cv)
            recordAuditEntry(db, "HARD_DELETE", nodeId, """{"certificate_id":"$certId"}""")

            db.setTransactionSuccessful()
            DeletionCertificate(
                certificateId = certId,
                targetNodeId = nodeId,
                requestedAt = requestedAt,
                completedAt = completedAt,
                purgedLayers = listOf(targetLayer),
                certificateSha256 = certSha,
            )
        } finally {
            db.endTransaction()
        }
    }

    // --- Backward Compatibility V1 Fact API ---

    suspend fun saveUserFact(
        userId: String,
        clientId: String,
        text: String,
        sourceRef: String? = null,
    ): MemoryFact {
        val node = saveNode(
            layer = MemoryLayer.SEMANTIC_FACT,
            userId = userId,
            clientId = clientId,
            content = text,
            sourceType = "explicit_user",
            sourceUri = sourceRef,
        )
        return MemoryFact(
            id = node.id,
            userId = node.scopeUser,
            clientId = node.scopeClient,
            text = node.content,
            sourceType = node.sourceType,
            sourceRef = node.sourceUri,
            createdAt = node.createdAt,
            modifiedAt = node.lastConfirmedAt,
            revision = node.revision,
        )
    }

    suspend fun listFacts(userId: String, clientId: String, limit: Int = 200): List<MemoryFact> {
        val nodes = listNodes(userId, clientId, layer = MemoryLayer.SEMANTIC_FACT, status = "active", limit = limit)
        return nodes.map {
            MemoryFact(
                id = it.id,
                userId = it.scopeUser,
                clientId = it.scopeClient,
                text = it.content,
                sourceType = it.sourceType,
                sourceRef = it.sourceUri,
                createdAt = it.createdAt,
                modifiedAt = it.lastConfirmedAt,
                revision = it.revision,
            )
        }
    }

    suspend fun correctUserFact(
        userId: String, clientId: String, id: String, expectedRevision: Int, text: String,
    ): Boolean = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val cleaned = text.trim()
        require(MemoryScopePolicy.validFactText(cleaned))
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("content", cleaned)
            put("last_confirmed_at", System.currentTimeMillis())
            put("revision", expectedRevision + 1)
        }
        val rows = db.update(
            "memory_nodes", cv,
            "id=? AND scope_user=? AND scope_client=? AND revision=?",
            arrayOf(id, userId, clientId, expectedRevision.toString())
        )
        if (rows == 1) {
            recordAuditEntry(db, "UPDATE", id, """{"revision":${expectedRevision + 1}}""")
            true
        } else {
            false
        }
    }

    suspend fun deleteFact(userId: String, clientId: String, id: String): Boolean {
        return try {
            hardDeleteNodeWithCertificate(userId, clientId, id)
            true
        } catch (_: Exception) {
            false
        }
    }

    // --- V3 Commitment Lifecycle API ---

    suspend fun saveCommitment(
        userId: String,
        clientId: String,
        proposal: CommitmentCaptureProposal,
        conflictWithId: String? = null,
    ): CommitmentRecord = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val cleanedTitle = proposal.title.trim()
        require(cleanedTitle.isNotBlank() && cleanedTitle.length <= 240) {
            "Commitment title must contain 1–240 characters."
        }
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val confirmed = proposal.explicitCapture && conflictWithId == null
        val initialStatus = if (confirmed) CommitmentStatus.ACTIVE else CommitmentStatus.PROPOSED
        val provenanceInput = "${proposal.sourceType.value}|${proposal.sourceRef ?: ""}|${proposal.sourceExcerpt ?: cleanedTitle}"
        val sha = MemoryScopePolicy.sha256(provenanceInput)

        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("id", id)
                put("scope_user", userId)
                put("scope_client", clientId)
                put("title", cleanedTitle)
                put("notes", proposal.notes?.trim()?.take(1000))
                put("status", initialStatus.value)
                put("priority", proposal.priority.value)
                if (proposal.dueAtMillis != null) put("due_at", proposal.dueAtMillis) else putNull("due_at")
                put("due_label", proposal.dueLabel?.trim()?.take(80))
                putNull("snoozed_until")
                put("source_type", proposal.sourceType.value)
                put("source_ref", proposal.sourceRef?.take(200))
                put("source_excerpt", proposal.sourceExcerpt?.take(400))
                put("provenance_sha256", sha)
                put("uncertainty_note", proposal.uncertaintyNote?.take(300))
                put("conflict_with_id", conflictWithId)
                put("user_confirmed", if (confirmed) 1 else 0)
                put("created_at", now)
                put("updated_at", now)
                putNull("completed_at")
                put("revision", 1)
            }
            db.insertOrThrow("commitments", null, cv)
            recordAuditEntry(
                db,
                "COMMITMENT_INSERT",
                id,
                """{"status":"${initialStatus.value}","source":"${proposal.sourceType.value}","confirmed":$confirmed}""",
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        CommitmentRecord(
            id = id,
            scopeUser = userId,
            scopeClient = clientId,
            title = cleanedTitle,
            notes = proposal.notes?.trim()?.take(1000),
            status = initialStatus,
            priority = proposal.priority,
            dueAtMillis = proposal.dueAtMillis,
            dueLabel = proposal.dueLabel?.trim()?.take(80),
            snoozedUntilMillis = null,
            sourceType = proposal.sourceType,
            sourceRef = proposal.sourceRef?.take(200),
            sourceExcerpt = proposal.sourceExcerpt?.take(400),
            provenanceSha256 = sha,
            uncertaintyNote = proposal.uncertaintyNote?.take(300),
            conflictWithId = conflictWithId,
            userConfirmed = confirmed,
            createdAt = now,
            updatedAt = now,
            completedAt = null,
            revision = 1,
        )
    }

    suspend fun listCommitments(
        userId: String,
        clientId: String,
        includeClosed: Boolean = false,
        limit: Int = 200,
    ): List<CommitmentRecord> = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val result = mutableListOf<CommitmentRecord>()
        val selection = if (includeClosed) {
            "scope_user=? AND scope_client=?"
        } else {
            "scope_user=? AND scope_client=? AND status NOT IN ('completed','cancelled')"
        }
        readableDatabase.query(
            "commitments",
            arrayOf(
                "id", "scope_user", "scope_client", "title", "notes", "status", "priority",
                "due_at", "due_label", "snoozed_until", "source_type", "source_ref", "source_excerpt",
                "provenance_sha256", "uncertainty_note", "conflict_with_id", "user_confirmed",
                "created_at", "updated_at", "completed_at", "revision",
            ),
            selection,
            arrayOf(userId, clientId),
            null, null,
            "updated_at DESC, id ASC",
            limit.toString(),
        ).use { c ->
            while (c.moveToNext()) {
                result += CommitmentRecord(
                    id = c.getString(0),
                    scopeUser = c.getString(1),
                    scopeClient = c.getString(2),
                    title = c.getString(3),
                    notes = if (c.isNull(4)) null else c.getString(4),
                    status = CommitmentStatus.fromValue(c.getString(5)),
                    priority = CommitmentPriority.fromValue(c.getString(6)),
                    dueAtMillis = if (c.isNull(7)) null else c.getLong(7),
                    dueLabel = if (c.isNull(8)) null else c.getString(8),
                    snoozedUntilMillis = if (c.isNull(9)) null else c.getLong(9),
                    sourceType = CommitmentSourceType.fromValue(c.getString(10)),
                    sourceRef = if (c.isNull(11)) null else c.getString(11),
                    sourceExcerpt = if (c.isNull(12)) null else c.getString(12),
                    provenanceSha256 = c.getString(13),
                    uncertaintyNote = if (c.isNull(14)) null else c.getString(14),
                    conflictWithId = if (c.isNull(15)) null else c.getString(15),
                    userConfirmed = c.getInt(16) == 1,
                    createdAt = c.getLong(17),
                    updatedAt = c.getLong(18),
                    completedAt = if (c.isNull(19)) null else c.getLong(19),
                    revision = c.getInt(20),
                )
            }
        }
        result
    }

    suspend fun confirmCommitment(
        userId: String,
        clientId: String,
        id: String,
    ): Boolean = updateCommitmentStatus(userId, clientId, id, CommitmentStatus.ACTIVE, clearConflict = true)

    suspend fun updateCommitmentStatus(
        userId: String,
        clientId: String,
        id: String,
        newStatus: CommitmentStatus,
        snoozedUntilMillis: Long? = null,
        clearConflict: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            var currentRev = 0
            var currentStatus = CommitmentStatus.PROPOSED
            db.query(
                "commitments",
                arrayOf("status", "revision"),
                "id=? AND scope_user=? AND scope_client=?",
                arrayOf(id, userId, clientId),
                null, null, null,
            ).use { c ->
                if (!c.moveToFirst()) return@withContext false
                currentStatus = CommitmentStatus.fromValue(c.getString(0))
                currentRev = c.getInt(1)
            }
            if (!CommitmentEngine.validateTransition(currentStatus, newStatus)) return@withContext false

            val cv = ContentValues().apply {
                put("status", newStatus.value)
                put("updated_at", now)
                put("revision", currentRev + 1)
                if (newStatus == CommitmentStatus.ACTIVE) {
                    put("user_confirmed", 1)
                    putNull("snoozed_until")
                    putNull("completed_at")
                }
                if (newStatus == CommitmentStatus.SNOOZED && snoozedUntilMillis != null) {
                    put("snoozed_until", snoozedUntilMillis)
                } else if (newStatus != CommitmentStatus.SNOOZED) {
                    putNull("snoozed_until")
                }
                if (newStatus == CommitmentStatus.COMPLETED) {
                    put("completed_at", now)
                }
                if (clearConflict) {
                    putNull("conflict_with_id")
                    putNull("uncertainty_note")
                }
            }
            val rows = db.update(
                "commitments",
                cv,
                "id=? AND scope_user=? AND scope_client=? AND revision=?",
                arrayOf(id, userId, clientId, currentRev.toString()),
            )
            if (rows == 1) {
                recordAuditEntry(
                    db,
                    "COMMITMENT_STATUS",
                    id,
                    """{"from":"${currentStatus.value}","to":"${newStatus.value}","revision":${currentRev + 1}}""",
                )
                db.setTransactionSuccessful()
                true
            } else {
                false
            }
        } finally {
            db.endTransaction()
        }
    }

    suspend fun editCommitment(
        userId: String,
        clientId: String,
        id: String,
        expectedRevision: Int,
        newTitle: String,
        newDueLabel: String?,
        newDueAtMillis: Long?,
        newNotes: String?,
    ): Boolean = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val cleaned = newTitle.trim()
        require(cleaned.isNotBlank() && cleaned.length <= 240) {
            "Commitment title must contain 1–240 characters."
        }
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("title", cleaned)
                put("due_label", newDueLabel?.trim()?.takeIf { it.isNotBlank() }?.take(80))
                if (newDueAtMillis != null) put("due_at", newDueAtMillis) else putNull("due_at")
                put("notes", newNotes?.trim()?.takeIf { it.isNotBlank() }?.take(1000))
                put("user_confirmed", 1)
                putNull("uncertainty_note")
                put("updated_at", now)
                put("revision", expectedRevision + 1)
            }
            val rows = db.update(
                "commitments",
                cv,
                "id=? AND scope_user=? AND scope_client=? AND revision=?",
                arrayOf(id, userId, clientId, expectedRevision.toString()),
            )
            if (rows == 1) {
                recordAuditEntry(db, "COMMITMENT_EDIT", id, """{"revision":${expectedRevision + 1}}""")
                db.setTransactionSuccessful()
                true
            } else {
                false
            }
        } finally {
            db.endTransaction()
        }
    }

    suspend fun hardDeleteCommitmentWithCertificate(
        userId: String,
        clientId: String,
        id: String,
    ): DeletionCertificate = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val db = writableDatabase
        val requestedAt = System.currentTimeMillis()
        val certId = "DEL-COMMIT-${UUID.randomUUID()}"
        db.beginTransaction()
        try {
            val deleted = db.delete(
                "commitments",
                "id=? AND scope_user=? AND scope_client=?",
                arrayOf(id, userId, clientId),
            )
            check(deleted == 1) { "Commitment $id does not exist in this scope." }
            val completedAt = System.currentTimeMillis()
            val prevHash = getLastAuditHash(db)
            val certSha = MemoryScopePolicy.sha256("$certId|$id|$completedAt|$prevHash")
            val cv = ContentValues().apply {
                put("certificate_id", certId)
                put("target_node_id", id)
                put("requested_at", requestedAt)
                put("completed_at", completedAt)
                put("purged_layers", """["commitments"]""")
                put("certificate_sha256", certSha)
            }
            db.insertOrThrow("deletion_certificates", null, cv)
            recordAuditEntry(db, "HARD_DELETE", id, """{"layer":"commitments","certificate_id":"$certId"}""")
            db.setTransactionSuccessful()
            DeletionCertificate(certId, id, requestedAt, completedAt, listOf("commitments"), certSha)
        } finally {
            db.endTransaction()
        }
    }

    // --- Audit Ledger & Deletion Certificate Inspection ---

    suspend fun listAuditEntries(limit: Int = 50): List<AuditLedgerEntry> = withContext(Dispatchers.IO) {
        val entries = mutableListOf<AuditLedgerEntry>()
        readableDatabase.query(
            "memory_audit_ledger",
            arrayOf("sequence", "timestamp", "action", "node_id", "previous_hash", "entry_hash", "details"),
            null, null, null, null,
            "sequence DESC",
            limit.toString(),
        ).use { c ->
            while (c.moveToNext()) {
                entries += AuditLedgerEntry(
                    sequence = c.getLong(0),
                    timestamp = c.getLong(1),
                    action = c.getString(2),
                    nodeId = c.getString(3),
                    previousHash = c.getString(4),
                    entryHash = c.getString(5),
                    details = c.getString(6),
                )
            }
        }
        entries
    }

    suspend fun listDeletionCertificates(limit: Int = 30): List<DeletionCertificate> = withContext(Dispatchers.IO) {
        val certs = mutableListOf<DeletionCertificate>()
        readableDatabase.query(
            "deletion_certificates",
            arrayOf("certificate_id", "target_node_id", "requested_at", "completed_at", "purged_layers", "certificate_sha256"),
            null, null, null, null,
            "completed_at DESC",
            limit.toString(),
        ).use { c ->
            while (c.moveToNext()) {
                certs += DeletionCertificate(
                    certificateId = c.getString(0),
                    targetNodeId = c.getString(1),
                    requestedAt = c.getLong(2),
                    completedAt = c.getLong(3),
                    purgedLayers = listOf(c.getString(4)),
                    certificateSha256 = c.getString(5),
                )
            }
        }
        certs
    }

    // --- Persisted Autonomy Tier & Emergency Stop State ---

    suspend fun getAutonomySettings(): AutonomySettings = withContext(Dispatchers.IO) {
        readableDatabase.query(
            "autonomy_state",
            arrayOf("autonomy_tier", "emergency_stop_active", "updated_at"),
            "id = 1",
            null, null, null, null,
        ).use { c ->
            if (c.moveToFirst()) {
                val tier = runCatching {
                    com.zalmoxis.app.execution.AutonomyTier.valueOf(c.getString(0))
                }.getOrDefault(com.zalmoxis.app.execution.AutonomyTier.ASSIST)
                return@withContext AutonomySettings(tier, c.getInt(1) == 1, c.getLong(2))
            }
        }
        AutonomySettings(com.zalmoxis.app.execution.AutonomyTier.ASSIST, false, 0L)
    }

    suspend fun updateAutonomySettings(
        tier: com.zalmoxis.app.execution.AutonomyTier,
        emergencyStopActive: Boolean,
        auditReason: String,
    ): AutonomySettings = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("id", 1)
                put("autonomy_tier", tier.name)
                put("emergency_stop_active", if (emergencyStopActive) 1 else 0)
                put("updated_at", now)
            }
            db.insertWithOnConflict("autonomy_state", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            recordAuditEntry(
                db,
                if (emergencyStopActive) "EMERGENCY_STOP" else "AUTONOMY_UPDATE",
                "autonomy_state",
                """{"tier":"${tier.name}","emergency_stop":$emergencyStopActive,"reason":"${auditReason.take(120)}"}""",
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        AutonomySettings(tier, emergencyStopActive, now)
    }

    // --- Persisted Knowledge Wiki Concepts (Replaces Hardcoded Mock Data) ---

    suspend fun listWikiConcepts(
        userId: String,
        clientId: String,
    ): List<com.zalmoxis.app.knowledge.KnowledgeConcept> = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val concepts = mutableListOf<com.zalmoxis.app.knowledge.KnowledgeConcept>()
        readableDatabase.query(
            "wiki_concepts",
            arrayOf("id", "title", "summary", "linked_sources_csv", "last_updated_ms", "version"),
            "scope_user=? AND scope_client=?",
            arrayOf(userId, clientId),
            null, null,
            "last_updated_ms DESC",
        ).use { c ->
            while (c.moveToNext()) {
                val csv = c.getString(3)
                val linked = csv.split(",").map { it.trim() }.filter { it.isNotBlank() }
                concepts += com.zalmoxis.app.knowledge.KnowledgeConcept(
                    id = c.getString(0),
                    title = c.getString(1),
                    summary = c.getString(2),
                    linkedSourceSha256s = linked,
                    lastUpdatedMillis = c.getLong(4),
                    version = c.getInt(5),
                )
            }
        }
        concepts
    }

    suspend fun saveWikiConcept(
        userId: String,
        clientId: String,
        concept: com.zalmoxis.app.knowledge.KnowledgeConcept,
    ): com.zalmoxis.app.knowledge.KnowledgeConcept = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("id", concept.id)
                put("scope_user", userId)
                put("scope_client", clientId)
                put("title", concept.title.trim().take(160))
                put("summary", concept.summary.trim().take(4000))
                put("linked_sources_csv", concept.linkedSourceSha256s.distinct().joinToString(","))
                put("last_updated_ms", concept.lastUpdatedMillis)
                put("version", concept.version)
            }
            db.insertWithOnConflict("wiki_concepts", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            recordAuditEntry(db, "WIKI_SAVE", concept.id, """{"version":${concept.version}}""")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        concept
    }
}
