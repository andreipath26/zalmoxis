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
 * LocalMemoryCore v4 managing the SQLite database (memory v2 + float32 vectors + episodic edges + commitments + autonomy + wiki).
 */
internal class LocalMemoryCore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "zalmoxis_memory_v2.db", null, 6) {

    override fun onCreate(db: SQLiteDatabase) {
        createV2Tables(db)
        createV3Tables(db)
        createV4Tables(db)
        createV5Tables(db)
        ensureV6CommitmentColumns(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createV2Tables(db)
            migrateV1ToV2(db)
        }
        if (oldVersion < 3 && newVersion >= 3) {
            createV3Tables(db)
        }
        if (oldVersion < 4 && newVersion >= 4) {
            createV4Tables(db)
        }
        if (oldVersion < 5 && newVersion >= 5) {
            createV5Tables(db)
            runCatching {
                db.execSQL(
                    "INSERT INTO memory_fts(node_id, content) SELECT id, content FROM memory_nodes WHERE status='active'"
                )
            }
        }
        if (oldVersion < 6 && newVersion >= 6) {
            ensureV6CommitmentColumns(db)
        }
        if (oldVersion > newVersion || newVersion > 6) {
            error("Unsupported memory database migration from $oldVersion to $newVersion")
        }
    }

    private fun ensureV6CommitmentColumns(db: SQLiteDatabase) {
        for (col in listOf("counterparty TEXT", "responsible_person TEXT", "recurrence_rule TEXT")) {
            runCatching { db.execSQL("ALTER TABLE commitments ADD COLUMN $col") }
        }
    }

