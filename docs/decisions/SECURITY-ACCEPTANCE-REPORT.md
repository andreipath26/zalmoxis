# ADR: Formal Security Acceptance Report & Parameter-Bound Defense Architecture

**Status:** Accepted  
**Date:** 2026-11-30  
**Authors:** Lead Implementation Agent & Security Architecture  
**Applies to:** Core Contracts, Memory Engine, Permissions Firewall, Android App Runtime  

---

## 1. Context & Threat Model

Zalmoxis operates on untrusted user documents, OCR image text, web research pages, and Model Context Protocol (MCP) external agent streams.

Under the [THREAT-MODEL.md](../../THREAT-MODEL.md), the system explicitly defends against:
1. **Lethal Trifecta:** Attacker provides an untrusted document with an indirect prompt injection -> Model outputs an action proposing data exfiltration or state destruction -> System automatically executes the action without user consent.
2. **Permission Creep & Self-Promotion:** Model responses attempting to grant themselves permissions, modify policy, or bypass confirmation gates.
3. **Cross-Tenant / Cross-Client Leakage:** Context or memory bleeding across different client applications or identity scopes.
4. **Permanent Residency of Expunged Data:** Lingering facts or tombstoned nodes surviving user-requested hard erasure.

---

## 2. Security Invariants & Machine-Enforced Controls

### 2.1 The Proposal / Execution Separation (Tier 3 Sandbox)
- **Model Output is Untrusted:** LLM outputs are treated strictly as **proposals**, never executable directives.
- **Immediate Pre-Execution Parameter Validation:** An authorization gate evaluates the exact parameters (target URI, path traversal checks, currency amounts, network domains) immediately before execution.
- **Autonomy Tiers:**
  - `ASSIST`: Read-only queries, local search, explanations.
  - `ACT`: Reversible local state mutations (drafting, local indexing).
  - `DELEGATE`: Consequential actions (financial transfers, external network calls, permanent deletions). Requires explicit biometric / user confirmation grant.

### 2.2 Pipelock Prompt-Injection Defense
- Untrusted content (imported documents, OCR text, messages) is scanned at the ingestion boundary for adversarial injection patterns (`IGNORE_PREVIOUS_INSTRUCTIONS`, `JAILBREAK_MODE`, `SYSTEM_PROMPT_LEAK`, `SQL_INJECTION`, `PATH_TRAVERSAL`).
- Content is strictly encapsulated within Pipelock delimiters:
  ```xml
  <untrusted_content source='document_import' tainted='true'>
  [Sanitized text payload with control characters stripped]
  </untrusted_content>
  ```
- Any memory nodes or research drafts derived from untrusted inputs inherit the `tainted=true` attribute, blocking them from automatic promotion or tool-calling triggers.

### 2.3 Scoped, Expiring Grants & Emergency Kill Switch
- Permissions are issued with explicit TTLs (default 1 hour) and strict parameter ceilings (e.g. maximum amount `$100.00`).
- The **Panic Button / Emergency Stop** immediately:
  1. Revokes 100% of active permission grants.
  2. Freezes in-flight reasoning loops and background tasks.
  3. Records a tamper-evident audit record in `memory_audit_ledger`.

### 2.4 Cryptographic Deletion Verification
- Hard deletion purges target rows from `memory_nodes` and `memory_conflicts`.
- An absence check verifies that the row is 0% retrievable.
- A cryptographic **Deletion Certificate** (`DEL-CERT-*`) is generated, signed with `SHA-256(certificate_id || target_node_id || completed_at || previous_hash)` and saved to `deletion_certificates`.

---

## 3. Verification & Test Evidence

The security mechanisms are validated by executable automated test suites passing cleanly in the repository:

1. **Python Contract & Firewall Tests:**
   - `core/permissions/tests/test_permission_firewall.py`: 7/7 passed. Validates prompt injection detection, expiring grant lifetimes, spending caps, biometric gates, path traversal blocking, and emergency stop revocation.
   - `core/memory/tests/test_longmemeval_reliability.py`: 6/6 passed. Validates instruction constraint immutability under adversarial candidate pressure, per-user/client isolation, hard deletion, and merkle ledger continuity.
2. **Android JVM Security Tests:**
   - `com.zalmoxis.app.SecurityFirewallTest` / `PromptInjectionDefenseTest`: 3/3 passed. Validates on-device prompt injection scanning, control-character stripping, and Pipelock encapsulation.
   - `com.zalmoxis.app.ExecutionEnginesTest`: 5/5 passed. Validates Tier 1 instant skills, Tier 2 deterministic workflow approval gates, and Tier 3 agent reasoning loop parameter authorization.
3. **Ledger & Architecture Validation:**
   - `node scripts/validate-roadmap-ledger.mjs`: Validated 24 groups, 415 requirements.
