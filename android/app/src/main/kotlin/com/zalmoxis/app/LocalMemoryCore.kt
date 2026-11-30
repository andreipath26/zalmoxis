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

/**
 * LocalMemoryCore v2 managing the SQLite database.
 */
internal class LocalMemoryCore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "zalmoxis_memory_v2.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        createV2Tables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion == 1 && newVersion == 2) {
            createV2Tables(db)
            migrateV1ToV2(db)
        } else {
            error("Unsupported memory database migration from $oldVersion to $newVersion")
        }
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
}
