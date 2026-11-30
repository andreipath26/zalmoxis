# ZALMOXIS AUDIT LEDGER CONTRACT
Version: 1.0.0 (Phase 0 Foundation)  
Status: **AUTHORITATIVE CANONICAL SPECIFICATION**  
Schema Reference: [`core/memory/schema/memory_v2.sql`](../../memory/schema/memory_v2.sql)

---

## 1. Purpose & Guarantees

The Zalmoxis Audit Ledger provides a tamper-evident, append-only record of every memory mutation, state transition, and hard-deletion across all memory tiers.

### Core Guarantees:
1. **Append-Only Immutability:** Ledger records can never be updated, truncated, or rewritten in place.
2. **Cryptographic Hash Chaining:** Every entry incorporates the SHA-256 digest of the immediately preceding record, forming a verifiable merkle chain from the genesis record ($S_0$).
3. **Zero Content Leaks in Tombstones:** When a record is expunged via `HARD_DELETE`, the ledger records the node ID, timestamp, and operation hash receipt, but **never** retains the raw deleted content text.

---

## 2. Hash Calculation Specification

For each audit record $k$ with sequence number $S_k$, timestamp $T_k$, action $A_k$, target node ID $N_k$, previous hash $H_{k-1}$, and JSON details payload $D_k$:

$$H_k = \text{SHA256}\left(S_k \parallel \text{":"} \parallel T_k \parallel \text{":"} \parallel A_k \parallel \text{":"} \parallel N_k \parallel \text{":"} \parallel H_{k-1} \parallel \text{":"} \parallel D_k\right)$$

* For the genesis record ($k=1$), $H_0 = \text{"GENESIS\_0000000000000000000000000000000000000000000000000000000000000000"}$.

---

## 3. Audited Operations

| Action | Trigger | Details JSON Payload Schema |
| :--- | :--- | :--- |
| `INSERT` | New node added to `memory_nodes` | `{"layer": "...", "source_type": "...", "confidence": 1.0, "provenance": "..."}` |
| `UPDATE` | Existing node re-confirmed or modified | `{"revision": 2, "previous_revision": 1, "field": "last_confirmed_at"}` |
| `SUPERSEDE` | Fact marked historical by newer fact | `{"superseded_by": "node-new-id", "reason": "user_update"}` |
| `QUARANTINE` | Contradiction detected; moved to quarantine | `{"conflict_id": "conf-1", "conflicting_with": "node-established"}` |
| `HARD_DELETE` | Complete erasure across memory layers | `{"certificate_id": "cert-1", "purged_layers": ["memory_nodes", "fts"]}` |
| `EXPORT_ARCHIVE` | Self-sovereign user export generated | `{"format": "sqlite_v2", "export_sha256": "..."}` |
