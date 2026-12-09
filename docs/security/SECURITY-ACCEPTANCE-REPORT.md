# Zalmoxis Consolidated Security Acceptance Report (Phase 6 & Play/Direct Separation)

**Document Date:** 2026-12-09  
**Supersedes / Reconciles Earlier Drafts:** Consolidates [docs/decisions/SECURITY-ACCEPTANCE-REPORT.md](../decisions/SECURITY-ACCEPTANCE-REPORT.md) (`2026-11-30`), [docs/qa/PHASE-6-SECURITY-ACCEPTANCE.md](../qa/PHASE-6-SECURITY-ACCEPTANCE.md) (`2026-12-08`), [docs/security/OWASP-MASVS-ASSESSMENT.md](./OWASP-MASVS-ASSESSMENT.md), and [docs/security/PRE-SHIP-SAFETY-CHECKLIST.md](./PRE-SHIP-SAFETY-CHECKLIST.md) against current `main` source code and [THREAT-MODEL.md](../../THREAT-MODEL.md).  
**Release Readiness State:** **`release_ready: false`** (Internal software security controls and automated unit/integration tests pass; physical handset verification, Play-specific AI Content Safety UI, release R8 hardening, and **independent external penetration testing / third-party OWASP MASVS audit** remain outstanding).

---

## 1. Executive Summary & Honest Audit Boundary

Zalmoxis defends against the **Lethal Trifecta** defined in [THREAT-MODEL.md](../../THREAT-MODEL.md) (*private data access + untrusted prompt injection + external egress*) through deterministic, non-LLM authorization boundaries implemented outside model context.

**Critical Epistemic Distinction:**
- Earlier November 2026 documents ([`OWASP-MASVS-ASSESSMENT.md`](./OWASP-MASVS-ASSESSMENT.md) and [`PRE-SHIP-SAFETY-CHECKLIST.md`](./PRE-SHIP-SAFETY-CHECKLIST.md)) marked status as `"PASSED / VERIFIED"` / `"Verified for Release"` based solely on internal source implementation and unit tests.
- As reconciled on **2026-12-09** in [PROJECT-STATE.md](../../PROJECT-STATE.md) (`release_ready: false`), **only internal automated software verification has been performed**. **No external third-party penetration test, physical StrongBox/TEE hardware attestation, live Cloudflare deployment test, or independent OWASP MASVS L2 audit has been completed.**

---

## 2. Implemented Phase 6 & Cross-Stack Security Controls (Code-Verified)

