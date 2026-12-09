# Google Play Policy Compliance Matrix & Play vs. Direct Edition Architecture

**Document Date:** 2026-12-09  
**Scope:** Android application (`android/`), distribution flavors (`direct` vs. `play`), runtime permissions, native binaries, billing, generative AI safeguards, and cross-edition migration  
**Current Repository Status:** Single-flavor development build (`com.zalmoxis.app`); **not yet Play-ready** (see Section 2 gaps)

---

## 1. Executive Summary & Truthful Current Build Posture

As of **2026-12-09**, the Android module in [android/app/build.gradle.kts](../../android/app/build.gradle.kts) compiles a single application variant (`applicationId = "com.zalmoxis.app"`, `targetSdk = 36`, `minSdk = 26`, `ndkVersion = "28.2.13676358"`, `abiFilters += "arm64-v8a"`). Several foundational Google Play technical prerequisites—such as targeting Android 16 (API 36) and linking the native GGUF library with 16 KB ELF page alignment—are already implemented in source.

However, the current single-flavor build **cannot pass Google Play review** in its present state because it still declares `REQUEST_INSTALL_PACKAGES`, includes the GitHub APK self-updater ([`GitHubAppUpdates`](../../android/app/src/main/kotlin/com/zalmoxis/app/GitHubAppUpdates.kt)), declares [`ZalmoxisAccessibilityService`](../../android/app/src/main/kotlin/com/zalmoxis/app/service/ZalmoxisAccessibilityService.kt) in [AndroidManifest.xml](../../android/app/src/main/AndroidManifest.xml), lacks Google Play Billing Library 8+/9+ integration for paid unlocks, and lacks an in-app offensive-output reporting UI and prohibited-content filter under Google Play's Generative AI Content policy.

To preserve full power-user capabilities for sideloaded/direct distribution while meeting every Google Play policy requirement, Zalmoxis must split into two Gradle product flavors:
- **`direct` (`com.zalmoxis.app`)**: Direct / GitHub Releases / F-Droid-style distribution retaining signed GitHub APK updates and opt-in accessibility automation.
- **`play` (`com.zalmoxis.app.play`)**: Google Play Store distribution omitting restricted permissions/services and incorporating Play Billing (if monetized), Play In-App Updates, and Generative AI safety controls.

---

## 2. 2026–2027 Google Play Policy Compliance Matrix

