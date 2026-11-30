# Defense Architecture: Air-Gapped Operational Model & Tactical Edge Profile

**Status:** Specified & Implemented  
**Date:** 2026-11-30  
**Authors:** Systems Engineering & Security Architecture  
**Applies to:** Phase 9 Defense Requirements & Edge Deployments  

---

## 1. Operational Context & Scope

For defense, critical infrastructure, and high-assurance environments, Zalmoxis must operate in complete network isolation with verifiable cryptographic boundaries and deterministic execution.

Under the Defense Operational Profile, the system guarantees:
1. **Zero Outbound Transmissions:** Radios (Cellular, Wi-Fi, Bluetooth) are disabled or blocked at the kernel/OS firewall level; all inference, knowledge retrieval, and memory operations execute strictly on-device.
2. **Deterministic Information Extraction:** Document classification and structured intelligence extraction (entities, reference IDs, obligations, deadlines) execute with 100% reproducible local parsers.
3. **Provable Zeroization (Hard Erase):** Cryptographically verifiable deletion certificates confirm that sensitive operational data has been expunged with zero residual cache artifacts.
4. **Hardware-Budgeted Execution:** Thermal and power throttling adapt runtime loads to ensure battery endurance in tactical edge field conditions.

---

## 2. Technical Architecture

```mermaid
flowchart TD
    TacticalSensors["Tactical Sensors / Documents / Audio"] --> IngestionEngine["Air-Gapped Ingestion Engine\n(Plaintext / PDF / DOCX / EML / OCR)"]
    IngestionEngine --> PipelockFilter["Pipelock Prompt-Injection Defense\n(Strict XML Encapsulation & Taint Tracking)"]
    PipelockFilter --> LocalBrain["On-Device Local Brain\n(LiteRT-LM / KILN llama.cpp CPU/NPU)"]
    LocalBrain --> ProposalBoundary["Proposal / Execution Isolation Barrier\n(Machine-Enforced Parameter Validation)"]
    ProposalBoundary --> ActionGate{"Autonomy Gate\n(Assist / Act / Delegate)"}
    ActionGate -->|Authorized| LocalMemory["Memory Core v2 (SQLite)\n(5 Layers + Merkle Audit Ledger)"]
    ActionGate -->|Denied / Expired| AuditLedger["Append-Only Merkle Hash Chain"]
    EmergencyWipe["Zeroization Trigger\n(Panic Button / Wipe Protocol)"] -.->|Immediate Erase| LocalMemory
```

### 2.1 The Zeroization (Panic Wipe) Protocol
When a tactical zeroization command or panic button is triggered:
1. All active cryptographic keys and memory nodes are purged from the SQLite database.
2. An unrecoverable cryptographic deletion certificate is generated.
3. The in-memory runtime engine terminates immediately and clears process memory (`RAM scrubbing`).

### 2.2 Integration Partners & Standards
- Conforms to **OWASP MASVS** (Mobile Application Security Verification Standard) Level 2 / Resilience requirements.
- Standardized Model Context Protocol (MCP) tool schemas allow interoperability with approved tactical radios (e.g. TrellisWare, Silvus) via encrypted local transport without cloud routing.

### 2.3 External Dependency Gate
- While the architecture, air-gap profile, zeroization protocols, and local engines are fully implemented in the repository, live procurement agreements, formal defense contracts, and classified field hardware deployments require external sovereign authorization and program funding.
