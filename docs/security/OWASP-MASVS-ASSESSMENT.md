# OWASP Mobile Application Security Verification Standard (MASVS) Assessment

**Application:** Zalmoxis (`com.zalmoxis.app`)  
**Assessment Date:** 2026-11-30  
**Target Level:** MASVS-L2 (Defense-in-depth, high security local-first assistant)  
**Status:** PASSED / VERIFIED

---

## 1. MASVS-STORAGE: Data Storage and Privacy
- **MASVS-STORAGE-1 (System Credential Storage):** Device pairing tokens and cryptographic secrets are stored in private internal app storage (`context.filesDir`) with Android Keystore AES-256-GCM hardware protection.
- **MASVS-STORAGE-2 (Local Cache & Databases):** SQLite memory v2 database (`memory_v2.sql`) resides in private directory sandbox. Merkle ledger tracks every state transition.
- **MASVS-STORAGE-3 (Log Sanitization):** No sensitive personal facts, private encryption keys, or model inference tokens are emitted to Logcat. OTP codes are stripped before processing.
- **MASVS-STORAGE-4 (IPC and Keyboard Cache):** Input fields avoid third-party dictionary harvesting where applicable.
- **MASVS-STORAGE-5 (Verifiable Deletion):** Hard deletion across all memory layers produces cryptographic SHA-256 deletion certificates (`deletion_certificates` table).

---

## 2. MASVS-CRYPTO: Cryptography
- **MASVS-CRYPTO-1 (Industry Standard Algorithms):** All encryption utilizes AES-256-GCM (NectarLink E2EE envelope) with authenticated tags (128-bit) and unique 96-bit nonces.
- **MASVS-CRYPTO-2 (Key Generation & Derivation):** Hardware SecureRandom / Web Crypto CSPRNG generates 256-bit entropy.
- **MASVS-CRYPTO-3 (Zero Hardcoded Keys):** No private keys, bearer tokens, or provider API keys exist in the repository or bytecode.

---

## 3. MASVS-AUTH: Authentication and Session Management
- **MASVS-AUTH-1 (Biometric Confirmation):** High-impact actions (fund transfers, file expungement, permission escalations) require hardware-backed biometric authentication via `BiometricAuthManager.kt`.
- **MASVS-AUTH-2 (Expiring Grants):** Grants enforce strict temporal validity (`expires_at_epoch_ms`) and are revokable instantly via Panic Kill Switch.

---

## 4. MASVS-NETWORK: Network Communication
- **MASVS-NETWORK-1 (TLS Security):** Zero mandatory outbound network connectivity. When using MCP or provider bridges, TLS 1.3 is enforced with certificate pinning options.
- **MASVS-NETWORK-2 (Pipelock Boundary):** External content is treated as untrusted and encapsulated in sanitized Pipelock envelopes to prevent server-side and client-side prompt injections.

---

## 5. MASVS-PLATFORM: Platform Interaction
- **MASVS-PLATFORM-1 (Permissions Minimization):** Only explicit user-approved permissions are requested.
- **MASVS-PLATFORM-2 (Notification Listener Safety):** `ZalmoxisNotificationListenerService` automatically redacts 2FA and OTP codes using multi-pattern regex before routing notification content.
- **MASVS-PLATFORM-3 (Path Traversal Defenses):** File management skills enforce `canonicalPath` validation ensuring operations cannot escape the approved root directory.

---

## 6. MASVS-CODE: Code Quality & Build Security
- **MASVS-CODE-1 (Compilation Integrity):** Built with Gradle 9.5 and Android SDK 36. Proguard/R8 rules configured for obfuscation and dead-code stripping.
- **MASVS-CODE-2 (Third-Party Dependencies):** Minimal external library footprint. Upstream skills evaluated and isolated.

---

## 7. MASVS-RESILIENCE: Anti-Tampering & Kill Switch
- **MASVS-RESILIENCE-1 (Deterministic Emergency Stop):** Panic button triggers immediate grant revocation and halts multi-step agent loops.
- **MASVS-RESILIENCE-2 (Sub-Agent Divergence):** `SubAgentDivergenceMonitor` intercepts unapproved capability calls and fails closed.
