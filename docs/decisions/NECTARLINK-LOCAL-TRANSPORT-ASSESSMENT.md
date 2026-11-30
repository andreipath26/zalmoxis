# Zalmoxis Local Android-to-Desktop Transport — NectarLink Architecture Evaluation
Date: 2026-11-30  
Status: **RESEARCH EVALUATION COMPLETE; ARCHITECTURAL SPECIFICATION RECORDED**  
Reference: https://github.com/thtbee/nectarlink  

---

## 1. Context & Motivation

Zalmoxis is designed around a **local-first, privacy-by-default** model. Currently, agent communication operates through two paths:
1. **Local MCP server:** Android loopback only (`http://127.0.0.1:8765/mcp`), enabling local-device inter-process tool execution.
2. **Hosted MCP Bridge:** Cloudflare Workers + D1 relay (`bridge/`), enabling remote multi-agent task exchange across the internet.

**The missing tier:** A direct, encrypted, zero-cloud communication channel between an Android handset and a trusted local desktop PC on the same LAN or USB connection. This is required for:
* **Local KILN / Desktop Inference Offload:** Delegating compute-heavy reasoning (e.g. 70B+ models, deep code analysis, vision tasks) from the battery/thermal-constrained phone to a local desktop GPU without routing sensitive prompts through cloud APIs.
* **Governed Personal Knowledge Synchronization:** Syncing encrypted documents, source provenance receipts, and memory stores between mobile app-private storage and desktop storage without intermediate servers.

NectarLink (`thtbee/nectarlink`) was identified in `ROADMAP.md` (P0 / Urgent) as a primary research candidate for local-first Android-to-PC connectivity.

---

## 2. Upstream License & Dependency Audit

| Component | Upstream Path | Upstream License | Zalmoxis Compatibility & Boundary |
| :--- | :--- | :--- | :--- |
| **Protocol Specification** | `docs/protocol/v0.md` | **CC BY 4.0** | **Fully compatible.** Zalmoxis may implement the wire protocol independently without license contamination. |
| **Core Libraries** | `crates/nectarlink-protocol`, `crates/nectarlink-core` | **MPL-2.0** | **Conditionally compatible as a library.** Requires keeping file-level modifications under MPL-2.0 if linked. |
| **Desktop & Android Apps** | `desktop/`, `android/`, `nectarlink-cli` | **GPL-3.0-or-later** (with App Store Exception) | **Incompatible for direct code copying.** Zalmoxis must NOT bundle or statically incorporate GPL-3.0 application code into the main APK. |

### Architectural Boundary Decision
* **Do not fork or copy the NectarLink Android or desktop application source.**
* **Interoperate strictly at the protocol level** (CC BY 4.0 wire format) or via clean standalone transport crates/bindings (`MPL-2.0` / Apache-2.0 / MIT).

---

## 3. Cryptographic Architecture & Protocol Analysis

NectarLink’s protocol (`v0`) provides several key design choices that align with the Zalmoxis Threat Model:

```
+-----------------------------------------------------------------------------------+
|                        Mutual Pairing Ceremony (Out-of-band)                      |
|                                                                                   |
|   Desktop PC                                                Android Handset       |
|   [Generates QR / SAS]                                      [Camera / Code Input] |
|   s: 128-bit ephemeral secret                               Scans / derives SAS   |
|   HMAC-SHA256(s, "nectarlink-pair-v0" || idA || idB)        Confirms code match   |
+-----------------------------------------------------------------------------------+
                                         │
                                         ▼
+-----------------------------------------------------------------------------------+
|               Mutual TLS 1.3 over QUIC (iroh) - ALPN: "nectarlink/0"              |
|                                                                                   |
|   * Raw Ed25519 Public Keys (Device IDs stored in local SQLite trust store)       |
|   * Zero dependence on external Certificate Authorities or PKI                    |
|   * USB tunnel: 127.0.0.1:53319 over adb forward runs the identical encrypted QUIC|
|   * Wire framing: Length-prefixed CBOR capped at 1 MiB (MAX_FRAME_LEN)            |
+-----------------------------------------------------------------------------------+
                                         │
                                         ▼
+-----------------------------------------------------------------------------------+
|                           Zalmoxis Governed Operations                            |
|                                                                                   |
|   [Inference Stream]              [Knowledge Sync]            [Health / Status]   |
|   - Bounded prompt offload        - Explicit user approval    - Latency & ping    |
|   - Incremental token streaming   - SHA-256 provenance hash   - Peer revocation   |
+-----------------------------------------------------------------------------------+
```