| Policy / Technical Gate | Effective / Enforcement Date | Codebase State (`2026-12-09`) | Required Action for `play` Flavor |
| :--- | :--- | :--- | :--- |
| **Target API 36 (Android 16)** | Required **Aug 31, 2026** for all new apps & updates (Nov 1, 2026 extensions expired) | **IMPLEMENTED:** `targetSdk = 36`, `compileSdk = release(37)` (`minorApiLevel = 1`) in [android/app/build.gradle.kts](../../android/app/build.gradle.kts#L22-L31). | Maintain `targetSdk = 36+`; verify runtime behavior of predictive back, FGS restrictions, and photo/notification permissions on physical Android 16 hardware. |
| **16 KB Memory Page Size (ELF + ZIP Alignment)** | Mandatory for API 35+ apps with native `.so` code starting **Feb 1, 2027** (updates blocked if non-compliant) | **PARTIAL:** [CMakeLists.txt](../../android/app/src/main/cpp/CMakeLists.txt#L18) passes `-Wl,-z,max-page-size=16384` to `libzalmoxis_gguf.so` under NDK `28.2.13676358`. Transitive `.so` libraries inside `litertlm-android:0.18.1`, `tasks-audio:1.2.2`, `tasks-text:0.10.32`, `text-recognition:16.0.1`, and `genai-*` have not yet been inspected inside an assembled `.aab`. | Inspect every `.so` inside `app-play-release.aab` via `llvm-objdump -p` / `readelf -l` (verify `LOAD` segment `align 2**14` = 16384), verify `zipalign -c -P 16 4`, and boot-test on a 16 KB page-size Android 15/16 emulator or device. |
| **Google Play Billing Library 8+ / 9+** | Billing Library **7.x blocked Aug 31, 2026**; Billing Library 8+ required now; **9+ required Aug 31, 2027** | **NOT IMPLEMENTED (Free Pre-Release):** No billing dependency exists in [android/app/build.gradle.kts](../../android/app/build.gradle.kts). | If Pro (`EUR 19.99` hypothesis) or Connect (`EUR 4.99/mo` hypothesis) is sold inside the Play app, add `com.android.billingclient:billing-ktx:8.x` (or `9.x`) exclusively in `playImplementation` and verify server/local entitlement receipts without exposing alternative payment checkout flows inside Play-distributed builds outside permitted EEA pilot programs. |
| **AccessibilityService AI Agent Ban** | Announced Oct 30, 2025; enforced **Jan 28, 2026** (strict ban on autonomous AI agent screen reading/tapping) | **BLOCKING IN CURRENT SINGLE FLAVOR:** [AndroidManifest.xml](../../android/app/src/main/AndroidManifest.xml#L66-L78) declares `ZalmoxisAccessibilityService` with `BIND_ACCESSIBILITY_SERVICE` and `zalmoxis_accessibility_config.xml`, even though `android:enabled="false"`. | **MUST OMIT COMPLETELY** from the `play` flavor manifest and source set (`src/play/`), removing `ZalmoxisAccessibilityService`, `BIND_ACCESSIBILITY_SERVICE`, `AccessibilityAutomationPolicy` UI triggers, and `zalmoxis_accessibility_config.xml`. Do **not** rely on `android:enabled="false"`; Google Play rejects AABs containing prohibited `AccessibilityService` declarations. Retain only in `direct` (`com.zalmoxis.app`). |
| **`REQUEST_INSTALL_PACKAGES` & Self-Updater Ban** | Enforced continuously (restricted to browsers/file managers/enterprise EMM; Play prohibits downloading APKs outside Play) | **BLOCKING IN CURRENT SINGLE FLAVOR:** [AndroidManifest.xml](../../android/app/src/main/AndroidManifest.xml#L7) declares `REQUEST_INSTALL_PACKAGES`; lines 88–96 declare `${applicationId}.updates` `FileProvider`; [`GitHubAppUpdates`](../../android/app/src/main/kotlin/com/zalmoxis/app/GitHubAppUpdates.kt) & [`AppUpdateSettings`](../../android/app/src/main/kotlin/com/zalmoxis/app/AppUpdateSettings.kt) install downloaded APKs. | Strip `REQUEST_INSTALL_PACKAGES`, `FileProvider` (`.updates`), `update_file_paths.xml`, and `GitHubAppUpdates` installer code from `play` flavor (`tools:node="remove"` or flavor-specific source sets). Replace update UI in `play` flavor with Google Play In-App Updates (`app-update-ktx`) or Play Store listing link. |
| **Generative AI Content Policy** | Enforced continuously for AI chat/multimodal generation apps | **PARTIAL / MISSING UI:** [`PromptInjectionDefense`](../../android/app/src/main/kotlin/com/zalmoxis/app/security/PromptInjectionDefense.kt) scans untrusted inputs; [`AletheiaTruthCompiler`](../../android/app/src/main/kotlin/com/zalmoxis/app/security/AletheiaTruthCompiler.kt) scores grounding. **Missing:** proactive prohibited-content moderation filter (input/output) and **in-app offensive output report/flag UI**. | Before Play submission: (1) add a deterministic on-device input/output safety guard blocking prohibited categories (CSAM, self-harm, cyberattacks/CBRN, non-consensual intimate content, fraud facilitation) across both local LiteRT-LM/GGUF and BYOK responses; (2) add a visible **"Report / Flag output"** control directly on Chat and drafted outputs that works inside the app without forcing exit, storing/exporting sanitized safety feedback or letting the user submit a report with explicit consent. |
| **Notification Listener (`BIND_NOTIFICATION_LISTENER_SERVICE`)** | Play Sensitive Permissions & User Data policies | **DISABLED BY DEFAULT:** [`ZalmoxisNotificationListenerService`](../../android/app/src/main/kotlin/com/zalmoxis/app/service/ZalmoxisNotificationListenerService.kt) has `android:enabled="false"` in [AndroidManifest.xml](../../android/app/src/main/AndroidManifest.xml#L56-L65) and redacts OTP/2FA codes. | Either omit `ZalmoxisNotificationListenerService` from the initial `play` release (recommended until validated via Play Permissions Declaration) or limit `play` flavor to Android Share Sheet (`ACTION_SEND`) and local document capture while clearly documenting optional Notification Access in Play Console. |
| **Foreground Services (FGS)** | Required for Android 14+ (`targetSdk 34+`) + Play Console FGS Declarations | **DECLARED IN MANIFEST:** `microphone`, `specialUse`, `dataSync`, plus `RUN_USER_INITIATED_JOBS`. | Submit exact Play Console FGS Declarations and screen-recording demos for each declared FGS type (see Section 3). |
| **Data Safety & Privacy Policy URL** | Required for all Play apps | **NOT YET HOSTED:** Policy documented in [PRIVACY-POLICY-AND-DATA-SAFETY.md](./PRIVACY-POLICY-AND-DATA-SAFETY.md); no public HTTPS URL is published yet. | Publish the privacy policy at a stable public HTTPS URL (`200 OK`, non-editable PDF/HTML, matching app name and developer contact) and complete the Play Console Data Safety form accurately. |
| **EU/EEA DSA Trader Declaration & Developer Verification** | Developer verification active; EEA/UK Trader status mandatory by **Feb 1, 2027** | **EXTERNAL PREREQUISITE:** Requires owner Play Console identity + business registration verification before commercial monetization. | Complete Play Console identity verification; declare **Non-trader** only while zero paid monetization/commercial activity exists, and update to **Trader** (with SIREN/business address/phone/email) before enabling Pro/Connect paid billing in EEA/UK. |
| **Personal Account Closed Testing** | Active for personal Play Console accounts created after Nov 13, 2023 | **EXTERNAL PREREQUISITE:** Not yet started. | Complete **12 opted-in testers continuously for 14 days** on the `play` Closed Testing track before applying for Production access (unless publishing under a verified Organization account). |

---

## 3. Foreground Service (`FGS`) Policy Justifications

Every `<service>` and foreground permission declared in [AndroidManifest.xml](../../android/app/src/main/AndroidManifest.xml) maps to an explicit user-triggered workflow:

| Service / Component | Manifest FGS Type | Source File | User Trigger & Visible Notification | Play Console Justification & Review Risk |
| :--- | :--- | :--- | :--- | :--- |
| `LiveVoiceService` | `microphone` (`FOREGROUND_SERVICE_MICROPHONE`) | [`LiveVoiceService.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/LiveVoiceService.kt) | Started **only** when the user taps the Voice microphone control or Quick Settings Voice tile ([`ZalmoxisVoiceTileService`](../../android/app/src/main/kotlin/com/zalmoxis/app/service/ZalmoxisVoiceTileService.kt)); displays ongoing notification (`"Zalmoxis voice conversation"`) with a `"Stop"` action; `START_NOT_STICKY` and stops immediately when the session ends or activity closes. | **Allowed use case** (active user-initiated voice capture/assistant turn). Include a short screen-recorded demo video showing the user tapping Voice, granting `RECORD_AUDIO` just-in-time, the status bar mic indicator, and tapping Stop. |
| `LocalMcpServerService` | `specialUse` (`FOREGROUND_SERVICE_SPECIAL_USE`) | [`LocalMcpServerService.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/LocalMcpServerService.kt) | Started **only** when the user explicitly taps **Start local server** in `Workspace -> Agent Bridge`. Binds strictly to `127.0.0.1:8765` (never LAN/WAN), requires a 256-bit bearer token, and displays an ongoing notification (`"Listening only on 127.0.0.1"`). Declares `PROPERTY_SPECIAL_USE_FGS_SUBTYPE = "User-controlled on-device local MCP agent server"`. | **High review scrutiny:** Google Play requires explaining why no standard FGS type (`connectedDevice`, `dataSync`, `mediaPlayback`) applies. Document that local loopback (`127.0.0.1`) MCP IPC allows user-approved local tools/browser clipper extensions to reach the phone's approval inbox while another local client app is in the foreground. **Alternative mitigation:** If Play reviewers reject `specialUse` on first submission, move `LocalMcpServerService` to `direct`-only or run it strictly bound to an active foreground session / `connectedDevice` where applicable. |
| `androidx.work.impl.foreground.SystemForegroundService` (used by `ModelDownloadWorker`) | `dataSync` (`FOREGROUND_SERVICE_DATA_SYNC`) | [`ModelDownloadWorker.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/ModelDownloadWorker.kt) | Fallback transfer path for Android 8–13 (API 26–33) and background retries when downloading 1.6 GB–2.6 GB open-weight `.litertlm` catalog files initiated explicitly by the user on the `Models` screen; shows progress bar and `"Cancel"` action. | **Policy rule:** Play restricts `dataSync` where `User-Initiated Data Transfer` (`JobScheduler`) or `WorkManager` non-FGS constraints suffice. On Android 14+ (API 34+), Zalmoxis already uses [`ModelDownloadJobService`](../../android/app/src/main/kotlin/com/zalmoxis/app/ModelDownloadJobService.kt) (`RUN_USER_INITIATED_JOBS`). Declare `dataSync` strictly for legacy API 26–33 multi-gigabyte model downloads with explicit user initiation & cancellation, and evaluate migrating API 26–33 to standard constrained `WorkManager` if Play rejects `dataSync`. |
| `ModelDownloadJobService` | `BIND_JOB_SERVICE` + `RUN_USER_INITIATED_JOBS` | [`ModelDownloadJobService.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/ModelDownloadJobService.kt) | Android 14+ native User-Initiated Data Transfer (UIDT) for downloading pinned Hugging Face models (`qwen2.5-1.5b-instruct`, `gemma-4-e2b-it`) with explicit notification progress and cancellation. | Standard recommended Android 14+ replacement for `dataSync` FGS; compliant with Play policy. |

---

## 4. Play vs. Direct Edition Feature Matrix

To keep both channels unambiguous and maintainable from shared Kotlin core modules (`src/main/`) plus flavor-specific source sets (`src/direct/` and `src/play/`), the target split is:

| Capability | `direct` Flavor (`com.zalmoxis.app`) | `play` Flavor (`com.zalmoxis.app.play`) |
| :--- | :--- | :--- |
| **Application ID** | `com.zalmoxis.app` | `com.zalmoxis.app.play` |
| **Distribution & Signing** | GitHub Releases (`zalmoxis-update.apk`) signed with immutable owner Direct Key (`ZALMOXIS_SIGNING_*`) | Google Play App Bundle (`.aab`) via Google Play App Signing (Owner Upload Key -> Google App Signing Key) |
| **App Update Mechanism** | [`GitHubAppUpdates`](../../android/app/src/main/kotlin/com/zalmoxis/app/GitHubAppUpdates.kt) + `REQUEST_INSTALL_PACKAGES` + `FileProvider` (`.updates`) | Google Play In-App Updates (`playImplementation`); **zero** `REQUEST_INSTALL_PACKAGES` or APK sideloading |
| **`ZalmoxisAccessibilityService`** | Present in `src/direct/`, **disabled by default** (`android:enabled="false"`), password-redacted, gated by `ActionPreviewDialog` | **Completely omitted** from `src/play/` manifest and code |
| **`ZalmoxisNotificationListenerService`** | Present in `src/direct/`, **disabled by default** (`android:enabled="false"`), OTP-filtered | **Omitted initially** (or added only after dedicated Play Sensitive Permissions approval) |
| **On-Device AI (LiteRT-LM & GGUF), Memory, Today, Documents, Voice** | Included (identical core) | Included (identical core) |
| **Generative AI Content Safety Guard & In-App Offensive Output Report** | Recommended (consistent safety baseline) | **Mandatory** before Play submission |
| **Billing / Licensing** | Free core; optional future license-key / self-hosted parity if commercialized outside Play | Free core; any paid Pro / Connect tier **must** use Google Play Billing Library 8+/9+ |
| **Local Loopback MCP (`127.0.0.1`)** | Included (`LocalMcpServerService`) | Included if `specialUse` FGS declaration passes Play review; otherwise `direct`-only or foreground-scoped |
| **Portable `.zalmoxis` Backup & JSON Export** | Included (interoperable schema with `play` flavor) | Included (interoperable schema with `direct` flavor) |

---

## 5. Cross-Edition Portable Encrypted Migration Strategy (`com.zalmoxis.app` ↔ `com.zalmoxis.app.play`)

Because `com.zalmoxis.app` (Direct) and `com.zalmoxis.app.play` (Play) use distinct `applicationId`s and distinct signing certificates, Android OS sandboxing isolates their `context.filesDir`, SQLite databases (`zalmoxis_memory_v2.db`), `SharedPreferences`, and `AndroidKeyStore` entries (`LocalSecretsVault`). Side-by-side installation is possible, and direct in-place package upgrade across editions is impossible.

### 5.1 Migration Artifact Format & Cryptographic Specification

Zalmoxis already implements two complementary portability primitives in source:
1. **Portable Data Schema (`zalmoxis-portable-export-v1`)** in [`MemoryFactsPanel.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/MemoryFactsPanel.kt#L147-L185) and [`LocalMemoryCore.importPortableMemoryJson`](../../android/app/src/main/kotlin/com/zalmoxis/app/LocalMemoryCore.kt), exporting `facts`, `commitments`, and `deletion_certificates_count`.
2. **Encrypted `.zalmoxis` Envelope ([`EncryptedVaultBackup`](../../android/app/src/main/kotlin/com/zalmoxis/app/expansion/SecurityUxReleaseExpansion.kt#L24-L56))**:
   - Key Derivation: `PBKDF2WithHmacSHA256`, **120,000 iterations**, **256-bit AES key**, random **16-byte salt** (`SecureRandom`).
   - Authenticated Cipher: `AES/GCM/NoPadding`, random **12-byte IV**, **128-bit GCM authentication tag**.
   - Binary Layout: `[16B salt || 12B IV || AES-256-GCM ciphertext]`.

### 5.2 Required Implementation Completion Before Migration Launch

Currently, [`TaskDashboardScreen.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/ui/TaskDashboardScreen.kt#L906-L908) passes a compact metadata string (`"ZALMOXIS_VAULT_EXPORT|audit_entries=...|alerts=..."`) into `EncryptedVaultBackup.encryptArchive`, while full fact/commitment JSON is exported unencrypted via `MemoryFactsPanel.kt` (`zalmoxis-memory-export-latest.json`). Before shipping the `play` flavor alongside `direct`, the migration exporter/importer must unify both into a **full-payload `.zalmoxis` encrypted bundle**:
- **Payload inside `.zalmoxis` ciphertext:** UTF-8 JSON containing `format = "zalmoxis-portable-vault-v2"`, `source_edition` (`"direct"` or `"play"`), `instruction_constraints`, `memory_nodes` (active + historical supersession pointers), `memory_edges`, `commitments`, `wiki_concepts`, `audit_ledger` head + entries, `deletion_certificates` (`DEL-CERT-*`), and `payload_sha256`.
- **Intentional Exclusion (Security Invariant):** Hardware-bound `AndroidKeyStore` secrets (`LocalSecretsVault` BYOK API keys, hosted bridge device tokens, and local MCP bearer tokens) are **never exported** inside `.zalmoxis` files. Users re-pair bridges or re-enter BYOK API keys in the destination edition.
- **Model Weights Handling:** Multi-gigabyte `.litertlm` / `.gguf` files are not duplicated inside the `.zalmoxis` archive; users either re-download pinned catalog models (`ModelCatalog`) or re-import local `.gguf`/`.litertlm` files via Android's Storage Access Framework (`LocalModelCatalog`), preserving their SHA-256 receipts.

### 5.3 Step-by-Step User Migration Flow

1. **Export from Source Edition (`com.zalmoxis.app` or `com.zalmoxis.app.play`):**
   - Open `Workspace -> Dashboard` (or `Knowledge -> Export`).
   - Enter a user-chosen migration passphrase (minimum 12 characters recommended; enforced >= 8 chars in current UI).
   - Export `<filename>.zalmoxis` via Android `ACTION_CREATE_DOCUMENT` (SAF) to user-accessible `Downloads/` or external storage so it survives uninstalling the source app.
   - Record/verify the displayed SHA-256 digest of the exported archive.
2. **Install & Import into Destination Edition:**
   - Install the target edition (`com.zalmoxis.app.play` from Play or `com.zalmoxis.app` Direct APK) side-by-side—do **not** uninstall the source edition until verification succeeds.
   - Open `Knowledge -> Import` (or Migration Restore), pick the `.zalmoxis` file via `ACTION_OPEN_DOCUMENT`, and supply the passphrase.
   - Destination decrypts via `EncryptedVaultBackup.decryptArchive`, validates `payload_sha256` and `zalmoxis-portable-vault-v2` schema, writes records inside a SQLite transaction, recomputes 64-dim `float32` vector embeddings and `memory_fts` entries, and appends a `PORTABLE_MIGRATION_IMPORT` entry to `memory_audit_ledger`.
3. **Post-Migration Verification & Source Cleanup:**
   - Confirm matching counts of active facts, strict instruction rules, open Today commitments, and `deletion_certificates`.
   - Re-enter any optional BYOK cloud API key or re-pair the hosted MCP bridge in the destination edition.
   - Verify the `.zalmoxis` file is either securely archived offline or deleted, then uninstall the old source edition if no longer needed.
