# ZALMOXIS MEMORY CONTRACT
Version: 1.0.0 (Phase 0 Foundation)  
Status: **AUTHORITATIVE CANONICAL SPECIFICATION**  
Schema: [`core/memory/schema/memory_v2.sql`](../schema/memory_v2.sql)

---

## The Eight Foundational User Questions

Every Zalmoxis installation guarantees that the user can deterministically answer the following eight questions directly from their own on-device memory store, without contacting external servers or trusting opaque neural hallucinations:

---

### 1. What does Zalmoxis believe about me?
* **Guarantee:** The user has full visibility into all active beliefs, preferences, and identity parameters held by the assistant.
* **Deterministic Query:**
  ```sql
  SELECT id, layer, content, confidence, last_confirmed_at 
  FROM memory_nodes 
  WHERE scope_user = :user_id 
    AND status = 'active'
  ORDER BY 
    CASE layer 
      WHEN 'instruction_constraint' THEN 1 
      WHEN 'identity_profile' THEN 2 
      WHEN 'semantic_fact' THEN 3 
      ELSE 4 
    END, 
    last_confirmed_at DESC;
  ```
* **Precedence Rule:** `instruction_constraint` (explicit rules such as "never mention X", "always answer in Romanian") has absolute precedence over `semantic_fact` and passive traits.

---

### 2. Where did each fact come from?
* **Guarantee:** Every piece of stored knowledge is cryptographically bound to its provenance source.
* **Provenance Fields:**
  * `source_type`: `explicit_user` (spoken/typed), `system_inferred` (model-derived), `tool_output` (research), or `document_import`.
  * `source_uri`: Local file URI, conversation turn ID, or commit hash.
  * `provenance_sha256`: SHA-256 digest of the original source text or document at the moment of ingestion.

---

### 3. When was it last confirmed?
* **Guarantee:** Knowledge does not remain fresh indefinitely; temporal validity is explicitly recorded.
* **Fields:** `created_at` (epoch milliseconds) and `last_confirmed_at`. When an existing belief is restated or confirmed during interaction, `last_confirmed_at` is updated without creating duplicate entries.

---

### 4. How certain is it?
* **Guarantee:** Probabilistic inferences cannot masquerade as established facts.
* **Scoring Rules:**
  * `explicit_user` facts: `1.0` (unconditional certainty).
  * `system_inferred` candidates: initial score `<= 0.70`. Inferred candidates cannot be promoted to `semantic_fact` without explicit user review.
  * Below `0.50` or detected contradictions: quarantined immediately into `memory_conflicts`.

---

### 5. Which workflows can access it?
* **Guarantee:** Memory access is enforced at the database level via SQL parameter binding, not prompt instruction.
* **Isolation Scopes:**
  * `scope_user`: Per-user security boundary (e.g., `local-owner`).
  * `scope_client`: Per-tool or per-workflow boundary (e.g., `personal`, `workspace-agent`, `mcp-bridge`).
  * Remote MCP agents are restricted to their explicit client scope and cannot read `instruction_constraint` or `identity_profile` unless specifically granted.

---

### 6. What has been marked historical?
* **Guarantee:** When a fact changes (e.g., "I moved to Cluj" superseding "I live in Bucharest"), the prior belief is not silently erased or mutated in place.
* **Traceability:**
  ```sql
  SELECT m.id, m.content AS historical_content, m.last_confirmed_at, 
         n.id AS replacement_id, n.content AS current_content
  FROM memory_nodes m
  JOIN memory_nodes n ON m.superseded_by = n.id
  WHERE m.status = 'historical' AND m.scope_user = :user_id;
  ```

---

### 7. What remains after I delete it?
* **Guarantee:** Hard-delete removes content completely across all memory layers.
* **Erasure Protocol:**
  1. The record in `memory_nodes` is deleted via `DELETE` (or zero-filled).
  2. Any associated vectors or index tokens in SQLite FTS5 / BM25 are expunged.
  3. The append-only `memory_audit_ledger` logs a `HARD_DELETE` entry recording the node ID, timestamp, and a hash receipt of the operation.
  4. A cryptographically verifiable `deletion_certificates` record is generated containing:
     $$\text{certificate\_sha256} = \text{SHA256}(\text{certificate\_id} \parallel \text{target\_node\_id} \parallel \text{completed\_at} \parallel \text{previous\_hash})$$
  5. **Zero residual content remains:** The fact text is not preserved in any tombstone.

---

### 8. Can I export everything and use it without Zalmoxis's servers?
* **Guarantee:** Complete data sovereignty. The user can export their entire memory core at any time.
* **Standard Export Format:**
  * An encrypted or plaintext self-contained SQLite file (`memory_export.db`) or standardized JSON package (`memory_export.json`).
  * Fully readable by standard tools (`sqlite3`, Python, jq) with zero proprietary dependencies.
