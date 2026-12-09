# Google Play Store Listing (EN / FR), Asset Plan & Release Operations

**Document Date:** 2026-12-09  
**Target Flavor:** `play` (`com.zalmoxis.app.play`) — strictly aligned with capabilities qualified in the Play edition (excludes `ZalmoxisAccessibilityService`, `REQUEST_INSTALL_PACKAGES`, and GitHub self-updater)  
**Pre-Submission Gate:** Store copy below may be published **only after** physical Pixel qualification ([PHYSICAL-DEVICE-QUALIFICATION-PACKAGE.md](../qa/PHYSICAL-DEVICE-QUALIFICATION-PACKAGE.md)) and Play policy prerequisites ([GOOGLE-PLAY-POLICY-COMPLIANCE.md](../compliance/GOOGLE-PLAY-POLICY-COMPLIANCE.md)) pass.

---

## 1. English (`en-US`) Play Store Listing

### 1.1 Title (`<= 30` characters — exact: `26` characters)
```text
Zalmoxis: Private Local AI
```

### 1.2 Short Description (`<= 80` characters — exact: `77` characters)
```text
Local-first AI assistant with private memory, commitments, and offline voice.
```

### 1.3 Full Description (`1,602` characters — within `4,000` char limit; zero hype)
```text
Zalmoxis is a local-first AI personal assistant for Android that keeps your memory, documents, and daily commitments on your device by default.

Immediate utility from first launch:
• Today & Commitments: Capture tasks, deadlines, and follow-ups from chat, voice notes, or Android's Share menu. Review why each item surfaced with source provenance, snooze, edit, or mark done.
• Private Local Memory: Store confirmed facts and rules in an app-private SQLite + full-text + vector index. View sources, resolve conflicting notes, export portable JSON, or hard-delete entries with SHA-256 deletion certificates.
• Local Document & Meeting Indexing: Import PDF, DOCX, TXT, Markdown, emails, and VTT/SRT transcripts locally to extract obligations and search across your personal notes.
• On-Device AI Models (Optional Download): Download verified open models (Qwen 2.5 1.5B or Gemma 4 E2B) or load compatible .litertlm / .gguf files to run private chat and summarization offline. Core Today, commitment capture, memory search, and instant calculator/date tools work offline even before downloading a model.
• Offline Voice & Approvals: Speak and listen using on-device Android speech recognition and optional Kokoro/Android offline voices. Every external draft or consequential action requires your explicit preview and approval.
• Optional Cloud & MCP Bridge: Disabled by default. Connect your own API key (protected by Android Keystore) or a compatible remote MCP bridge only if you choose to enable it.

Device Requirements:
• Android 8.0+ (Android 12+ recommended for on-device speech recognition), 64-bit ARM (arm64-v8a).
• 6 GB RAM minimum (8+ GB RAM recommended for larger multimodal models); 3–5 GB free storage for optional model downloads.
```

---

## 2. French (`fr-FR`) Play Store Listing

### 2.1 Title (`<= 30` characters — exact: `27` characters)
```text
Zalmoxis : IA privée locale
```

### 2.2 Short Description (`<= 80` characters — exact: `68` characters)
```text
Assistant IA local : mémoire privée, engagements et voix hors ligne.
```

### 2.3 Full Description (`1,774` characters — within `4,000` char limit; zero hype)
```text
Zalmoxis est un assistant personnel IA conçu pour fonctionner localement sur Android : votre mémoire, vos documents et vos engagements restent par défaut sur votre téléphone.

Utile dès le premier lancement :
• Vue Today & Engagements : Enregistrez tâches, échéances et suivis depuis le chat, la voix ou le menu Partager d'Android. Vérifiez la source de chaque élément, reportez, modifiez ou terminez en un geste.
• Mémoire locale privée : Stockez vos faits confirmés et règles strictes dans une base SQLite privée (recherche plein texte et vectorielle). Consultez l'origine de chaque fait, arbitrez les conflits, exportez en JSON portable ou supprimez définitivement avec certificat SHA-256.
• Indexation locale de documents : Importez localement des fichiers PDF, DOCX, TXT, Markdown, e-mails et transcriptions VTT/SRT pour retrouver vos notes et obligations hors connexion.
• Modèles IA sur l'appareil (téléchargement optionnel) : Téléchargez des modèles ouverts vérifiés (Qwen 2.5 1.5B ou Gemma 4 E2B) ou importez vos fichiers .litertlm / .gguf compatibles. La vue Today, la mémoire et les outils instantanés fonctionnent hors ligne même sans modèle téléchargé.
• Voix hors ligne et validation explicite : Dictez et écoutez via la reconnaissance vocale sur l'appareil et les voix hors ligne Android ou Kokoro. Toute action externe (brouillon d'e-mail, rappel) nécessite votre confirmation explicite.
• Pont Cloud / MCP optionnel : Désactivé par défaut. Configurez votre propre clé API (chiffrée dans Android Keystore) ou un pont MCP compatible uniquement si vous le souhaitez.

Configuration requise :
• Android 8.0+ (Android 12+ recommandé pour la dictée locale), processeur ARM 64 bits (arm64-v8a).
• 6 Go de RAM minimum (8 Go+ recommandés pour les modèles multimodaux) et 3 à 5 Go d'espace libre pour les modèles optionnels.
```