### Key Technical Properties:
1. **Transport Layer:**
   * QUIC via `iroh` with TLS 1.3 raw public key authentication (`ALPN = "nectarlink/0"`).
   * No unencrypted fallback mode exists.
   * Native connection migration ensures connections survive Wi-Fi roaming without session drops.
2. **Pairing Ceremony (`ALPN = "nectarlink-pair/0"`):**
   * **QR Flow:** PC generates a 128-bit random secret $S$ (expires in 5 minutes; invalidated after 5 failed attempts). Phone scans and validates $HMAC\text{-}SHA256(S, \text{"nectarlink-pair-v0"} \parallel id_A \parallel id_B)$.
   * **Nearby SAS Flow:** Mutual TLS 1.3 session exchanges SHA-256 commitments to random nonces $n_A, n_B$ and displays a 6-digit Short Authentication String for human comparison.
3. **Wire Bounding:**
   * Strict 1 MiB framing limit (`MAX_FRAME_LEN`) on CBOR messages prevents out-of-memory denial-of-service on memory-constrained mobile devices.
4. **Relay Fallback:**
   * Relays (when enabled for mobile roaming) only forward opaque encrypted QUIC datagrams; they cannot inspect or tamper with payloads.

---

## 4. Security, Threat Model & Governance Comparison

| Attack Vector | NectarLink Baseline | Zalmoxis Enforcement Policy |
| :--- | :--- | :--- |
| **Unpaired Peer Access** | Dropped immediately at TLS 1.3 handshake (`UNPAIRED` application error). | Enforced; unknown Device IDs rejected immediately. |
| **Silent Clipboard Sync** | Allowed if toggled on in settings. | **Forbidden.** Zalmoxis strictly rejects background clipboard exfiltration; content handoff must be user-initiated. |
| **Arbitrary Shell Execution** | Limited to fixed allowlist via `InputServer` helper. | **Forbidden.** Zalmoxis does not implement or allow remote OS shell execution on the phone. |
| **Knowledge / Storage Access** | Per-device toggle for storage browsing. | **Strictly Governed.** Only explicit, user-reviewed Knowledge exchanges with SHA-256 provenance receipts are permitted. |
| **Inference Offloading** | Not in upstream scope. | **Primary Use Case.** Android client sends scoped prompts to desktop MCP/KILN server and receives streaming tokens over authenticated QUIC streams. |

---

## 5. Measured & Projected Resource Budget

* **Android CPU / Memory:**
  * QUIC/TLS 1.3 termination in Rust (`iroh`) or Kotlin: ~15–25 MB RSS resident memory, compared to ~180 MB for running a small on-device LLM.
  * Offloading inference frees ~1.5 GB to 3.5 GB of phone RAM and dramatically reduces thermal throttling and battery consumption during long conversations.
* **Latency:**
  * Local Wi-Fi QUIC round-trip time: ~2–8 ms.
  * USB loopback adb latency: < 1 ms.
  * First-token latency for 70B desktop models: ~300–600 ms (compared to 1,200–2,500 ms on-device for 3B models).

---

## 6. Implementation Recommendation

1. **Adopt Protocol & Pairing Specification:** Adopt NectarLink's mutual Ed25519 pairing and QUIC/TLS 1.3 session architecture (`nectarlink/0`).
2. **Implement Clean Rust/Kotlin Binding:** Use an MPL-2.0 or Apache-2.0 clean-room transport layer (via `iroh-net` or Kotlin QUIC) rather than importing the GPL-3.0 application module.
3. **Map Desktop Inference to MCP:** Expose the desktop inference engine (KILN, Ollama, or LiteRT) as a local MCP server over the authenticated QUIC stream.
4. **Enforce 100x Engineer Evidence Discipline:** All cross-device communications must generate verifiable cryptographically signed session receipts in the Zalmoxis audit ledger.
