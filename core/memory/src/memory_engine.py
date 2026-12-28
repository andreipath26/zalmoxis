"""
Zalmoxis Core Memory Engine (v2)
Canonical implementation of the 5-layer local memory model:
- instruction_constraint, semantic_fact, episodic_event, identity_profile
- Strict user and client scoping
- Conflict detection and memory quarantine
- Cryptographic append-only audit ledger (merkle linked)
- Verifiable deletion certificates with hard deletion guarantees
- Memory import and export with audit trail
"""

import hashlib
import json
import os
import sqlite3
import uuid
from dataclasses import asdict, dataclass
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional, Tuple


@dataclass
class MemoryNode:
    id: str
    layer: str
    scope_user: str
    scope_client: str
    content: str
    confidence: float
    source_type: str
    source_uri: Optional[str]
    provenance_sha256: str
    status: str
    superseded_by: Optional[str]
    created_at: int
    last_confirmed_at: int
    revision: int


@dataclass
class MemoryConflict:
    id: str
    existing_node_id: str
    candidate_content: str
    candidate_source: str
    conflict_reason: str
    resolution_status: str
    detected_at: int
    resolved_at: Optional[int]


@dataclass
class DeletionCertificate:
    certificate_id: str
    target_node_id: str
    requested_at: int
    completed_at: int
    purged_layers: List[str]
    certificate_sha256: str