---

## 3. Compatibility & Hardware Guidance Matrix

| Requirement | Minimum | Recommended | Enforced By |
| :--- | :--- | :--- | :--- |
| **CPU Architecture** | `arm64-v8a` (64-bit ARM) | Flagship / Mid-range ARM64 SoC (Pixel / Snapdragon 7+/8 series) | `ndk { abiFilters += "arm64-v8a" }` in [build.gradle.kts](../../android/app/build.gradle.kts#L30) |
| **Android OS** | Android 8.0 (API 26) | Android 14–16 (API 34–36) for UIDT downloads, language detection, & `AppFunctions` ecosystem | `minSdk = 26`, `targetSdk = 36` |
| **RAM** | **6 GB** (`qwen2.5-1.5b-instruct` ~1.60 GB) | **8+ GB** (`gemma-4-e2b-it` ~2.59 GB multimodal) | `DeviceQualificationPolicy` + `AdaptiveModelLoadPolicy` (blocks heavy LLM below 6 GB while keeping Today/Memory/Instant Skills active) |
| **Free Internal Storage** | 250 MB (app + local tools only) | **4–6 GB free** (if downloading Qwen/Gemma + Kokoro ~295 MB voice pack) | `ModelTransferEngine` & `KokoroPack` pre-download free-space checks |
| **Play Store Exclusion Rules** | Set Device Catalog exclusions / warning copy clearly | Explicitly note in Store Description that devices under 6 GB RAM support Today, Memory, and Instant Skills without heavy local LLMs | Play Console Device Catalog & `DeviceQualificationPolicy` |

---

## 4. Storefront FAQs (EN & FR)

### English FAQ
1. **Why doesn't Zalmoxis include the AI model inside the initial Play download?**  
   Open language models are 1.6 GB to 2.6 GB each. Keeping them as optional SHA-256-verified downloads lets you install a compact app first, pick only the model your phone's RAM supports, or use Today, commitments, and local memory without downloading a multi-gigabyte file.
2. **Does Zalmoxis work in Airplane Mode?**  
   Yes. Once a local model (and optional offline speech pack) is installed, Chat, Voice, Memory, Today, Document Indexing, and Instant Skills operate completely offline. Web Research and optional BYOK/Bridge integrations pause cleanly when offline.
3. **Can Zalmoxis train on my private notes or send them to your servers?**  
   No. Zalmoxis sends zero analytics or advertising data, disables Android cloud backup (`allowBackup=false`), and does not require an account. Data only leaves your phone if you explicitly initiate a model download, web research query, BYOK API call, or paired MCP bridge message.
4. **How do I permanently delete data?**  
   Delete individual facts or commitments in-app to generate a local SHA-256 deletion certificate, clear API keys in Workspace, or use Android *Clear Storage* / uninstall.

### French FAQ (`Foire aux questions`)
1. **Pourquoi les modèles IA ne sont-ils pas inclus directement dans le téléchargement Play Store ?**  
   Chaque modèle ouvert pèse entre 1,6 Go et 2,6 Go. Les proposer en téléchargement optionnel vérifié par SHA-256 évite un téléchargement initial massif et vous permet d'utiliser Today, la mémoire locale et les outils hors ligne immédiatement.
2. **Zalmoxis fonctionne-t-il en mode Avion ?**  
   Oui. Une fois le modèle local (et les packs vocaux hors ligne) installé, le chat, la voix, la mémoire, Today, l'indexation de documents et les outils instantanés fonctionnent sans connexion. Les fonctions réseau (recherche web, pont MCP, cloud BYOK) restent désactivées hors ligne.
3. **Mes données personnelles quittent-elles mon téléphone ?**  
   Par défaut, non. Zalmoxis n'intègre aucune télémétrie ni publicité, désactive la sauvegarde cloud Android (`allowBackup=false`) et n'exige aucun compte. Vos données ne sortent que lorsque vous déclenchez explicitement une fonction réseau (recherche, clé API personnelle, pont MCP).
4. **Comment effacer mes données de manière définitive ?**  
   Supprimez un fait ou engagement dans l'application (avec certificat d'effacement SHA-256), effacez vos clés API dans Workspace, ou effacez les données de l'application dans les paramètres Android.