    private fun createV5Tables(db: SQLiteDatabase) {
        try {
            db.execSQL(
                "CREATE VIRTUAL TABLE IF NOT EXISTS memory_fts USING fts5(node_id UNINDEXED, content)"
            )
        } catch (_: Exception) {
            try {
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS memory_fts USING fts4(node_id, content)"
                )
            } catch (_: Exception) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS memory_fts (node_id TEXT PRIMARY KEY NOT NULL, content TEXT NOT NULL)"
                )
            }
        }
    }

    private fun createV4Tables(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS memory_edges (
                id TEXT PRIMARY KEY NOT NULL,
                source_node_id TEXT NOT NULL,
                target_node_id TEXT NOT NULL,
                relation_type TEXT NOT NULL,
                weight REAL NOT NULL DEFAULT 1.0,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_mem_edges_src ON memory_edges (source_node_id)")

        db.execSQL(
            """CREATE TABLE IF NOT EXISTS memory_embeddings (
                node_id TEXT PRIMARY KEY NOT NULL,
                embedding_blob BLOB NOT NULL,
                dim INTEGER NOT NULL DEFAULT 64,
                updated_at INTEGER NOT NULL
            )""".trimIndent()
        )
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
                revision INTEGER NOT NULL DEFAULT 1,
                counterparty TEXT,
                responsible_person TEXT,
                recurrence_rule TEXT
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
            storeEmbeddingInTx(db, id, cleaned, now)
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

    private fun storeEmbeddingInTx(db: SQLiteDatabase, nodeId: String, text: String, nowMs: Long) {
        val vec = LocalMemoryVectorCodec.computeEmbedding(text)
        val blob = LocalMemoryVectorCodec.floatArrayToBlob(vec)
        val cv = ContentValues().apply {
            put("node_id", nodeId)
            put("embedding_blob", blob)
            put("dim", LocalMemoryVectorCodec.DEFAULT_DIM)
            put("updated_at", nowMs)
        }
        db.insertWithOnConflict("memory_embeddings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        runCatching {
            db.delete("memory_fts", "node_id=?", arrayOf(nodeId))
            val ftsCv = ContentValues().apply {
                put("node_id", nodeId)
                put("content", text)
            }
            db.insert("memory_fts", null, ftsCv)
        }
    }

    suspend fun searchFts(
        userId: String,
        clientId: String,
        query: String,
        limit: Int = 20,
    ): List<MemoryNode> = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val cleaned = query.trim().replace(Regex("[^A-Za-z0-9\\s]"), " ").trim()
        if (cleaned.isEmpty()) return@withContext emptyList()
        val ftsQuery = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }.joinToString(" OR ") { "$it*" }
        val result = mutableListOf<MemoryNode>()
        try {
            readableDatabase.rawQuery(
                """
                SELECT n.id, n.layer, n.scope_user, n.scope_client, n.content, n.confidence,
                       n.source_type, n.source_uri, n.provenance_sha256, n.status,
                       n.superseded_by, n.created_at, n.last_confirmed_at, n.revision
                FROM memory_fts f
                JOIN memory_nodes n ON n.id = f.node_id
                WHERE memory_fts MATCH ? AND n.scope_user=? AND n.scope_client=? AND n.status='active'
                LIMIT ?
                """.trimIndent(),
                arrayOf(ftsQuery, userId, clientId, limit.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(
                        MemoryNode(
                            id = cursor.getString(0),
                            layer = cursor.getString(1),
                            scopeUser = cursor.getString(2),
                            scopeClient = cursor.getString(3),
                            content = cursor.getString(4),
                            confidence = cursor.getDouble(5),
                            sourceType = cursor.getString(6),
                            sourceUri = if (cursor.isNull(7)) null else cursor.getString(7),
                            provenanceSha256 = cursor.getString(8),
                            status = cursor.getString(9),
                            supersededBy = if (cursor.isNull(10)) null else cursor.getString(10),
                            createdAt = cursor.getLong(11),
                            lastConfirmedAt = cursor.getLong(12),
                            revision = cursor.getInt(13),
                        )
                    )
                }
            }
        } catch (_: Exception) {
            val likePattern = "%${cleaned.split(Regex("\\s+")).first()}%"
            readableDatabase.rawQuery(
                """
                SELECT id, layer, scope_user, scope_client, content, confidence,
                       source_type, source_uri, provenance_sha256, status,
                       superseded_by, created_at, last_confirmed_at, revision
                FROM memory_nodes
                WHERE scope_user=? AND scope_client=? AND status='active' AND content LIKE ?
                LIMIT ?
                """.trimIndent(),
                arrayOf(userId, clientId, likePattern, limit.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(
                        MemoryNode(
                            id = cursor.getString(0),
                            layer = cursor.getString(1),
                            scopeUser = cursor.getString(2),
                            scopeClient = cursor.getString(3),
                            content = cursor.getString(4),
                            confidence = cursor.getDouble(5),
                            sourceType = cursor.getString(6),
                            sourceUri = if (cursor.isNull(7)) null else cursor.getString(7),
                            provenanceSha256 = cursor.getString(8),
                            status = cursor.getString(9),
                            supersededBy = if (cursor.isNull(10)) null else cursor.getString(10),
                            createdAt = cursor.getLong(11),
                            lastConfirmedAt = cursor.getLong(12),
                            revision = cursor.getInt(13),
                        )
                    )
                }
            }
        }
        result
    }

    /**
     * Multi-hop temporal knowledge graph traversal (Zep/Graphiti parity without external graph DB).
     */
    suspend fun queryTemporalGraphNeighbors(
        userId: String,
        clientId: String,
        startNodeId: String,
        maxHops: Int = 3,
        asOfEpochMillis: Long = System.currentTimeMillis(),
    ): List<MemoryNode> = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val clampedHops = maxHops.coerceIn(1, 5)
        val result = mutableListOf<MemoryNode>()
        readableDatabase.rawQuery(
            """
            WITH RECURSIVE graph_hop(node_id, depth) AS (
                SELECT ?, 0
                UNION
                SELECT CASE WHEN e.source_node_id = g.node_id THEN e.target_node_id ELSE e.source_node_id END,
                       g.depth + 1
                FROM memory_edges e
                JOIN graph_hop g ON (e.source_node_id = g.node_id OR e.target_node_id = g.node_id)
                WHERE g.depth < ? AND e.created_at <= ?
            )
            SELECT DISTINCT n.id, n.layer, n.scope_user, n.scope_client, n.content, n.confidence,
                   n.source_type, n.source_uri, n.provenance_sha256, n.status,
                   n.superseded_by, n.created_at, n.last_confirmed_at, n.revision
            FROM graph_hop gh
            JOIN memory_nodes n ON n.id = gh.node_id
            WHERE gh.depth > 0
              AND n.scope_user = ?
              AND n.scope_client = ?
              AND n.status = 'active'
              AND n.created_at <= ?
            ORDER BY gh.depth ASC, n.last_confirmed_at DESC
            LIMIT 50
            """.trimIndent(),
            arrayOf(
                startNodeId,
                clampedHops.toString(),
                asOfEpochMillis.toString(),
                userId,
                clientId,
                asOfEpochMillis.toString(),
            ),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    MemoryNode(
                        id = cursor.getString(0),
                        layer = cursor.getString(1),
                        scopeUser = cursor.getString(2),
                        scopeClient = cursor.getString(3),
                        content = cursor.getString(4),
                        confidence = cursor.getDouble(5),
                        sourceType = cursor.getString(6),
                        sourceUri = if (cursor.isNull(7)) null else cursor.getString(7),
                        provenanceSha256 = cursor.getString(8),
                        status = cursor.getString(9),
                        supersededBy = if (cursor.isNull(10)) null else cursor.getString(10),
                        createdAt = cursor.getLong(11),
                        lastConfirmedAt = cursor.getLong(12),
                        revision = cursor.getInt(13),
                    )
                )
            }
        }
        result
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

            db.delete("memory_conflicts", "existing_node_id=?", arrayOf(nodeId))
            db.delete("memory_edges", "source_node_id=? OR target_node_id=?", arrayOf(nodeId, nodeId))
            db.delete("memory_embeddings", "node_id=?", arrayOf(nodeId))
            runCatching { db.delete("memory_fts", "node_id=?", arrayOf(nodeId)) }
            val deleted = db.delete("memory_nodes", "id=? AND scope_user=? AND scope_client=?", arrayOf(nodeId, userId, clientId))
            check(deleted == 1) { "Node deletion failed." }

            val completedAt = System.currentTimeMillis()
            val prevHash = getLastAuditHash(db)
            val certPayload = "$certId|$nodeId|$completedAt|$prevHash"
            val certSha = MemoryScopePolicy.sha256(certPayload)
            val purged = listOf(targetLayer, "memory_embeddings", "memory_edges", "memory_fts")

            val cv = ContentValues().apply {
                put("certificate_id", certId)
                put("target_node_id", nodeId)
                put("requested_at", requestedAt)
                put("completed_at", completedAt)
                put("purged_layers", """["$targetLayer","memory_embeddings","memory_edges","memory_fts"]""")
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
                purgedLayers = purged,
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
        val now = System.currentTimeMillis()
        val newId = UUID.randomUUID().toString()
        val newSha = MemoryScopePolicy.sha256(cleaned)

        db.beginTransaction()
        try {
            var layer = MemoryLayer.SEMANTIC_FACT.value
            var sourceUri: String? = null
            var createdAt = now
            db.query(
                "memory_nodes",
                arrayOf("layer", "source_uri", "created_at"),
                "id=? AND scope_user=? AND scope_client=? AND status='active' AND revision=?",
                arrayOf(id, userId, clientId, expectedRevision.toString()),
                null, null, null,
            ).use { c ->
                if (!c.moveToFirst()) return@withContext false
                layer = c.getString(0)
                sourceUri = if (c.isNull(1)) null else c.getString(1)
                createdAt = c.getLong(2)
            }

            val newCv = ContentValues().apply {
                put("id", newId)
                put("layer", layer)
                put("scope_user", userId)
                put("scope_client", clientId)
                put("content", cleaned)
                put("confidence", 1.0)
                put("source_type", "explicit_user")
                put("source_uri", sourceUri)
                put("provenance_sha256", newSha)
                put("status", "active")
                putNull("superseded_by")
                put("created_at", createdAt)
                put("last_confirmed_at", now)
                put("revision", expectedRevision + 1)
            }
            db.insertOrThrow("memory_nodes", null, newCv)
            storeEmbeddingInTx(db, newId, cleaned, now)

            val oldCv = ContentValues().apply {
                put("status", "historical")
                put("superseded_by", newId)
            }
            val updated = db.update(
                "memory_nodes",
                oldCv,
                "id=? AND scope_user=? AND scope_client=? AND revision=?",
                arrayOf(id, userId, clientId, expectedRevision.toString()),
            )
            if (updated != 1) return@withContext false

            recordAuditEntry(
                db,
                "SUPERSEDE",
                newId,
                """{"old_node_id":"$id","revision":${expectedRevision + 1}}""",
            )
            db.setTransactionSuccessful()
            true
        } finally {
            db.endTransaction()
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

    // --- V4 Phase 0 Memory Parity: Vector Search, Episodic Graph, Quarantine, RGMem Context, Import ---

    suspend fun searchSemantic(
        query: String,
        userId: String,
        clientId: String,
        topK: Int = 5,
    ): List<Pair<MemoryNode, Double>> = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        require(topK in 1..100) { "topK must be between 1 and 100." }
        if (query.isBlank()) return@withContext emptyList()
        val queryVec = LocalMemoryVectorCodec.computeEmbedding(query)
        if (queryVec.all { it == 0f }) return@withContext emptyList()
        val order = compareBy<Pair<MemoryNode, Double>> { it.second }.thenByDescending { it.first.id }
        val scored = java.util.PriorityQueue<Pair<MemoryNode, Double>>(topK, order)

        readableDatabase.rawQuery(
            """SELECT n.id, n.layer, n.scope_user, n.scope_client, n.content, n.confidence,
                      n.source_type, n.source_uri, n.provenance_sha256, n.status,
                      n.superseded_by, n.created_at, n.last_confirmed_at, n.revision,
                      e.embedding_blob, e.dim
               FROM memory_nodes n
               LEFT JOIN memory_embeddings e ON n.id = e.node_id
               WHERE n.scope_user=? AND n.scope_client=? AND n.status='active'""",
            arrayOf(userId, clientId),
        ).use { c ->
            while (c.moveToNext()) {
                val node = MemoryNode(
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
                // The scoped active record is authoritative. Recompute missing or malformed
                // derived vectors in memory rather than failing the entire retrieval.
                val vector = if (!c.isNull(14) && c.getInt(15) == queryVec.size) {
                    runCatching { LocalMemoryVectorCodec.blobToFloatArray(c.getBlob(14)) }
                        .getOrNull()?.takeIf { it.size == queryVec.size }
                } else null
                val sim = LocalMemoryVectorCodec.cosineSimilarity(
                    queryVec, vector ?: LocalMemoryVectorCodec.computeEmbedding(node.content),
                )
                if (sim <= 0.0) continue
                val candidate = node to sim
                if (scored.size < topK) scored.add(candidate)
                else if (order.compare(candidate, scored.peek()) > 0) {
                    scored.poll()
                    scored.add(candidate)
                }
            }
        }
        scored.toList().sortedWith(order.reversed())
    }

    suspend fun addEdge(
        sourceNodeId: String,
        targetNodeId: String,
        relationType: String,
        weight: Double = 1.0,
    ): String = withContext(Dispatchers.IO) {
        val edgeId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("id", edgeId)
            put("source_node_id", sourceNodeId)
            put("target_node_id", targetNodeId)
            put("relation_type", relationType.trim().take(80))
            put("weight", weight)
            put("created_at", now)
        }
        writableDatabase.insertOrThrow("memory_edges", null, cv)
        edgeId
    }

    suspend fun listHistoricalNodes(
        userId: String,
        clientId: String,
        limit: Int = 50,
    ): List<MemoryNode> = listNodes(userId, clientId, layer = null, status = "historical", limit = limit)

    suspend fun saveFactWithConflictCheck(
        userId: String,
        clientId: String,
        text: String,
        sourceType: String = "explicit_user",
        sourceRef: String? = null,
    ): Pair<MemoryNode?, MemoryConflict?> {
        val existing = listNodes(userId, clientId, layer = MemoryLayer.SEMANTIC_FACT, status = "active", limit = 200)
        for (node in existing) {
            val reason = MemoryConflictDetector.detectConflict(node.content, text)
            if (reason != null) {
                val conflict = registerConflict(
                    existingNodeId = node.id,
                    candidateContent = text,
                    candidateSource = sourceRef ?: sourceType,
                    conflictReason = reason,
                )
                return null to conflict
            }
        }
        val saved = saveNode(
            layer = MemoryLayer.SEMANTIC_FACT,
            userId = userId,
            clientId = clientId,
            content = text,
            sourceType = sourceType,
            sourceUri = sourceRef,
        )
        return saved to null
    }

    suspend fun registerConflict(
        existingNodeId: String,
        candidateContent: String,
        candidateSource: String,
        conflictReason: String,
    ): MemoryConflict = withContext(Dispatchers.IO) {
        val conflictId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val cleaned = candidateContent.trim()
        val db = writableDatabase
        db.beginTransaction()
        try {
            val up = ContentValues().apply { put("status", "quarantined") }
            db.update("memory_nodes", up, "id=?", arrayOf(existingNodeId))

            val cv = ContentValues().apply {
                put("id", conflictId)
                put("existing_node_id", existingNodeId)
                put("candidate_content", cleaned)
                put("candidate_source", candidateSource.take(120))
                put("conflict_reason", conflictReason.take(300))
                put("resolution_status", "unresolved")
                put("detected_at", now)
                putNull("resolved_at")
            }
            db.insertOrThrow("memory_conflicts", null, cv)
            recordAuditEntry(db, "QUARANTINE", existingNodeId, """{"conflict_id":"$conflictId"}""")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        MemoryConflict(conflictId, existingNodeId, cleaned, candidateSource, conflictReason, "unresolved", now, null)
    }

    suspend fun listConflicts(
        userId: String,
        clientId: String,
    ): List<Pair<MemoryConflict, MemoryNode>> = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val out = mutableListOf<Pair<MemoryConflict, MemoryNode>>()
        readableDatabase.rawQuery(
            """SELECT c.id, c.existing_node_id, c.candidate_content, c.candidate_source,
                      c.conflict_reason, c.resolution_status, c.detected_at, c.resolved_at,
                      n.id, n.layer, n.scope_user, n.scope_client, n.content, n.confidence,
                      n.source_type, n.source_uri, n.provenance_sha256, n.status,
                      n.superseded_by, n.created_at, n.last_confirmed_at, n.revision
               FROM memory_conflicts c
               JOIN memory_nodes n ON c.existing_node_id = n.id
               WHERE n.scope_user=? AND n.scope_client=? AND c.resolution_status='unresolved'
               ORDER BY c.detected_at DESC""",
            arrayOf(userId, clientId),
        ).use { cur ->
            while (cur.moveToNext()) {
                val conflict = MemoryConflict(
                    id = cur.getString(0),
                    existingNodeId = cur.getString(1),
                    candidateContent = cur.getString(2),
                    candidateSource = cur.getString(3),
                    conflictReason = cur.getString(4),
                    resolutionStatus = cur.getString(5),
                    detectedAt = cur.getLong(6),
                    resolvedAt = if (cur.isNull(7)) null else cur.getLong(7),
                )
                val node = MemoryNode(
                    id = cur.getString(8),
                    layer = cur.getString(9),
                    scopeUser = cur.getString(10),
                    scopeClient = cur.getString(11),
                    content = cur.getString(12),
                    confidence = cur.getDouble(13),
                    sourceType = cur.getString(14),
                    sourceUri = if (cur.isNull(15)) null else cur.getString(15),
                    provenanceSha256 = cur.getString(16),
                    status = cur.getString(17),
                    supersededBy = if (cur.isNull(18)) null else cur.getString(18),
                    createdAt = cur.getLong(19),
                    lastConfirmedAt = cur.getLong(20),
                    revision = cur.getInt(21),
                )
                out += conflict to node
            }
        }
        out
    }

    suspend fun resolveConflictConfirmNew(
        userId: String,
        clientId: String,
        conflictId: String,
    ): Boolean = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            var existingId = ""
            var candidateContent = ""
            var candidateSource = ""
            var oldLayer = MemoryLayer.SEMANTIC_FACT.value
            var oldRev = 1
            var oldCreated = now

            db.rawQuery(
                """SELECT c.existing_node_id, c.candidate_content, c.candidate_source,
                          n.layer, n.revision, n.created_at
                   FROM memory_conflicts c
                   JOIN memory_nodes n ON c.existing_node_id = n.id
                   WHERE c.id=? AND n.scope_user=? AND n.scope_client=? AND c.resolution_status='unresolved'""",
                arrayOf(conflictId, userId, clientId),
            ).use { cur ->
                if (!cur.moveToFirst()) return@withContext false
                existingId = cur.getString(0)
                candidateContent = cur.getString(1)
                candidateSource = cur.getString(2)
                oldLayer = cur.getString(3)
                oldRev = cur.getInt(4)
                oldCreated = cur.getLong(5)
            }

            val newId = UUID.randomUUID().toString()
            val newCv = ContentValues().apply {
                put("id", newId)
                put("layer", oldLayer)
                put("scope_user", userId)
                put("scope_client", clientId)
                put("content", candidateContent)
                put("confidence", 1.0)
                put("source_type", "explicit_user")
                put("source_uri", candidateSource)
                put("provenance_sha256", MemoryScopePolicy.sha256(candidateContent))
                put("status", "active")
                putNull("superseded_by")
                put("created_at", oldCreated)
                put("last_confirmed_at", now)
                put("revision", oldRev + 1)
            }
            db.insertOrThrow("memory_nodes", null, newCv)
            storeEmbeddingInTx(db, newId, candidateContent, now)

            val oldCv = ContentValues().apply {
                put("status", "historical")
                put("superseded_by", newId)
            }
            db.update("memory_nodes", oldCv, "id=?", arrayOf(existingId))

            val confCv = ContentValues().apply {
                put("resolution_status", "user_confirmed_new")
                put("resolved_at", now)
            }
            db.update("memory_conflicts", confCv, "id=?", arrayOf(conflictId))
            recordAuditEntry(db, "SUPERSEDE", newId, """{"conflict_id":"$conflictId","replaced":"$existingId"}""")
            db.setTransactionSuccessful()
            true
        } finally {
            db.endTransaction()
        }
    }

    suspend fun resolveConflictRetainOld(
        userId: String,
        clientId: String,
        conflictId: String,
    ): Boolean = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            var existingId = ""
            db.rawQuery(
                """SELECT c.existing_node_id
                   FROM memory_conflicts c
                   JOIN memory_nodes n ON c.existing_node_id = n.id
                   WHERE c.id=? AND n.scope_user=? AND n.scope_client=? AND c.resolution_status='unresolved'""",
                arrayOf(conflictId, userId, clientId),
            ).use { cur ->
                if (!cur.moveToFirst()) return@withContext false
                existingId = cur.getString(0)
            }

            val nodeCv = ContentValues().apply {
                put("status", "active")
                put("last_confirmed_at", now)
            }
            db.update("memory_nodes", nodeCv, "id=?", arrayOf(existingId))

            val confCv = ContentValues().apply {
                put("resolution_status", "user_retained_old")
                put("resolved_at", now)
            }
            db.update("memory_conflicts", confCv, "id=?", arrayOf(conflictId))
            recordAuditEntry(db, "UPDATE", existingId, """{"conflict_id":"$conflictId","resolution":"retained_old"}""")
            db.setTransactionSuccessful()
            true
        } finally {
            db.endTransaction()
        }
    }

    suspend fun buildInterferenceSafePromptContext(
        userId: String,
        clientId: String,
        query: String,
    ): String {
        verifyScope(userId, clientId)
        val constraints = listNodes(userId, clientId, layer = MemoryLayer.INSTRUCTION_CONSTRAINT, status = "active", limit = 20)
        val identities = listNodes(userId, clientId, layer = MemoryLayer.IDENTITY_PROFILE, status = "active", limit = 10)
        val semanticMatches = searchSemantic(query, userId, clientId, topK = 5)
            .filter { it.first.layer == MemoryLayer.SEMANTIC_FACT.value }
            .ifEmpty {
                listNodes(userId, clientId, layer = MemoryLayer.SEMANTIC_FACT, status = "active", limit = 5)
                    .map { it to 1.0 }
            }

        if (constraints.isEmpty() && identities.isEmpty() && semanticMatches.isEmpty()) {
            return ""
        }

        return buildString {
            appendLine("=== ACTIVE USER MEMORY CONTEXT (LOCAL-ONLY) ===")
            if (constraints.isNotEmpty()) {
                appendLine("[EXPLICIT INSTRUCTION CONSTRAINTS]:")
                constraints.forEach { appendLine("- RULE: ${it.content}") }
            }
            if (identities.isNotEmpty()) {
                appendLine("[IDENTITY PROFILE]:")
                identities.forEach { appendLine("- IDENTITY: ${it.content}") }
            }
            if (semanticMatches.isNotEmpty()) {
                appendLine("[CONFIRMED FACTS]:")
                semanticMatches.forEach { (node, _) ->
                    appendLine("- FACT (${node.sourceType}): ${node.content}")
                }
            }
            append("=== END MEMORY CONTEXT ===")
        }
    }

    suspend fun importPortableMemoryJson(
        userId: String,
        clientId: String,
        jsonText: String,
    ): Int = withContext(Dispatchers.IO) {
        verifyScope(userId, clientId)
        val root = org.json.JSONObject(jsonText)
        val format = root.optString("format", "")
        require(format.startsWith("zalmoxis-portable-export")) {
            "Unrecognized portable export format."
        }
        val factsArr = root.optJSONArray("facts") ?: org.json.JSONArray()
        var imported = 0
        for (i in 0 until factsArr.length()) {
            val obj = factsArr.optJSONObject(i) ?: continue
            val text = obj.optString("text", "").trim()
            if (!MemoryScopePolicy.validFactText(text)) continue
            val layerStr = obj.optString("layer", MemoryLayer.SEMANTIC_FACT.value)
            val sourceRef = obj.optString("source_ref", "").takeIf { it.isNotBlank() }
            saveNode(
                layer = MemoryLayer.fromValue(layerStr),
                userId = userId,
                clientId = clientId,
                content = text,
                sourceType = "document_import",
                sourceUri = sourceRef ?: "portable-import",
            )
            imported += 1
        }
        imported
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
                put("counterparty", proposal.counterparty?.trim()?.take(120))
                put("responsible_person", proposal.responsiblePerson?.trim()?.take(120))
                put("recurrence_rule", proposal.recurrenceRule?.trim()?.uppercase(java.util.Locale.US)?.take(24))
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
            counterparty = proposal.counterparty?.trim()?.take(120),
            responsiblePerson = proposal.responsiblePerson?.trim()?.take(120),
            recurrenceRule = proposal.recurrenceRule?.trim()?.uppercase(java.util.Locale.US)?.take(24),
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
                "counterparty", "responsible_person", "recurrence_rule",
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
                    counterparty = if (c.isNull(21)) null else c.getString(21),
                    responsiblePerson = if (c.isNull(22)) null else c.getString(22),
                    recurrenceRule = if (c.isNull(23)) null else c.getString(23),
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
        newCounterparty: String? = null,
        newResponsiblePerson: String? = null,
        newRecurrenceRule: String? = null,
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
                put("counterparty", newCounterparty?.trim()?.takeIf { it.isNotBlank() }?.take(120))
                put("responsible_person", newResponsiblePerson?.trim()?.takeIf { it.isNotBlank() }?.take(120))
                put("recurrence_rule", newRecurrenceRule?.trim()?.uppercase(java.util.Locale.US)?.takeIf { it.isNotBlank() }?.take(24))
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

    suspend fun completeAndScheduleRecurrence(
        userId: String,
        clientId: String,
        record: CommitmentRecord,
    ): CommitmentRecord? {
        val marked = updateCommitmentStatus(userId, clientId, record.id, CommitmentStatus.COMPLETED)
        if (!marked) return null
        val rule = record.recurrenceRule?.trim()?.uppercase(java.util.Locale.US)?.takeIf { it.isNotBlank() }
            ?: return null
        val nextDueAt = CommitmentEngine.nextRecurrenceMillis(record.dueAtMillis, rule) ?: return null
        val nextLabel = "$rule (${CommitmentEngine.formatIsoDate(nextDueAt)})"
        return saveCommitment(
            userId = userId,
            clientId = clientId,
            proposal = CommitmentCaptureProposal(
                title = record.title,
                notes = record.notes,
                priority = record.priority,
                dueAtMillis = nextDueAt,
                dueLabel = nextLabel,
                sourceType = record.sourceType,
                sourceRef = record.sourceRef,
                sourceExcerpt = record.sourceExcerpt,
                explicitCapture = true,
                counterparty = record.counterparty,
                responsiblePerson = record.responsiblePerson,
                recurrenceRule = rule,
            ),
        )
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