| Control Domain | Source Components | Enforced Security Invariant | Automated Test Coverage |
| :--- | :--- | :--- | :--- |
| **Prompt Injection & Pipelock Isolation** | [`PromptInjectionDefense.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/security/PromptInjectionDefense.kt), [`PromptInjectionSanitizer`](../../android/app/src/main/kotlin/com/zalmoxis/app/expansion/SecurityUxReleaseExpansion.kt#L67-L82) | Strips control chars (`\x00-\x1F`, `\x7F`), detects adversarial patterns (`IGNORE_PREVIOUS_INSTRUCTIONS`, `JAILBREAK_MODE`, `SYSTEM_PROMPT_LEAK`, `SQL_INJECTION`, `PATH_TRAVERSAL`), encapsulates untrusted inputs in `<untrusted_content source='...' tainted='true'>`, and taints derived memory nodes. | `PromptInjectionDefenseTest.kt`, `SecurityHardeningPhase6Test.kt`, `MainActivity.kt` chat & `NativeResearch` wiring |
| **First-Match-Wins Taint & SSRF Egress Guard** | [`EgressGuardPolicy`](../../android/app/src/main/kotlin/com/zalmoxis/app/security/SecurityHardeningEngine.kt#L37-L82) | Tainted payloads (`UNTRUSTED_WEB`, `UNTRUSTED_DOCUMENT`, `UNTRUSTED_OCR`, `UNTRUSTED_BRIDGE`, `UNTRUSTED_NOTIFICATION`) cannot trigger tool calls without explicit confirmation. Outbound HTTP/non-TLS, `localhost`, `127.0.0.1`, `::1`, `169.254.169.254`, and RFC1918 IPv4 literals are rejected. | `SecurityHardeningPhase6Test.kt`, `NativeResearchPolicyTest.kt`, `GeneralWebResearchTest.kt` |
| **Proposal / Execution Separation & SHA-256 Action Binding** | [`ActionApproval.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/security/ActionApproval.kt), [`AgentReasoningLoop.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/execution/AgentReasoningLoop.kt), [`ActionPreviewDialog.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/ui/ActionPreviewDialog.kt) | System prompts (`LiteRtLmRuntime`, `gguf_jni.cpp`) assert the LLM has no tools. `FunctionGemmaToolParser` outputs are treated solely as untrusted proposals; `ActionApprovalPolicy` binds user approval to exact SHA-256 of action type, title, destination, and payload—any post-approval mutation invalidates execution. | `ExecutionEnginesTest.kt`, `ThreeTierExecutionEngineTest.kt`, `ProactiveAndActionApprovalTest.kt` |
| **Scoped Delegation & Biometric Gates** | [`ScopedDelegationEngine.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/security/ScopedDelegationEngine.kt), [`BiometricAuthManager.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/security/BiometricAuthManager.kt), `core/permissions/src/permission_firewall.py` | Replaces unrestricted Full Trust with 1-hour expiring capability grants (`SUMMARIZE_APPROVED_FOLDERS`, `ORGANIZE_LOCAL_NOTES`, `RUN_PREAPPROVED_WORKFLOWS`). High-impact actions (money transfers, credentials, permission grants) require `ALWAYS_FRESH_AUTH` + device lock/biometric gate. Panic Stop (`TaskDashboardScreen`) persists across restarts, revokes 100% of grants, cancels jobs, and blocks MCP tasks. | `ScopedDelegationEngineTest.kt`, `DeviceAutomationTest.kt`, `test_permission_firewall.py` (7/7) |
| **Hardware-Backed Secrets Vault** | [`LocalSecretsVault`](../../android/app/src/main/kotlin/com/zalmoxis/app/security/SecurityHardeningEngine.kt#L88-L139), [`CloudLlmProviderClient.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/cloud/CloudLlmProviderClient.kt) | Uses `AndroidKeyStore` AES-256-GCM (256-bit key, random IV, 128-bit tag). Calling `getSecret(..., callerIsModel = true)` throws `SecurityException`. Paired with `ProviderCostCircuitBreaker` (`$1/$5/$10` daily caps) & `ConfidentialContactGuard`. | `CloudLlmProviderTest.kt`, `SecurityHardeningPhase6Test.kt` |
| **Factual Grounding & Sub-Agent Divergence Guards** | [`AletheiaTruthCompiler.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/security/AletheiaTruthCompiler.kt), [`SubAgentDivergenceMonitor`](../../android/app/src/main/kotlin/com/zalmoxis/app/security/AletheiaTruthCompiler.kt#L74-L98) | Flags ungrounded model claims against confirmed memory context (`[ALETHEIA WARNING: ...]`). Blocks any sub-agent capability outside its allowlisted capability set and logs divergence alerts. | `TruthAndSecurityTest.kt`, `SecurityHardeningPhase6Test.kt` |
| **Memory Isolation, Merkle Audit & Cryptographic Erasure** | [`LocalMemoryCore.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/LocalMemoryCore.kt), `core/memory/src/memory_engine.py`, `core/audit/` | SQLite v6 enforces per-user/per-client scopes (`MemoryScopePolicy`), quarantines contradictions (`memory_conflicts`), maintains hash-chained `memory_audit_ledger`, and purges `memory_nodes`, `memory_conflicts`, `memory_edges`, `memory_embeddings`, and `memory_fts` with `DEL-CERT-*` SHA-256 deletion certificates. | `MemoryVectorAndContractTest.kt`, `test_longmemeval_reliability.py`, `test_audit_ledger.py` |
| **Loopback MCP & Native JNI Hardening** | [`LocalMcpServerService.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/LocalMcpServerService.kt), [`gguf_jni.cpp`](../../android/app/src/main/cpp/gguf_jni.cpp), [`NativeGguf.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/NativeGguf.kt) | Loopback MCP binds exclusively to `127.0.0.1:8765`, requires 256-bit constant-time bearer comparison (`MessageDigest.isEqual`), rejects non-loopback `Origin`, caps body at `64 KiB`, rate-limits to `120 req/min`, and rejects tasks (`403`) on Emergency Stop. Native JNI caps input at `64 KiB`, rejects null bytes in paths/prompts, clamps `n_ctx` (`512..2048`) and threads (`1..4`), and links with `-Wl,-z,max-page-size=16384`. | `LocalMcpInteropTest.kt`, `NativeRuntimeHardeningTest.kt`, `NativeGgufTest.kt` |
| **Catalog Digest Pinning & Backup Crypto** | [`ModelCatalog.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/ModelCatalog.kt), [`ModelTransferEngine.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/ModelTransferEngine.kt), [`EncryptedVaultBackup`](../../android/app/src/main/kotlin/com/zalmoxis/app/expansion/SecurityUxReleaseExpansion.kt#L24-L56) | Model/voice downloads allowlisted to pinned Hugging Face commits + exact byte lengths + SHA-256 verification before activation and on load. `.zalmoxis` backups use PBKDF2WithHmacSHA256 (`120,000` iter) + AES-256-GCM. | `ModelProvisioningTest.kt`, `ModelTransferReliabilityTest.kt`, `VoiceAssetIntegrityTest.kt`, `Expansion50PointTest.kt` |

---

## 3. Play vs. Direct Flavor Isolation & Attack-Surface Reduction

Splitting Android distribution into **`direct` (`com.zalmoxis.app`)** and **`play` (`com.zalmoxis.app.play`)** (detailed in [GOOGLE-PLAY-POLICY-COMPLIANCE.md](../compliance/GOOGLE-PLAY-POLICY-COMPLIANCE.md)) provides concrete security isolation benefits beyond Play Store policy compliance:

1. **Elimination of High-Privilege Surfaces in `play` Builds:**
   - **Accessibility Removal:** Removing [`ZalmoxisAccessibilityService`](../../android/app/src/main/kotlin/com/zalmoxis/app/service/ZalmoxisAccessibilityService.kt) and `BIND_ACCESSIBILITY_SERVICE` from the `play` flavor eliminates the cross-app window-content reading and UI-automation attack surface (`Malicious Applications` adversary in [THREAT-MODEL.md](../../THREAT-MODEL.md#L33-L38)) for mainstream Play Store users.
   - **Package Installer Removal:** Removing `REQUEST_INSTALL_PACKAGES` and [`GitHubAppUpdates`](../../android/app/src/main/kotlin/com/zalmoxis/app/GitHubAppUpdates.kt) from `play` eliminates in-app APK fetching and delegates binary integrity/key management to Google Play App Signing + Play In-App Updates.
   - **Notification Listener Isolation:** Omitting or keeping `ZalmoxisNotificationListenerService` disabled/absent in initial `play` builds prevents third-party app notification streams from entering prompt context (while `direct` retains OTP regex filtering + `PromptInjectionDefense`).
2. **Android OS Sandbox Isolation Between Editions:**
   - Because `com.zalmoxis.app` and `com.zalmoxis.app.play` carry distinct application IDs and distinct signing keys, Android enforces strict UID/SELinux filesystem isolation between them. Moving data across editions happens strictly via explicit user-encrypted `.zalmoxis` PBKDF2/AES-GCM archives—hardware-bound `AndroidKeyStore` secrets are never exported.

---

## 4. Generative AI Content Safety Guard & In-App Reporting Requirement

Current source analysis (`2026-12-09`) identifies a **mandatory security and Google Play policy gap** in generative AI output governance:

- **What Currently Exists:**
  - Input injection scanning (`PromptInjectionDefense`, `PromptInjectionSanitizer`),
  - Non-tool system instructions in `LiteRtLmRuntime` and `gguf_jni.cpp`, and
  - Factual grounding check (`AletheiaTruthCompiler`) flagging unsupported claims relative to stored local memory.
- **What Is Missing (Play-Blocking Prerequisite):**
  1. **Proactive Prohibited-Content Safeguard:** Zalmoxis does **not yet** enforce a dedicated deterministic + classifier safety guard checking user prompts and generated LLM/BYOK outputs against prohibited harm categories (CSAM/exploitation, self-harm instruction, cyber-exploitation/CBRN, non-consensual intimate content, fraud facilitation). Relying solely on raw GGUF/LiteRT base model weights is insufficient for Play compliance and safe deployment.
  2. **In-App Offensive Output Reporting UI:** Zalmoxis does **not yet** provide a prominent **"Report / Flag offensive output"** button inline on Chat responses and generated drafts that lets users flag harmful outputs without leaving the app (creating a local safety log / redacted optional feedback report without silently exfiltrating private memory).

**Remediation Target:** Implement `GenerativeContentSafetyGuard` + inline `Report Output` action on Chat/Draft cards (with unit tests verifying blocked prompt/output classes and sanitized report generation) before any Play Store closed-testing submission.

---

## 5. OWASP MASVS v2 Internal Controls vs. External Audit Boundary

| MASVS v2 Category | Internal Software Controls Implemented | Honest Gaps & External Audit Prerequisites |
| :--- | :--- | :--- |
| **MASVS-STORAGE** | `allowBackup="false"`, app-private SQLite (`MODE_PRIVATE`), Keystore AES-256-GCM vault, zero PII in `BetaFeedbackExporter`, SHA-256 deletion certificates (`DEL-CERT-*`), `EncryptedVaultBackup`. | **Pending Physical Check:** Verify `adb backup` extraction rejection on Android 14–16 hardware; verify SQLite/FTS5 residual page wiping (e.g., `VACUUM` or `PRAGMA secure_delete = ON` verification on hard delete); unify full JSON payload into `.zalmoxis` archive. |
| **MASVS-CRYPTO** | `AndroidKeyStore` AES-256-GCM (`128`-bit tag, random IV), `PBKDF2WithHmacSHA256` (`120k` iter), `SecureRandom` 256-bit MCP/bridge secrets, constant-time `MessageDigest.isEqual` bearer comparison, SHA-256 model/APK verification. | **Pending Hardware Verification:** Confirm StrongBox/TEE hardware-backed key storage behavior on physical Pixel; **Known D1 Gap:** Hosted `bridge/` D1 `messages.body` is plaintext until 24h expiry—requires client-to-client E2EE before hosting sensitive relays. |
| **MASVS-AUTH** | `BiometricAuthManager` + `ActionApprovalPolicy` payload-hash binding, 1-hour TTL `ScopedDelegationPolicy`, Cloudflare Access JWT RS256 JWKS verification + CSRF cookie + OAuth 2.1 PKCE on `bridge/auth-server`. | **Pending Live Testing:** Real `BiometricPrompt` UX & fallback validation on physical Pixel; live Cloudflare Access + OAuth 2.1 Inspector negative tests on deployed Workers. |
| **MASVS-NETWORK** | Zero mandatory egress; `EgressGuardPolicy` HTTPS-only + SSRF/private-IP blocking; `LocalMcpServerService` loopback-only (`127.0.0.1`) + Origin check + 64 KiB cap; `GitHubAppUpdates` redirect-host allowlist. | **Pending Hardening:** Add explicit Android `network_security_config.xml` (`cleartextTrafficPermitted="false"`, allowing loopback HTTP only if required for local MCP/LAN tools via explicit scoped config); verify OkHttp / `HttpURLConnection` redirect/DNS-rebinding defenses on physical network tests. |
| **MASVS-PLATFORM** | `ZalmoxisAccessibilityService` & `ZalmoxisNotificationListenerService` disabled by default (and omitted in planned `play` flavor); `FileManagementSkill` canonical path traversal guard; SAF document URIs instead of broad media permissions; OTP regex filter. | **Pending Play Split:** Separate `play` vs `direct` flavors so `ZalmoxisAccessibilityService` and `REQUEST_INSTALL_PACKAGES` are completely absent from Play manifests. |
| **MASVS-CODE** | Reproducible CI compilation (`android-build.yml`), CycloneDX 1.5 SBOM workflow (`sbom-security.yml`), `isDebuggable` false in release, `gguf_jni.cpp` bounds checks & `-Wl,-z,max-page-size=16384`, `zalmoxis_evidence_gate.py`. | **Open Code Hardening Gap:** `isMinifyEnabled = false` in [android/app/build.gradle.kts](../../android/app/build.gradle.kts#L48) (`release` buildType currently does **not** run R8 shrinking/obfuscation or upload native debug symbols / `mapping.txt`). Enable & test R8 + ProGuard rules prior to commercial Play launch. |
| **MASVS-RESILIENCE** | Persisted Emergency Panic Stop halting voice/inference/MCP, `SubAgentDivergenceMonitor` fail-closed boundary, `ModelLoadCircuitBreaker`, `onTrimMemory` unloading, `TufUpdateMetadataVerifier` anti-rollback. | **External Audit Boundary:** **No independent third-party penetration test, reverse-engineering/tamper test, or formal external OWASP MASVS L2 certification has been performed.** Do not claim third-party security certification in marketing or enterprise procurement. |

---

## 6. Hosted Bridge Security Boundary (`bridge/`)

As verified in [`bridge/auth-server/src/index.ts`](../../bridge/auth-server/src/index.ts) and [`bridge/mcp-server/src/index.ts`](../../bridge/mcp-server/src/index.ts):
- **Strong Controls Implemented:** Cloudflare Access `RS256` JWT validation against `<team>.cloudflareaccess.com/cdn-cgi/access/certs`, CSRF nonce cookie (`HttpOnly; Secure; SameSite=Strict`) + `Origin` check on `/authorize` POST, OAuth 2.1 `mcp:read` vs `mcp:write` scope enforcement, per-`owner_id` & per-`client_id` SQL isolation (`0003_client_isolation.sql`), IP pairing rate limit (`10` attempts / `15` min), 256-bit hashed device tokens (`SHA-256`), and daily scheduled message purge (`0 4 * * *`).
- **Residual Risk Requiring Remediation Before Paid Connect Launch:** Queued `messages.body` rows reside in Cloudflare D1 in **plaintext** until 24-hour expiration or `revoke_bridge`. Users are explicitly warned not to route private Knowledge through the hosted bridge until NectarLink AES-256-GCM end-to-end payload encryption is enforced between the MCP client and paired phone.

---

## 7. Automated Verification Evidence Index (`2026-12-09`)

Executable automated suites verifying internal controls in repository CI:
- **Android Security & Execution Unit Tests:** `PromptInjectionDefenseTest.kt`, `SecurityHardeningPhase6Test.kt`, `SecurityAuditRegressionTest.kt`, `TruthAndSecurityTest.kt`, `ScopedDelegationEngineTest.kt`, `ProactiveAndActionApprovalTest.kt`, `ExecutionEnginesTest.kt`, `DeviceAutomationTest.kt`, `LocalMcpInteropTest.kt`, `NativeRuntimeHardeningTest.kt`, `NativeGgufTest.kt`, `ComprehensiveIntegrationTest.kt`.
- **Python Firewall, Memory & OTA Tests:** `core/permissions/tests/test_permission_firewall.py`, `core/memory/tests/test_longmemeval_reliability.py`, `core/audit/tests/test_audit_ledger.py`, `ota/tests/test_ota_pipeline.py`, `tests/test_evidence_gate.py`.
- **Bridge & Companion Tests:** `bridge/mcp-server/tests/*.test.mjs` (`nectarlink`, `phone`, `sse_transport`, `tealkit`, `federated_and_deepseek`), `pwa/tests/*.test.mjs`, `clipper/tests/*.test.mjs`.
- **CI Gates:** `.github/workflows/android-build.yml`, `.github/workflows/bridge-check.yml`, `.github/workflows/sbom-security.yml`, `.github/workflows/roadmap-ledger-check.yml`.

**Pre-Production Gate:** Physical device qualification ([PHYSICAL-DEVICE-QUALIFICATION-PACKAGE.md](../qa/PHYSICAL-DEVICE-QUALIFICATION-PACKAGE.md)), Play flavor isolation + Generative AI Content Safety UI ([GOOGLE-PLAY-POLICY-COMPLIANCE.md](../compliance/GOOGLE-PLAY-POLICY-COMPLIANCE.md)), release R8 verification, and hosted bridge E2EE/smoke tests ([HOSTED-DEPLOYMENT-AND-SIGNING-RUNBOOK.md](../ops/HOSTED-DEPLOYMENT-AND-SIGNING-RUNBOOK.md)) must all pass before lifting `release_ready: false`.