---

## 5. Real Screenshot, Feature Graphic & Demo Video Capture Plan

**Zero Mockup Policy:** Do **not** upload [docs/assets/zalmoxis-v2-mockup.svg](../assets/zalmoxis-v2-mockup.svg) or hand-drawn mockups to Google Play. All Play Store screenshots **must** be captured on a physical Android device (e.g., Pixel) running the signed `play` flavor build (`com.zalmoxis.app.play`) with realistic non-sensitive demo data.

### 5.1 Screenshot Capture Checklist (8 Phone Shots, 1080×2400 or Device Native 9:16 PNG)

| Shot # | Screen / Flow to Capture | Exact UI State Required (Clean, Zero Secrets/PII) |
| :---: | :--- | :--- |
| **1** | **Today Brief** (`TodayScreen`) | Populated with 3 realistic non-PII commitments (e.g., *"Send Q4 draft to Marc"*, *"Renew domain"*, *"Call accountant"*), showing source badge, due label, and Focus time block |
| **2** | **Local Chat + Grounding** (`MainActivity` Chat) | Loaded `Qwen 2.5 1.5B` answering a question grounded in a local note, displaying latency/Aletheia grounded badge + in-app **Report output** control |
| **3** | **Confirmed Memory & Provenance** (`MemoryFactsPanel`) | Active strict rule + confirmed fact showing *"Why Zalmoxis believes this"* provenance + Export/Delete buttons |
| **4** | **Action Approval Preview** (`ActionPreviewDialog`) | Previewing a local `CREATE_EMAIL_DRAFT` action with exact recipient/subject/SHA-256 payload confirmation before opening email client |
| **5** | **Voice Turn & Offline Voice** (`Voice` overlay/tab) | Active mic / Kokoro voice selector showing Stop button and zero-cloud offline state |
| **6** | **Knowledge & Document Import** (`KnowledgeWorkspace`) | Imported sample Markdown/PDF document + extracted commitment prompt + Knowledge Pages concept link |
| **7** | **Models & Device Qualification** (`Models` tab) | RAM/thermal qualification card (`8+ GB RAM · Nominal`) alongside Qwen 2.5 1.5B (`COMPATIBLE`) and Gemma 4 E2B progress/verified SHA-256 state |
| **8** | **Privacy Scorecard & Controls** (`TaskDashboardScreen`) | `Privacy & Runtime Scorecard (100%)`, Emergency Kill Switch, `ASSIST` default autonomy tier, and Audit Log / Deletion Certificate card |

*(Optional if supporting tablets: capture at least 4 equivalent 16:9 / landscape captures on a 7"–10" tablet or emulator matching Android Large Screen guidelines, and ensure no bearer tokens appear in any screenshot!)*

### 5.2 Store Graphics & Video Checklist
- **App Icon:** `512 × 512` px 32-bit PNG (no alpha transparency outside adaptive boundary; matches Android adaptive launcher icon).
- **Feature Graphic:** `1024 × 500` px PNG/JPG (under 15 MB) using the dark charcoal (`#0C110E`) + lime (`#C2FA59`) brand palette, readable title `"Zalmoxis — Private Local AI"`, and zero unverified claims (`"100% bug-free"`, `"#1"`, etc. forbidden by Play metadata policy).
- **Store Promo Video (Optional) & Play Review FGS Demo Video (Mandatory for Review):**
  - Record an unlisted `< 90s` YouTube video showing **live on-device execution** for Play Console reviewers: (1) first launch without sign-in; (2) tapping Voice to grant `RECORD_AUDIO` and trigger `LiveVoiceService` (`microphone` FGS notification + Stop button); (3) starting `ModelDownloadJobService` (`Models` download progress); (4) local MCP server start/stop (`specialUse` FGS notification, if included in Play flavor); and (5) flagging/reporting an AI output inside Chat.

