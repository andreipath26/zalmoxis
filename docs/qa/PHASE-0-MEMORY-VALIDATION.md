# Phase 0: Memory Core Validation Report

**Date:** 2026-12-08  
**Branch:** `feat/phase-0-memory-parity`  
**Scope:** Canonical 5-layer memory core, float32 BLOB vector retrieval, episodic graph, conflict quarantine, supersession history, RGMem interference-safe context assembly, hard deletion certificates, and portable export/import across Python (`core/memory`) and Android (`LocalMemoryCore` v4).

---

## 1. Architecture & Contract Coverage

| Phase 0 Requirement | Python Engine (`memory_engine.py`) | Android Engine (`LocalMemoryCore.kt` v4) |
| :--- | :--- | :--- |
| **5-Layer Schema** (`instruction_constraint`, `semantic_fact`, `episodic_event`, `identity_profile`) | `memory_v2.sql` | `LocalMemoryCore` v4 SQLite tables |
| **Vector Retrieval** (`<200ms` at `1000+` memories) | `memory_embeddings` (64-dim cosine) | `memory_embeddings` (IEEE-754 `float32` BLOB + `LocalMemoryVectorCodec`) |
| **Episodic Graph** (Graphiti / GAM) | `memory_edges` + timeline | `memory_edges` + `addEdge` |
| **Conflict Quarantine** | `memory_conflicts` + confirm/retain | `MemoryConflictDetector` + `saveFactWithConflictCheck` + `MemoryFactsPanel` UI |
| **Historical Supersession** | `status='historical'`, `superseded_by` | `correctUserFact` + `listHistoricalNodes` + `MemoryFactsPanel` UI |
| **Instruction Precedence & Context Injection** | `build_interference_safe_prompt_context` | `buildInterferenceSafePromptContext` wired into `MainActivity.kt` Chat |
| **Hard Deletion + Certificates** | `deletion_certificates` + `memory_audit_ledger` | `hardDeleteNodeWithCertificate` (purges nodes, edges, embeddings, conflicts) |
| **Portable Export / Import** | `export_memory` / `import_memory` | `MemoryFactsPanel` Export & Import (`zalmoxis-portable-export-v1`) |

---

## 2. Automated Verification Results

1. **Python Memory & LongMemEval-Style Benchmark (`core/memory/tests/`): 19/19 PASS**
   - `test_sqlite_semantic_retrieval_under_200ms_at_1200_memories`: Seeded **1,200 memories** in SQLite with 64-dim embeddings and verified top-1 semantic retrieval completes in **< 200 ms**.
   - `test_multi_session_supersession_and_cross_client_isolation`: Verified multi-session fact correction marks prior revision `historical`, preserves `instruction_constraint` precedence, and enforces **zero cross-client leakage**.
   - `test_longmemeval_reliability.py` (9/9), `test_memory_contract.py` (5/5), `test_memory_advanced.py` (3/3).

2. **Android Unit Tests (`MemoryVectorAndContractTest.kt` + full suite):**
   - Verified `float32` BLOB round-trip fidelity (`1e-6f`).
   - Verified **1,200 float32 vector scan** completes in **< 200 ms** on JVM.
   - Verified `MemoryConflictDetector` catches direct negations and key-value overrides while permitting unrelated facts.
   - Verified `MemoryScopePolicy` validation and `LocalMemoryCore` schema v4 parity.

---

## 3. Remaining External Hardware Gate
- On-device **Pixel / target Android phone** end-to-end latency profiling (`<200ms` at 1,000+ memories on physical mobile flash + CPU) requires installing the assembled APK on physical hardware.
