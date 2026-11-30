-- Zalmoxis Phase 0 Memory Core Canonical Schema (v2)
-- Local-first SQLite schema implementing the 5-layer memory model,
-- explicit instruction persistence, conflict quarantine, and auditable hard-deletion.

PRAGMA foreign_keys = ON;

-- 1. Core Memory Nodes (Facts, Constraints, Identity Traits, Episodes)
CREATE TABLE IF NOT EXISTS memory_nodes (
    id TEXT PRIMARY KEY NOT NULL,
    layer TEXT NOT NULL CHECK (layer IN (
        'instruction_constraint', -- Explicit user rules (highest precedence, never overridden by inference)
        'semantic_fact',          -- Validated personal knowledge and attributes
        'episodic_event',         -- Temporal interaction records and event sequences
        'identity_profile'        -- Persistent agent identity and user persona anchors
    )),
    scope_user TEXT NOT NULL,
    scope_client TEXT NOT NULL,
    content TEXT NOT NULL CHECK (length(content) BETWEEN 1 AND 8000),
    confidence REAL NOT NULL DEFAULT 1.0 CHECK (confidence >= 0.0 AND confidence <= 1.0),
    source_type TEXT NOT NULL CHECK (source_type IN (
        'explicit_user',    -- Directly spoken or typed by the user
        'system_inferred',  -- Derived from conversation (requires review before promotion)
        'tool_output',      -- Ingested from verified tool result (e.g. GitHub research)
        'document_import'   -- Imported from user-provided file with digest receipt
    )),
    source_uri TEXT,
    provenance_sha256 TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'active' CHECK (status IN (
        'active',       -- Current ground truth
        'historical',   -- Superseded by a newer verified fact
        'quarantined'   -- Conflicting or uncertain; pending user resolution
    )),
    superseded_by TEXT REFERENCES memory_nodes(id) ON DELETE SET NULL,
    created_at INTEGER NOT NULL,
    last_confirmed_at INTEGER NOT NULL,
    revision INTEGER NOT NULL DEFAULT 1
);

CREATE INDEX IF NOT EXISTS idx_memory_scope_layer ON memory_nodes (scope_user, scope_client, layer, status);
CREATE INDEX IF NOT EXISTS idx_memory_provenance ON memory_nodes (provenance_sha256);

-- 2. Memory Quarantine & Conflict Tracking
-- Contradictory statements never silently overwrite existing facts.
CREATE TABLE IF NOT EXISTS memory_conflicts (
    id TEXT PRIMARY KEY NOT NULL,
    existing_node_id TEXT NOT NULL REFERENCES memory_nodes(id) ON DELETE CASCADE,
    candidate_content TEXT NOT NULL,
    candidate_source TEXT NOT NULL,
    conflict_reason TEXT NOT NULL,
    resolution_status TEXT NOT NULL DEFAULT 'unresolved' CHECK (resolution_status IN (
        'unresolved',           -- Awaiting explicit user intervention
        'user_confirmed_new',   -- User chose the new candidate; old marked historical
        'user_retained_old',    -- User retained old fact; candidate dropped
        'dismissed'             -- Rejected without modification
    )),
    detected_at INTEGER NOT NULL,
    resolved_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_conflicts_unresolved ON memory_conflicts (resolution_status);

-- 3. Cryptographic Append-Only Audit Ledger
-- Every state mutation, conflict, and deletion creates a linked hash entry.
CREATE TABLE IF NOT EXISTS memory_audit_ledger (
    sequence INTEGER PRIMARY KEY AUTOINCREMENT,
    timestamp INTEGER NOT NULL,
    action TEXT NOT NULL CHECK (action IN (
        'INSERT',
        'UPDATE',
        'SUPERSEDE',
        'QUARANTINE',
        'HARD_DELETE',
        'EXPORT_ARCHIVE'
    )),
    node_id TEXT NOT NULL,
    previous_hash TEXT NOT NULL,
    entry_hash TEXT NOT NULL,
    details TEXT NOT NULL -- JSON payload recording operator, mutation delta, and receipt
);

CREATE INDEX IF NOT EXISTS idx_audit_node ON memory_audit_ledger (node_id);

-- 4. Cryptographic Deletion Certificates
-- Proof of hard erasure verifying that data has been expunged across all memory layers.
CREATE TABLE IF NOT EXISTS deletion_certificates (
    certificate_id TEXT PRIMARY KEY NOT NULL,
    target_node_id TEXT NOT NULL,
    requested_at INTEGER NOT NULL,
    completed_at INTEGER NOT NULL,
    purged_layers TEXT NOT NULL, -- JSON array of confirmed zeroed layers
    certificate_sha256 TEXT NOT NULL -- SHA256(certificate_id || target_node_id || completed_at || previous_hash)
);

-- 5. Episodic Event & Knowledge Graph Edges (Graphiti / GAM)
CREATE TABLE IF NOT EXISTS memory_edges (
    id TEXT PRIMARY KEY NOT NULL,
    source_node_id TEXT NOT NULL REFERENCES memory_nodes(id) ON DELETE CASCADE,
    target_node_id TEXT NOT NULL REFERENCES memory_nodes(id) ON DELETE CASCADE,
    relation_type TEXT NOT NULL, -- 'TEMPORAL_NEXT', 'CAUSED_BY', 'REFERS_TO', 'CONTRADICTS'
    weight REAL NOT NULL DEFAULT 1.0,
    created_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_memory_edges_source ON memory_edges (source_node_id);
CREATE INDEX IF NOT EXISTS idx_memory_edges_target ON memory_edges (target_node_id);

-- 6. Local Semantic Vector Embeddings
CREATE TABLE IF NOT EXISTS memory_embeddings (
    node_id TEXT PRIMARY KEY NOT NULL REFERENCES memory_nodes(id) ON DELETE CASCADE,
    embedding_json TEXT NOT NULL, -- Array of floats representing local vector
    dimension INTEGER NOT NULL,
    generated_at INTEGER NOT NULL
);
