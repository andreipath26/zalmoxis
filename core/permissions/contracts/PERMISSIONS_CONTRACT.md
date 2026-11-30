# ZALMOXIS PERMISSION ARCHITECTURE CONTRACT
Version: 1.0.0 (Phase 0 Foundation)  
Status: **AUTHORITATIVE CANONICAL SPECIFICATION**  

---

## 1. Non-Bypassable Invariants

1. **Biometrics != Informed Consent:** A biometric unlock (fingerprint/face) merely confirms human presence. Every consequential action must explicitly bind authorization to:
   * The exact target tool and operation.
   * The bound parameters (e.g., recipient address, payment amount, repository URL).
   * The explicit blast radius and reversible/irreversible status.
2. **Fail-Closed Default:** If a workflow exceeds its bounded authorization, encounters ambiguous parameters, or loses network/agent trust, it must fail closed and require interactive human confirmation.
3. **No Silent Elevation:** Neither local prompts nor external MCP agent messages may dynamically escalate their own permission scope.

---

## 2. Autonomy Tiers & Enforcement Rules

| Tier | Capabilities | Consequential Actions Allowed | Confirmation Requirement |
| :--- | :--- | :--- | :--- |
| **Assist** | Read approved memory, answer queries, perform read-only research, synthesize local drafts. | **NONE.** No device mutations, no outbound transmissions. | Default posture. Any external transmission prompts user. |
| **Act** | Execute pre-approved local tools (e.g., save memory fact, export benchmark report, fetch designated repo). | **Bounded.** Restricted to pre-declared tools and local storage. | Interactive confirmation at defined risk thresholds. |
| **Delegate** | Run asynchronous background workflows (e.g., scheduled research, MCP task responses). | **Strictly Scoped.** Requires pre-authorized spending caps, hard time limits, and fixed target destinations. | Advance authorization token with automatic expiration. |

---

## 3. Remote & MCP Agent Boundary Policy

1. Remote MCP connections (via local server or NectarLink bridge) have **zero implicit permission** to:
   * Read raw user memory nodes tagged with `instruction_constraint` or `identity_profile`.
   * Access device hardware (camera, microphone) without an explicit in-app prompt and persistent Android notification.
   * Modify personal files outside the designated Zalmoxis workspace.
2. All tool execution requests arriving via MCP are placed in an approval queue requiring explicit user interaction unless specifically covered by an active, unexpired `Delegate` lease.