class MemoryEngine:
    VALID_LAYERS = {
        "instruction_constraint",
        "semantic_fact",
        "episodic_event",
        "identity_profile",
    }

    VALID_SOURCES = {
        "explicit_user",
        "system_inferred",
        "tool_output",
        "document_import",
    }

    VALID_STATUSES = {"active", "historical", "quarantined"}

    def __init__(self, db_path: str = ":memory:"):
        self.db_path = db_path
        self.conn = sqlite3.connect(db_path, check_same_thread=False)
        self.conn.row_factory = sqlite3.Row
        self.conn.execute("PRAGMA foreign_keys = ON;")
        self._init_schema()

    def _init_schema(self):
        schema_path = os.path.join(os.path.dirname(__file__), "../schema/memory_v2.sql")
        if os.path.exists(schema_path):
            with open(schema_path, "r", encoding="utf-8") as f:
                self.conn.executescript(f.read())
        else:
            raise FileNotFoundError(f"Schema not found at {schema_path}")

    def close(self):
        self.conn.close()

    # --- Scope and validation helpers ---

    def _validate_scope(self, scope_user: str, scope_client: str):
        if not scope_user or len(scope_user) > 120 or not all(c.isalnum() or c in "-_." for c in scope_user):
            raise ValueError(f"Invalid user scope: '{scope_user}'")
        if not scope_client or len(scope_client) > 120 or not all(c.isalnum() or c in "-_." for c in scope_client):
            raise ValueError(f"Invalid client scope: '{scope_client}'")

    def _validate_layer(self, layer: str):
        if layer not in self.VALID_LAYERS:
            raise ValueError(f"Invalid layer: '{layer}'. Must be one of {self.VALID_LAYERS}")

    def _validate_source(self, source_type: str):
        if source_type not in self.VALID_SOURCES:
            raise ValueError(f"Invalid source_type: '{source_type}'. Must be one of {self.VALID_SOURCES}")

    # --- Cryptographic Audit Ledger ---

    def _get_last_audit_hash(self) -> str:
        cur = self.conn.execute(
            "SELECT entry_hash FROM memory_audit_ledger ORDER BY sequence DESC LIMIT 1"
        )
        row = cur.fetchone()
        if row:
            return row["entry_hash"]
        return "0" * 64

    def _record_audit_entry(self, action: str, node_id: str, details_dict: Dict[str, Any]) -> str:
        prev_hash = self._get_last_audit_hash()
        now_ts = int(datetime.now(timezone.utc).timestamp() * 1000)
        details_json = json.dumps(details_dict, sort_keys=True)
        hash_payload = f"{prev_hash}|{now_ts}|{action}|{node_id}|{details_json}".encode("utf-8")
        entry_hash = hashlib.sha256(hash_payload).hexdigest()

        self.conn.execute(
            """INSERT INTO memory_audit_ledger
               (timestamp, action, node_id, previous_hash, entry_hash, details)
               VALUES (?, ?, ?, ?, ?, ?)""",
            (now_ts, action, node_id, prev_hash, entry_hash, details_json),
        )
        return entry_hash

    # --- Node Operations ---

    def insert_node(
        self,
        layer: str,
        scope_user: str,
        scope_client: str,
        content: str,
        source_type: str = "explicit_user",
        source_uri: Optional[str] = None,
        confidence: float = 1.0,
        provenance_sha256: Optional[str] = None,
    ) -> MemoryNode:
        self._validate_scope(scope_user, scope_client)
        self._validate_layer(layer)
        self._validate_source(source_type)
        cleaned = content.strip()
        if not (1 <= len(cleaned) <= 8000):
            raise ValueError("Content length must be between 1 and 8000 characters.")
        if not (0.0 <= confidence <= 1.0):
            raise ValueError("Confidence must be between 0.0 and 1.0.")

        node_id = str(uuid.uuid4())
        sha = provenance_sha256 or hashlib.sha256(cleaned.encode("utf-8")).hexdigest()
        now_ts = int(datetime.now(timezone.utc).timestamp() * 1000)

        with self.conn:
            self.conn.execute(
                """INSERT INTO memory_nodes
                   (id, layer, scope_user, scope_client, content, confidence,
                    source_type, source_uri, provenance_sha256, status,
                    superseded_by, created_at, last_confirmed_at, revision)
                   VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'active', NULL, ?, ?, 1)""",
                (
                    node_id,
                    layer,
                    scope_user,
                    scope_client,
                    cleaned,
                    confidence,
                    source_type,
                    source_uri,
                    sha,
                    now_ts,
                    now_ts,
                ),
            )
            self._record_audit_entry(
                action="INSERT",
                node_id=node_id,
                details_dict={
                    "layer": layer,
                    "scope_user": scope_user,
                    "scope_client": scope_client,
                    "source_type": source_type,
                    "provenance_sha256": sha,
                },
            )

        return MemoryNode(
            id=node_id,
            layer=layer,
            scope_user=scope_user,
            scope_client=scope_client,
            content=cleaned,
            confidence=confidence,
            source_type=source_type,
            source_uri=source_uri,
            provenance_sha256=sha,
            status="active",
            superseded_by=None,
            created_at=now_ts,
            last_confirmed_at=now_ts,
            revision=1,
        )

    def get_node(self, node_id: str, scope_user: str, scope_client: str) -> Optional[MemoryNode]:
        self._validate_scope(scope_user, scope_client)
        cur = self.conn.execute(
            """SELECT * FROM memory_nodes
               WHERE id = ? AND scope_user = ? AND scope_client = ?""",
            (node_id, scope_user, scope_client),
        )
        row = cur.fetchone()
        if not row:
            return None
        return MemoryNode(**dict(row))

    def list_nodes(
        self,
        scope_user: str,
        scope_client: str,
        layer: Optional[str] = None,
        status: str = "active",
        limit: int = 100,
        offset: int = 0,
    ) -> List[MemoryNode]:
        self._validate_scope(scope_user, scope_client)
        if layer:
            self._validate_layer(layer)
        if not isinstance(limit, int) or not 1 <= limit <= 10_000:
            raise ValueError("limit must be an integer between 1 and 10000")
        if not isinstance(offset, int) or offset < 0:
            raise ValueError("offset must be a non-negative integer")

        sql = """SELECT * FROM memory_nodes
                 WHERE scope_user = ? AND scope_client = ? AND status = ?"""
        params: List[Any] = [scope_user, scope_client, status]
        if layer:
            sql += " AND layer = ?"
            params.append(layer)
        sql += " ORDER BY last_confirmed_at DESC, id ASC LIMIT ? OFFSET ?"
        params.extend((limit, offset))

        cur = self.conn.execute(sql, params)
        return [MemoryNode(**dict(row)) for row in cur.fetchall()]

    # --- Conflict Detection & Quarantine ---

    def register_conflict(
        self,
        existing_node_id: str,
        candidate_content: str,
        candidate_source: str,
        conflict_reason: str,
    ) -> MemoryConflict:
        cleaned_content = candidate_content.strip()
        conflict_id = str(uuid.uuid4())
        now_ts = int(datetime.now(timezone.utc).timestamp() * 1000)

        with self.conn:
            # Mark existing node as quarantined
            self.conn.execute(
                "UPDATE memory_nodes SET status = 'quarantined' WHERE id = ?",
                (existing_node_id,),
            )
            self.conn.execute(
                """INSERT INTO memory_conflicts
                   (id, existing_node_id, candidate_content, candidate_source,
                    conflict_reason, resolution_status, detected_at, resolved_at)
                   VALUES (?, ?, ?, ?, ?, 'unresolved', ?, NULL)""",
                (
                    conflict_id,
                    existing_node_id,
                    cleaned_content,
                    candidate_source,
                    conflict_reason,
                    now_ts,
                ),
            )
            self._record_audit_entry(
                action="QUARANTINE",
                node_id=existing_node_id,
                details_dict={
                    "conflict_id": conflict_id,
                    "candidate_content": cleaned_content,
                    "conflict_reason": conflict_reason,
                },
            )

        return MemoryConflict(
            id=conflict_id,
            existing_node_id=existing_node_id,
            candidate_content=cleaned_content,
            candidate_source=candidate_source,
            conflict_reason=conflict_reason,
            resolution_status="unresolved",
            detected_at=now_ts,
            resolved_at=None,
        )

    def resolve_conflict_user_confirmed_new(
        self,
        conflict_id: str,
        scope_user: str,
        scope_client: str,
    ) -> MemoryNode:
        self._validate_scope(scope_user, scope_client)
        cur = self.conn.execute(
            """SELECT c.*, n.layer, n.scope_user, n.scope_client
               FROM memory_conflicts c
               JOIN memory_nodes n ON c.existing_node_id = n.id
               WHERE c.id = ? AND c.resolution_status = 'unresolved'
               AND n.scope_user = ? AND n.scope_client = ?""",
            (conflict_id, scope_user, scope_client),
        )
        row = cur.fetchone()
        if not row:
            raise ValueError(f"Unresolved conflict '{conflict_id}' not found in user scope.")

        existing_id = row["existing_node_id"]
        candidate_content = row["candidate_content"]
        layer = row["layer"]
        now_ts = int(datetime.now(timezone.utc).timestamp() * 1000)

        with self.conn:
            # Create new active node superseding the old one
            new_id = str(uuid.uuid4())
            new_sha = hashlib.sha256(candidate_content.encode("utf-8")).hexdigest()
            self.conn.execute(
                """INSERT INTO memory_nodes
                   (id, layer, scope_user, scope_client, content, confidence,
                    source_type, source_uri, provenance_sha256, status,
                    superseded_by, created_at, last_confirmed_at, revision)
                   VALUES (?, ?, ?, ?, ?, 1.0, 'explicit_user', NULL, ?, 'active', NULL, ?, ?, 1)""",
                (new_id, layer, scope_user, scope_client, candidate_content, new_sha, now_ts, now_ts),
            )
            # Mark old node historical
            self.conn.execute(
                "UPDATE memory_nodes SET status = 'historical', superseded_by = ? WHERE id = ?",
                (new_id, existing_id),
            )
            # Update conflict record
            self.conn.execute(
                "UPDATE memory_conflicts SET resolution_status = 'user_confirmed_new', resolved_at = ? WHERE id = ?",
                (now_ts, conflict_id),
            )
            self._record_audit_entry(
                action="SUPERSEDE",
                node_id=existing_id,
                details_dict={"superseded_by": new_id, "conflict_id": conflict_id},
            )

        return self.get_node(new_id, scope_user, scope_client)

    def resolve_conflict_user_retained_old(
        self,
        conflict_id: str,
        scope_user: str,
        scope_client: str,
    ) -> MemoryNode:
        self._validate_scope(scope_user, scope_client)
        cur = self.conn.execute(
            """SELECT c.*, n.scope_user, n.scope_client
               FROM memory_conflicts c
               JOIN memory_nodes n ON c.existing_node_id = n.id
               WHERE c.id = ? AND c.resolution_status = 'unresolved'
               AND n.scope_user = ? AND n.scope_client = ?""",
            (conflict_id, scope_user, scope_client),
        )
        row = cur.fetchone()
        if not row:
            raise ValueError(f"Unresolved conflict '{conflict_id}' not found in user scope.")

        existing_id = row["existing_node_id"]
        now_ts = int(datetime.now(timezone.utc).timestamp() * 1000)

        with self.conn:
            # Restore existing node to active
            self.conn.execute(
                "UPDATE memory_nodes SET status = 'active', last_confirmed_at = ? WHERE id = ?",
                (now_ts, existing_id),
            )
            self.conn.execute(
                "UPDATE memory_conflicts SET resolution_status = 'user_retained_old', resolved_at = ? WHERE id = ?",
                (now_ts, conflict_id),
            )
            self._record_audit_entry(
                action="UPDATE",
                node_id=existing_id,
                details_dict={"action": "RETAIN_EXISTING", "conflict_id": conflict_id},
            )

        return self.get_node(existing_id, scope_user, scope_client)

    # --- Hard Deletion & Deletion Certificates ---

    def hard_delete_node(
        self,
        node_id: str,
        scope_user: str,
        scope_client: str,
    ) -> DeletionCertificate:
        self._validate_scope(scope_user, scope_client)
        target = self.get_node(node_id, scope_user, scope_client)
        if not target:
            raise ValueError(f"Node '{node_id}' does not exist in scope.")

        requested_at = int(datetime.now(timezone.utc).timestamp() * 1000)
        cert_id = f"DEL-CERT-{uuid.uuid4()}"
        prev_hash = self._get_last_audit_hash()

        with self.conn:
            # Delete associated conflicts
            self.conn.execute("DELETE FROM memory_conflicts WHERE existing_node_id = ?", (node_id,))
            # Hard delete the node
            deleted_rows = self.conn.execute(
                "DELETE FROM memory_nodes WHERE id = ? AND scope_user = ? AND scope_client = ?",
                (node_id, scope_user, scope_client),
            ).rowcount
            if deleted_rows != 1:
                raise RuntimeError("Failed to cleanly delete target node.")

            # Absence check
            cur_check = self.conn.execute("SELECT id FROM memory_nodes WHERE id = ?", (node_id,))
            if cur_check.fetchone() is not None:
                raise RuntimeError("Post-deletion verification failed: node still exists.")

            completed_at = int(datetime.now(timezone.utc).timestamp() * 1000)
            purged_layers = [target.layer]
            purged_json = json.dumps(purged_layers)

            # Compute verifiable certificate SHA-256
            cert_payload = f"{cert_id}|{node_id}|{completed_at}|{prev_hash}".encode("utf-8")
            cert_sha = hashlib.sha256(cert_payload).hexdigest()

            self.conn.execute(
                """INSERT INTO deletion_certificates
                   (certificate_id, target_node_id, requested_at, completed_at, purged_layers, certificate_sha256)
                   VALUES (?, ?, ?, ?, ?, ?)""",
                (cert_id, node_id, requested_at, completed_at, purged_json, cert_sha),
            )

            self._record_audit_entry(
                action="HARD_DELETE",
                node_id=node_id,
                details_dict={
                    "certificate_id": cert_id,
                    "purged_layers": purged_layers,
                    "certificate_sha256": cert_sha,
                },
            )

        return DeletionCertificate(
            certificate_id=cert_id,
            target_node_id=node_id,
            requested_at=requested_at,
            completed_at=completed_at,
            purged_layers=purged_layers,
            certificate_sha256=cert_sha,
        )

    # --- Import and Export ---

    def export_memory(self, scope_user: str, scope_client: str) -> Dict[str, Any]:
        self._validate_scope(scope_user, scope_client)
        nodes = self.list_nodes(scope_user, scope_client, status="active", limit=1000)
        export_payload = {
            "version": 2,
            "exported_at": int(datetime.now(timezone.utc).timestamp() * 1000),
            "scope_user": scope_user,
            "scope_client": scope_client,
            "nodes": [asdict(n) for n in nodes],
        }
        with self.conn:
            self._record_audit_entry(
                action="EXPORT_ARCHIVE",
                node_id=f"EXPORT-{scope_user}-{scope_client}",
                details_dict={"count": len(nodes)},
            )
        return export_payload

    def import_memory(self, data: Dict[str, Any], scope_user: str, scope_client: str) -> int:
        self._validate_scope(scope_user, scope_client)
        if "nodes" not in data or not isinstance(data["nodes"], list):
            raise ValueError("Malformed import archive: missing 'nodes' list.")

        count = 0
        for item in data["nodes"]:
            self.insert_node(
                layer=item.get("layer", "semantic_fact"),
                scope_user=scope_user,
                scope_client=scope_client,
                content=item["content"],
                source_type="document_import",
                confidence=item.get("confidence", 1.0),
                provenance_sha256=item.get("provenance_sha256"),
            )
            count += 1
        return count

    # --- Local Semantic Vector Embeddings & Similarity ---

    @staticmethod
    def compute_local_embedding(text: str, dim: int = 64) -> List[float]:
        """Deterministic on-device hashed character/word n-gram embedding vector."""
        vec = [0.0] * dim
        words = text.lower().split()
        for w in words:
            h = int(hashlib.md5(w.encode("utf-8")).hexdigest(), 16)
            idx = h % dim
            sign = 1.0 if ((h >> 8) & 1) else -1.0
            vec[idx] += sign

        # Add 3-gram char hashes for subword sensitivity
        clean = "".join(c for c in text.lower() if c.isalnum() or c.isspace())
        for i in range(len(clean) - 2):
            gram = clean[i:i+3]
            h = int(hashlib.md5(gram.encode("utf-8")).hexdigest(), 16)
            idx = h % dim
            vec[idx] += 0.5 * (1.0 if ((h >> 4) & 1) else -1.0)

        # L2 normalize
        norm = sum(x * x for x in vec) ** 0.5
        if norm > 0:
            vec = [x / norm for x in vec]
        return vec

    def store_node_embedding(self, node_id: str, text: str, dim: int = 64):
        vec = self.compute_local_embedding(text, dim)
        now_ts = int(datetime.now(timezone.utc).timestamp() * 1000)
        vec_json = json.dumps(vec)
        with self.conn:
            self.conn.execute(
                """INSERT OR REPLACE INTO memory_embeddings
                   (node_id, embedding_json, dimension, generated_at)
                   VALUES (?, ?, ?, ?)""",
                (node_id, vec_json, dim, now_ts),
            )

    def search_semantic(
        self,
        query: str,
        scope_user: str,
        scope_client: str,
        top_k: int = 5,
        offset: int = 0,
    ) -> List[Tuple[MemoryNode, float]]:
        self._validate_scope(scope_user, scope_client)
        if not isinstance(top_k, int) or top_k < 1:
            raise ValueError("top_k must be a positive integer")
        if not isinstance(offset, int) or offset < 0:
            raise ValueError("offset must be a non-negative integer")
        query_vec = self.compute_local_embedding(query)

        cur = self.conn.execute(
            """SELECT n.*, e.embedding_json
               FROM memory_nodes n
               JOIN memory_embeddings e ON n.id = e.node_id
               WHERE n.scope_user = ? AND n.scope_client = ? AND n.status = 'active'""",
            (scope_user, scope_client),
        )
        scored = []
        for row in cur.fetchall():
            row_dict = dict(row)
            emb_json = row_dict.pop("embedding_json")
            node = MemoryNode(**row_dict)
            node_vec = json.loads(emb_json)
            # Dot product of normalized vectors = cosine similarity
            sim = sum(a * b for a, b in zip(query_vec, node_vec))
            scored.append((node, sim))

        scored.sort(key=lambda x: x[1], reverse=True)
        return scored[offset:offset + top_k]

    # --- Graph Edges & Episodic Timeline (Graphiti / GAM) ---

    def add_edge(
        self,
        source_node_id: str,
        target_node_id: str,
        relation_type: str,
        weight: float = 1.0,
    ) -> str:
        edge_id = str(uuid.uuid4())
        now_ts = int(datetime.now(timezone.utc).timestamp() * 1000)
        with self.conn:
            self.conn.execute(
                """INSERT INTO memory_edges
                   (id, source_node_id, target_node_id, relation_type, weight, created_at)
                   VALUES (?, ?, ?, ?, ?, ?)""",
                (edge_id, source_node_id, target_node_id, relation_type, weight, now_ts),
            )
        return edge_id

    def get_episodic_timeline(
        self,
        scope_user: str,
        scope_client: str,
        limit: int = 50,
    ) -> List[Dict[str, Any]]:
        self._validate_scope(scope_user, scope_client)
        cur = self.conn.execute(
            """SELECT id, content, created_at, source_uri
               FROM memory_nodes
               WHERE scope_user = ? AND scope_client = ? AND layer = 'episodic_event'
               ORDER BY created_at ASC LIMIT ?""",
            (scope_user, scope_client, limit),
        )
        events = [dict(r) for r in cur.fetchall()]
        return events

    # --- Active Interference-Aware Retrieval (RGMem Pattern) ---

    def build_interference_safe_prompt_context(
        self,
        scope_user: str,
        scope_client: str,
        query: str,
    ) -> str:
        """
        Synthesizes active memory context into a bounded prompt representation:
        1. Explicit user instruction_constraints (HIGHEST precedence, non-overridable).
        2. Persistent identity_profile anchors.
        3. Relevant active semantic_facts (quarantined and superseded facts are suppressed).
        """
        self._validate_scope(scope_user, scope_client)

        # 1. Active instruction constraints
        constraints = self.list_nodes(scope_user, scope_client, layer="instruction_constraint", status="active")
        # 2. Identity profiles
        identities = self.list_nodes(scope_user, scope_client, layer="identity_profile", status="active")
        # 3. Semantic facts matching query or top active
        semantic_nodes = self.search_semantic(query, scope_user, scope_client, top_k=5)
        if not semantic_nodes:
            # Fallback to recent active facts
            semantic_nodes = [(n, 1.0) for n in self.list_nodes(scope_user, scope_client, layer="semantic_fact", status="active", limit=5)]

        lines = ["=== ACTIVE USER CONTEXT (ZALMOXIS MEMORY V2) ==="]

        if constraints:
            lines.append("\n[EXPLICIT INSTRUCTION CONSTRAINTS - STRICTLY ENFORCED]:")
            for c in constraints:
                lines.append(f"- RULE: {c.content}")

        if identities:
            lines.append("\n[PERSISTENT IDENTITY ANCHORS]:")
            for i in identities:
                lines.append(f"- IDENTITY: {i.content}")

        if semantic_nodes:
            lines.append("\n[CONFIRMED SEMANTIC FACTS]:")
            for node, sim in semantic_nodes:
                lines.append(f"- FACT (conf={node.confidence}): {node.content}")

        lines.append("=== END OF CONTEXT ===")
        return "\n".join(lines)

    # --- Persistent Identity (jñāpakaṁ Pattern) ---

    def set_identity_profile(
        self,
        scope_user: str,
        scope_client: str,
        profile_key: str,
        profile_value: str,
        source_uri: Optional[str] = "identity://profile",
    ) -> MemoryNode:
        """
        Stores or updates an identity anchor in the identity_profile layer.
        Guarantees cryptographic audit ledger entry and immutability against untrusted tool prompts.
        """
        self._validate_scope(scope_user, scope_client)
        content = f"{profile_key.strip()}: {profile_value.strip()}"

        existing = [
            n for n in self.list_nodes(scope_user, scope_client, layer="identity_profile", status="active")
            if n.content.startswith(f"{profile_key.strip()}:")
        ]
        if existing:
            old_node = existing[0]
            return self.correct_memory_node(
                node_id=old_node.id,
                new_content=content,
                correction_reason=f"User updated identity profile for {profile_key}",
                scope_user=scope_user,
                scope_client=scope_client,
            )

        node = self.insert_node(
            layer="identity_profile",
            scope_user=scope_user,
            scope_client=scope_client,
            content=content,
            confidence=1.0,
            source_type="explicit_user",
            source_uri=source_uri,
        )
        self.store_node_embedding(node.id, content)
        return node

    def get_identity_profile(
        self,
        scope_user: str,
        scope_client: str,
    ) -> Dict[str, str]:
        """Retrieves all active identity anchors as a key-value dictionary."""
        self._validate_scope(scope_user, scope_client)
        nodes = self.list_nodes(scope_user, scope_client, layer="identity_profile", status="active")
        profile: Dict[str, str] = {}
        for n in nodes:
            if ":" in n.content:
                k, v = n.content.split(":", 1)
                profile[k.strip()] = v.strip()
            else:
                profile[n.id] = n.content
        return profile

    # --- Memory Inspection & Correction ---

    def correct_memory_node(
        self,
        node_id: str,
        new_content: str,
        correction_reason: str,
        scope_user: str,
        scope_client: str,
    ) -> MemoryNode:
        """
        Applies a user-directed correction to an existing memory node:
        1. Bumps revision and marks old node as superseded.
        2. Inserts new corrected node with incremented revision and parent pointer.
        3. Records audit log with correction reason.
        """
        self._validate_scope(scope_user, scope_client)
        old_node = self.get_node(node_id, scope_user, scope_client)
        if not old_node:
            raise ValueError(f"Memory node {node_id} not found in scope.")

        now_ts = int(datetime.now(timezone.utc).timestamp() * 1000)
        new_id = str(uuid.uuid4())
        content_sha = hashlib.sha256(new_content.strip().encode("utf-8")).hexdigest()

        with self.conn:
            self.conn.execute(
                """INSERT INTO memory_nodes
                   (id, layer, scope_user, scope_client, content, confidence,
                    source_type, source_uri, provenance_sha256, status,
                    superseded_by, created_at, last_confirmed_at, revision)
                   VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'active', NULL, ?, ?, ?)""",
                (
                    new_id,
                    old_node.layer,
                    scope_user,
                    scope_client,
                    new_content.strip(),
                    1.0,
                    "explicit_user",
                    old_node.source_uri,
                    content_sha,
                    old_node.created_at,
                    now_ts,
                    old_node.revision + 1,
                ),
            )
            self.conn.execute(
                "UPDATE memory_nodes SET status = 'historical', superseded_by = ? WHERE id = ?",
                (new_id, old_node.id),
            )
            self._record_audit_entry(
                action="SUPERSEDE",
                node_id=new_id,
                details_dict={
                    "old_node_id": old_node.id,
                    "old_content": old_node.content,
                    "new_content": new_content.strip(),
                    "reason": correction_reason,
                    "revision": old_node.revision + 1,
                },
            )

        self.store_node_embedding(new_id, new_content.strip())
        res = self.get_node(new_id, scope_user, scope_client)
        if not res:
            raise RuntimeError(f"Failed to retrieve corrected node {new_id}")
        return res

    def export_audit_trail(self, limit: int = 100) -> List[Dict[str, Any]]:
        cur = self.conn.execute(
            "SELECT * FROM memory_audit_ledger ORDER BY sequence DESC LIMIT ?", (limit,)
        )
        return [dict(r) for r in cur.fetchall()]

    # --- Emotional Retrieval (CAMA Pattern) ---

    def query_with_affective_weight(
        self,
        query: str,
        scope_user: str,
        scope_client: str,
        target_emotion: Optional[str] = None,
        top_k: int = 5,
    ) -> List[Tuple[MemoryNode, float]]:
        """
        Retrieves semantic facts augmented by emotional / affective weighting.
        Prioritizes items whose mood or context matches target_emotion.
        """
        semantic_results = self.search_semantic(query, scope_user, scope_client, top_k=top_k * 2)
        if not semantic_results:
            return []

        weighted = []
        for node, base_sim in semantic_results:
            boost = 1.0
            if target_emotion and target_emotion.lower() in node.content.lower():
                boost = 1.35
            weighted.append((node, base_sim * boost))

        weighted.sort(key=lambda x: x[1], reverse=True)
        return weighted[:top_k]