---

## 6. Closed Testing, Staged Rollout, Monitoring & Support Runbook

### 6.1 Personal Account Closed Testing Runbook (12 Testers × 14 Continuous Days)
Applies to personal Google Play Console accounts created after November 13, 2023 (exempt only if publishing under a verified D-U-N-S Organization account):
1. **Build Upload:** Upload signed `app-play-release.aab` to **Closed testing** track (not Internal testing, which does **not** count toward the 14-day clock).
2. **Tester Recruitment:** Enroll at least **15–20 opted-in testers** (buffer above the 12-tester minimum so opt-outs never reset the 14-day requirement) across diverse Android 12–16 devices (`6 GB`, `8 GB`, `12 GB+` RAM).
3. **Continuous Opt-In Window:** Verify every tester accepts the opt-in link, installs from Play, and exercises core flows (Today, Document Import, Model Download, Voice, Export/Delete) across **14 continuous calendar days**.
4. **Feedback & Production Access Application:** Collect written tester bug reports (using the in-app zero-PII diagnostic JSON export if helpful), fix critical crashes/ANRs, push an updated closed-test `.aab` if needed, and answer Play Console's production-access questionnaire truthfully (testing process, tester feedback gathered, changes made).

### 6.2 Staged Rollout & Vitals Gate (`5% -> 20% -> 50% -> 100%`)

| Stage | Rollout Share | Minimum Hold Duration | Gate Metrics to Advance (Play Console Android Vitals) | Automatic Halt Trigger |
| :---: | :---: | :--- | :--- | :--- |
| **Stage 1** | **5%** | 48 hours | User-perceived crash rate `< 0.50%` (well below Play bad-behavior threshold `1.09%`); ANR rate `< 0.25%` (bad-behavior threshold `0.47%`); zero OOM reports on 6–8 GB devices | Any native `SIGSEGV`/`SIGABRT` in `libzalmoxis_gguf.so` or `LiteRT-LM`, or crash rate `>= 1.0%` |
| **Stage 2** | **20%** | 72 hours | Crash rate `< 0.60%`, ANR `< 0.30%`, zero data-loss or migration bugs, zero Play policy warnings | Any database migration failure (`onUpgrade`) or unapproved egress report |
| **Stage 3** | **50%** | 72 hours | Stable Play Vitals across Android 12/14/15/16 devices and positive/neutral support queue | Any regression in background worker battery drain or FGS foreground-crash rate |
| **Stage 4** | **100%** | Ongoing | Continuous monitoring in Play Console Vitals + Pre-launch Report on every subsequent release | Immediate **Halt Rollout** in Play Console + hotfix release |

### 6.3 Crash/ANR Triage, User Support & Refund Procedure
- **Crash/ANR Triage:** Because Zalmoxis collects zero remote analytics, triage relies on Play Console anonymized Android Vitals stack traces (requires uploading `mapping.txt` / native debug symbols `.so` zip inside the `.aab` so Play Console de-obfuscates Kotlin & C++ `libzalmoxis_gguf.so` stack frames!) plus user-submitted zero-PII diagnostic JSON (`BetaFeedbackExporter`).
- **Support Workflow:** Monitor the Play Console public support email daily (target `< 48h` business-day first response). Ask users reporting model or memory failures to attach their zero-PII diagnostic report (`Workspace -> Dashboard -> Generate Beta Diagnostic Report`).
- **Refund & EU Withdrawal Procedure (If Paid Pro/Connect Enabled):**
  - Within Play Console **Order Management**, honor EEA statutory **14-day** withdrawal/refund requests and verify Google Play Order IDs (`GPA.xxxx-xxxx-xxxx-xxxxx`).
  - Grant immediate goodwill refunds if a user's 6 GB device cannot run a target catalog model satisfactorily or experiences hardware incompatibility.
  - Revoke Play Billing entitlement cleanly upon refund/chargeback via Play Billing acknowledgement/purchase-state verification (`PurchaseState.PENDING` / revoked checks).
