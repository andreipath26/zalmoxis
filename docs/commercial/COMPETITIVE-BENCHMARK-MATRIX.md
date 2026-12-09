# Competitive Benchmark Matrix & Epistemic Boundary Analysis

**Document Date:** 2026-12-09  
**Subject:** Zalmoxis vs. ReadyWhen, Layla, PocketPal AI, Google AI Edge Gallery, ChatGPT, Gemini, Tasker, and MacroDroid  
**Epistemic Rule:** Zero numerical handset benchmarks or superiority claims are asserted where physical device runs or side-by-side live tests have not yet been executed.

---

## 1. Epistemic Classification Standard

Every capability statement in this matrix falls into exactly one of four categories:

1. **Observed / Code-Verified (Zalmoxis):** Directly inspected in Zalmoxis repository source and validated by automated JVM, Python, or Node unit/integration tests as of **2026-12-09**.
2. **Vendor-Claimed (Competitors):** Derived from public vendor websites, Terms of Use, documentation, or Google Play / App Store listings as of late 2026. Not independently benchmarked by Zalmoxis.
3. **Requires Physical Handset Measurement:** Metrics that depend on real Android device silicon, thermal throttling, OS background scheduling, acoustic hardware, or human usability observation (no physical Pixel measurements exist in the repo yet).
4. **Known Gaps (Zalmoxis):** Capabilities where competitors hold verified product maturity or where Zalmoxis has incomplete external integration, platform restrictions, or unbuilt SaaS connectors.

---

## 2. Competitor Profiles (Vendor-Claimed Summaries)

| Product | Primary Category | Distribution & Pricing Model (Vendor-Claimed) | Core Architectural Posture (Vendor-Claimed) |
| :--- | :--- | :--- | :--- |
| **ReadyWhen** (`readywhen.ai`) | Cloud executive/commitment PA | Web, iOS, email, Slack; beta free tier (`readywhen.ai`), custom Enterprise; separate `readywhen.com` Pro plans ($5/mo, $50/yr, $500 lifetime) | Cloud-hosted working memory across 100+ SaaS connectors (mail, calendar, Slack, transcripts), promise extraction, daily briefs, draft/notify/send modes |
| **Layla** (`com.layla`) | Local mobile LLM companion | Paid app (~$19.99 one-time on Google Play & App Store + IAP tiers) | On-device GGUF (`llama.cpp`) inference with personas/roleplay + optional opt-in Layla Cloud mode |
| **PocketPal AI** (`com.pocketpalai`) | Open-source local LLM chat | Free on Google Play & App Store with optional IAP; MIT-licensed | On-device GGUF (`llama.cpp`) chat, Hugging Face model browser/downloader, zero-server local inference |
| **Google AI Edge Gallery** | Developer/user local AI showcase | Free on Play / GitHub (`google-ai-edge/gallery`, Apache-2.0) | Showcase for LiteRT / LiteRT-LM models (Gemma 4, FunctionGemma), multimodal image/audio demos, Prompt Lab, performance benchmarks |
| **ChatGPT** (OpenAI) | Cloud frontier assistant | Free tier, Go ($8/mo), Plus ($20/mo), Pro ($100–$500/mo) | Cloud-first models, server-side persistent Memory, Advanced Voice / real-time duplex voice, Canvas, connectors, Android assistant replacement option (lacks system screen-context / wake word vs Gemini) |
| **Gemini** (Google) | OS-integrated Android assistant | Free tier, AI Plus ($4.99/mo), AI Pro ($19.99/mo), AI Ultra ($99.99–$199.99/mo) | Default Android OS assistant (post-Google Assistant Sept 2026 transition), cloud Gemini + Gemini Nano via AICore/ML Kit, Gmail/Calendar/Workspace integration, Gemini Live voice |
| **Tasker** (`net.dinglisch.android.taskerm`) | Deterministic Android automation | Paid one-time (~$3.50 Play / $4 direct purchase) | Rule-based event/state/time triggers, deep Android API/intent/plugin/Accessibility automation without native AI memory |
| **MacroDroid** (`com.arlosoft.macrodroid`) | Accessible Android macro automation | Free ad-supported (5 macros) / small one-time Pro IAP (~$2–$7 regional) | Trigger-Action-Constraint builder (120+ triggers, 200+ actions), optional Accessibility UI automation, Wear OS companion |

---

## 3. Workflow-by-Workflow Benchmark Matrix

### 3.1 First Install & Onboarding

| Product | Observed / Code-Verified or Vendor-Claimed Behavior | Requires Physical Measurement / Known Gaps |
| :--- | :--- | :--- |
| **Zalmoxis** | **[Code-Verified]** Zero account sign-up (`ZeroAccountTrialPolicy`); launches directly to `Today` tab with working Instant Skills, Brain Dump commitment capture, and SQLite memory before downloading any model (`MainActivity.kt`, `OnboardingWizardState`). | **[Requires Measurement]** First-run comprehension, setup abandonment, and whether users understand optional 1.6 GB–2.6 GB model downloads without visiting Settings. |
| **ReadyWhen** | **[Vendor-Claimed]** Email `assistant@readywhen.ai` or sign up via web/iOS/Slack and connect cloud tools (Gmail/Calendar/Slack OAuth). | **[Known Zalmoxis Gap]** Zalmoxis currently requires manual Share-in / file import rather than 1-click OAuth inbox sync. |
| **Layla / PocketPal AI** | **[Vendor-Claimed]** No account required for local use, but user must select and download a GGUF quantization before chatting; technical model parameters (quantization, context length, threads) exposed prominently. | **[Requires Measurement]** Compare setup friction for non-technical users between Zalmoxis's RAM-gated 1-tap `Required Models Bundle` vs PocketPal's Hugging Face picker. |
| **Google AI Edge Gallery** | **[Vendor-Claimed]** Zero account; Hugging Face sign-in only needed for gated models; developer-focused capability tiles. | Gallery acts as an experimental showcase, not a daily personal assistant or memory store. |
| **ChatGPT / Gemini** | **[Vendor-Claimed]** Instant cloud chat after Google/OpenAI sign-in; zero multi-GB model downloads required. | **[Known Zalmoxis Gap]** Cloud incumbents start answering complex queries in seconds without waiting for a 1.6 GB–2.6 GB model download. |
| **Tasker / MacroDroid** | **[Vendor-Claimed]** MacroDroid provides wizard-style templates; Tasker has a steep learning curve requiring permission grants (Accessibility, Draw Over Apps, Battery Optimization) upfront. | Different product class (deterministic macros vs conversational memory). |

### 3.2 Time to First Useful Result

| Product | Observed / Code-Verified or Vendor-Claimed Behavior | Requires Physical Measurement / Known Gaps |
| :--- | :--- | :--- |
| **Zalmoxis** | **[Code-Verified]** Immediate (<1s) for Instant Skills, Brain Dump (`tasks:` / Today quick capture), Focus Time-Block planning, and deterministic AIR factual lookup without an LLM loaded; LLM chat requires downloading `qwen2.5-1.5b-instruct` (~1.60 GB) or `gemma-4-e2b-it` (~2.59 GB). | **[Requires Measurement]** Real wall-clock time on physical Pixel/mid-range Android over consumer Wi-Fi to first local LLM response, and usability study of pre-model value. |
| **Cloud Assistants (ChatGPT / Gemini / ReadyWhen)** | **[Vendor-Claimed]** Near-instant useful generative answers once logged in (or after OAuth sync for ReadyWhen). | Dependent on internet connectivity and cloud availability. |
| **Local LLM Apps (PocketPal / Layla / Gallery)** | **[Vendor-Claimed]** Blocked on initial GGUF/`.litertlm` download before first chat turn. | **[Requires Measurement]** Cold-start initialization time vs Zalmoxis `LiteRtLmRuntime` / `libzalmoxis_gguf.so`. |

### 3.3 Offline Chat & Local Inference

| Product | Observed / Code-Verified or Vendor-Claimed Behavior | Requires Physical Measurement / Known Gaps |
| :--- | :--- | :--- |
| **Zalmoxis** | **[Code-Verified]** Dual runtime abstraction (`LiteRtLmRuntime` for `.litertlm` with CPU/GPU policy + `KilnLlamaCppRuntime` via JNI `libzalmoxis_gguf.so` for `.gguf` CPU), `AdaptiveModelLoadPolicy` RAM/thermal circuit breaker, `onTrimMemory` unloading, and `OfflineContractEvaluator`. | **[Requires Measurement]** Real handset tok/s, first-token latency, thermal throttling over 15–30 minutes, and `libzalmoxis_gguf.so` physical execution on Pixel/Snapdragon. **[Known Gap]** `KilnLlamaCppRuntime` is CPU-only (`n_gpu_layers = 0`, 2048 max context in `gguf_jni.cpp`), whereas GPU acceleration in Zalmoxis runs only via `LiteRT-LM`. |
| **Layla / PocketPal AI** | **[Vendor-Claimed]** Mature `llama.cpp` GGUF support including OpenCL/Vulkan GPU offload on supported SoCs and broad Hugging Face GGUF discovery. | **[Known Zalmoxis Gap]** PocketPal & Layla offer wider community GGUF tuning knobs today; Zalmoxis prioritizes safe RAM-capped defaults. |
| **Google AI Edge Gallery** | **[Vendor-Claimed]** Reference LiteRT-LM runtime supporting Gemma 4 E2B/E4B CPU/GPU/NPU benchmarks. | Same underlying LiteRT-LM SDK (`0.18.1`) used by Zalmoxis. |
| **ChatGPT / ReadyWhen** | **[Vendor-Claimed]** Zero offline inference; fails without internet. | Zalmoxis retains memory, commitments, skills, and local LLM in Airplane Mode. |
| **Gemini** | **[Vendor-Claimed]** System-level Gemini Nano via AICore handles limited offline OS features on flagship Pixel/Samsung devices; primary Gemini assistant requires cloud connectivity. | **[Known Zalmoxis Gap]** System AICore Gemini Nano is zero-download for OEM-supported devices, whereas Zalmoxis downloads user-owned models. |
| **Tasker / MacroDroid** | **[Vendor-Claimed]** Rules execute offline locally, but have no native local LLM unless paired with Termux/HTTP plugins. | Complementary rather than conversational. |

### 3.4 Voice & Duplex Interruption

| Product | Observed / Code-Verified or Vendor-Claimed Behavior | Requires Physical Measurement / Known Gaps |
| :--- | :--- | :--- |
| **Zalmoxis** | **[Code-Verified]** `OnDeviceSpeechInput` (ML Kit GenAI Speech Recognition + Android `createOnDeviceSpeechRecognizer` with `EXTRA_PREFER_OFFLINE = true` and zero cloud fallback), `OfflineSpeechOutput` (ML Kit GenAI TTS -> embedded `Kokoro-82M` 54 voices / `Phonon` / `PocketTTS` -> offline Android `TextToSpeech`), `LiveVoiceService` (`microphone` FGS), `VoiceAudioRoute` (`AudioFocus` + `ACTION_AUDIO_BECOMING_NOISY`), `DuplexMicrophone` (hardware AEC gated), `VoiceInteractionPolicy` barge-in detection, and `ZalmoxisVoiceTileService` Quick Settings tile. | **[Requires Measurement]** End-of-turn latency, first audible output latency, interruption latency (targets 400–800 ms / 1.5 s / 200 ms in `LIVE_VOICE_ACCEPTANCE.md`), Bluetooth SCO/BLE recovery, echo self-triggering, and Android speech error 12/13 locale behavior on physical Pixel hardware. |
| **ChatGPT / Gemini** | **[Vendor-Claimed]** Cloud-streamed low-latency duplex voice (ChatGPT Advanced Voice, Gemini Live) with natural prosody and emotional nuance, plus system wake word (`Hey Google` for Gemini). | **[Known Zalmoxis Gap]** Cloud voice prosody and wake-word background launch remain superior to on-device Zalmoxis until physical Kokoro/OpenWakeWord validation matures. |
| **Google AI Edge Gallery** | **[Vendor-Claimed]** Supports offline speech/audio demos with Gemma 4 / LiteRT. | Experimental demo flows rather than full voice-to-commitments assistant. |
| **PocketPal / Layla** | **[Vendor-Claimed]** Layla includes free offline voice conversation; PocketPal has voice features (tiered/IAP in some regions). | Not independently benchmarked for AEC barge-in vs Zalmoxis. |
| **ReadyWhen** | **[Vendor-Claimed]** Voice-note capture & phone call input routed to cloud transcription/processing (iOS app + phone number). | Cloud-dependent; no Android offline voice loop. |
| **Tasker / MacroDroid** | **[Vendor-Claimed]** Can trigger Android STT/TTS actions inside macros, but no conversational turn-taking or barge-in pipeline. | N/A for duplex conversation. |

### 3.5 Memory Provenance, Correction & Hard Deletion

| Product | Observed / Code-Verified or Vendor-Claimed Behavior | Requires Physical Measurement / Known Gaps |
| :--- | :--- | :--- |
| **Zalmoxis** | **[Code-Verified]** 5-layer canonical SQLite v6 schema (`instruction_constraint`, `semantic_fact`, `episodic_event`, `identity_profile`), `MemoryScopePolicy` isolation, conflict detection & quarantine (`memory_conflicts`), historical supersession (`status='historical'`, `superseded_by`), explicit *"Why Zalmoxis believes this"* provenance UI (`MemoryFactsPanel`), SHA-256 append-only `memory_audit_ledger`, `zalmoxis-portable-export-v1` JSON export/import, and verifiable hard deletion producing `DEL-CERT-*` certificates (`hardDeleteNodeWithCertificate`). | **[Requires Measurement]** Usability testing on real user edits, conflict comprehension, and memory recall accuracy on long messy personal corpora (beyond synthetic `LongMemEval` / `benchmark_recall.py` suites). |
| **ChatGPT / Gemini** | **[Vendor-Claimed]** Server-side saved memories / chat recall; users can view/delete saved snippets in settings, but lack local cryptographic deletion certificates, per-fact SQLite provenance/supersession graphs, or client/workspace hard-partition guarantees on-device. | **[Known Zalmoxis Gap]** Frontier cloud models perform stronger implicit cross-conversation synthesis when online. |
| **ReadyWhen** | **[Vendor-Claimed]** Persistent working memory over connected business tools with source links. | Cloud-hosted; lacks user-held local SQLite export + cryptographic deletion certificates. |
| **PocketPal / Layla / Gallery** | **[Vendor-Claimed]** Layla stores local character/chat memory; PocketPal and Gallery focus on session/chat history rather than structured provenance graphs, conflict quarantine, or instruction-constraint immutability. | Strong structural differentiator for Zalmoxis in source, awaiting live user proof. |
| **Tasker / MacroDroid** | **[Vendor-Claimed]** Local variables, dictionaries, and arrays only; no semantic/episodic knowledge graph. | Different paradigm. |

### 3.6 Document Ingestion & Recall

| Product | Observed / Code-Verified or Vendor-Claimed Behavior | Requires Physical Measurement / Known Gaps |
| :--- | :--- | :--- |
| **Zalmoxis** | **[Code-Verified]** On-device parsers for PDF (`EncryptedPdfDetector`), `.docx`/`.pptx`/`.xlsx`/`.epub`, CSV/TSV/JSONL, `.eml`/`.mbox`, `.vtt`/`.srt` meeting transcripts, ChatGPT/WhatsApp/Telegram/Evernote/Kindle/ICS/VCF takeouts, RSS/Atom/OPML, BibTeX/QIF/FHIR, Safe ZIP extraction, ML Kit OCR image text, SQLite FTS5 + 64-dim cosine vector + recursive CTE multi-hop graph queries (`queryTemporalGraphNeighbors`). | **[Requires Measurement]** Complex scanned multi-column PDF quality and ingestion latency/battery on real large PDFs on Android (`parsePdfBytes` uses lightweight stream extraction without a full PDFium/MuPDF layout engine, so complex/compressed PDFs can miss text compared to cloud OCR or desktop RAGFlow). |
| **ChatGPT / Gemini** | **[Vendor-Claimed]** High-accuracy server-side parsing of large PDFs, spreadsheets, images, and Google Drive Docs via huge context windows (128K–1M+ tokens). | **[Known Zalmoxis Gap]** Cloud models handle scanned tables, complex charts, and multi-hundred-page PDFs better than lightweight local Android parsing. |
| **PocketPal / Layla / Gallery** | **[Vendor-Claimed]** Gallery supports image/audio prompt attachments; Layla supports local document/RAG plugins; PocketPal focuses primarily on chat/context attachments. | **[Requires Measurement]** Comparative recall accuracy on identical test PDFs/emails. |
| **ReadyWhen** | **[Vendor-Claimed]** Ingests email, calendar, docs, and meeting transcripts via cloud connectors. | Requires granting cloud OAuth access to third-party servers. |
| **Tasker / MacroDroid** | **[Vendor-Claimed]** File read/text regex operations only; no semantic/vector/FTS5 document recall. | Not a knowledge base. |

### 3.7 Commitments & Today Brief

| Product | Observed / Code-Verified or Vendor-Claimed Behavior | Requires Physical Measurement / Known Gaps |
| :--- | :--- | :--- |
| **Zalmoxis** | **[Code-Verified]** Canonical `commitments` SQLite table (`counterparty`, `responsible_person`, `recurrence_rule`, `provenance_sha256`), deterministic capture from Chat, Share Sheet (`ACTION_SEND`), Brain Dump, documents, and `.vtt`/`.srt` transcripts; `CommitmentEngine.rankForToday`, `FocusTimePlanner.planDay`, `WaitingOnTracker`, `TodayScreen` cards with evidence excerpts & Confirm/Done/Snooze/Edit/Delete controls, `ZalmoxisTodayWidgetProvider`, and `ProjectSueHeartbeat` / `SentinelWatchWorker` with quiet hours & daily notification budget. | **[Requires Measurement]** Precision/recall of commitment extraction on messy real user emails/notes, daily brief usefulness over 4+ weeks (Phase 0/7 kill criteria: `<40%` DAU or `>30%` "adds work" triggers reassessment). |
| **ReadyWhen** | **[Vendor-Claimed]** Core product specialization: automatically detects promises, deadlines, blockers, and follow-ups across Gmail/Slack/Zoom/etc. and generates daily prioritized briefs without manual copy-paste. | **[Known Zalmoxis Gap]** ReadyWhen automates multi-channel inbox capture continuously in the cloud; Zalmoxis relies on explicit Android Share-in / local file import (and optional `NotificationListenerService` disabled by default and omitted/restricted on Play). |
| **ChatGPT / Gemini** | **[Vendor-Claimed]** Scheduled Tasks / Google Tasks & Calendar integration (especially Gemini inside Google Workspace), but neither centers its primary home UX on provenance-backed commitment tracking + quarantine + offline Today brief. | Cloud-required for Workspace tasks. |
| **Layla / PocketPal / Gallery** | **[Vendor-Claimed]** None provide native commitment extraction, waiting-on trackers, or Today brief workflows. | Strong differentiation for Zalmoxis over pure local chat shells. |
| **Tasker / MacroDroid** | **[Vendor-Claimed]** Can display custom notifications or calendar reminders when manually scripted, with zero NLP commitment extraction. | Manual rule authoring required. |

### 3.8 Follow-Up & Reminders

| Product | Observed / Code-Verified or Vendor-Claimed Behavior | Requires Physical Measurement / Known Gaps |
| :--- | :--- | :--- |
| **Zalmoxis** | **[Code-Verified]** `TodayScreen` 1-tap `Follow-Up` routed through `ActionPreviewDialog` (`CREATE_EMAIL_DRAFT`) -> `EmailDraftingSkill` -> Android `Intent.ACTION_SENDTO` (draft only, zero silent auto-send), `AlarmReminderSkill`, `RecurrenceRuleEngine`, `BackgroundCommitmentWorker`, and `QuietHoursCheckInScheduler`. | **[Requires Measurement]** OEM battery-killer reliability (Pixel Doze, Samsung/Xiaomi background restrictions) for scheduled reminder workers. **[Known Gap]** No automated multi-channel sending over WhatsApp/Slack/Gmail APIs without external connector setup. |
| **ReadyWhen** | **[Vendor-Claimed]** Context-aware follow-up drafts, meeting follow-ups, recurring nudges, and configurable Ask-before-sending or Act-and-notify modes across email/Slack/iMessage/etc. | **[Known Zalmoxis Gap]** ReadyWhen ships cross-channel server automation; Zalmoxis restricts to explicit local Android intents and user-approved drafts. |
| **Gemini / ChatGPT** | **[Vendor-Claimed]** Gemini creates Google Calendar/Tasks reminders and drafts Gmail replies; ChatGPT supports scheduled reminders/tasks in cloud chat. | Requires cloud connectivity and Google/OpenAI accounts. |
| **Tasker / MacroDroid** | **[Vendor-Claimed]** Reliable deterministic time/location/event triggers and notifications locally on Android (subject to OEM battery settings). | Zero AI follow-up drafting unless externally scripted. |

### 3.9 Research / Agent Reach

| Product | Observed / Code-Verified or Vendor-Claimed Behavior | Requires Physical Measurement / Known Gaps |
| :--- | :--- | :--- |
| **Zalmoxis** | **[Code-Verified]** `NativeResearch` & `GeneralWebResearch` (public GitHub repo search/raw fetch + public HTTPS web/RSS article extraction + OpenAlex academic search), `EgressGuardPolicy` HTTPS-only + SSRF/private-IP blocking, `PromptInjectionSanitizer` + Pipelock XML encapsulation, `AgentReachObserver` latency/health tracking, plus WebExtension `clipper/` -> `LocalMcpServerService` (`clip_web_item`). | **[Known Gaps]** 10 of 15 `addendum-research` items remain `0%` in [ROADMAP.md](../../ROADMAP.md#L2032-L2039) (arbitrary headless browser automation, live YouTube subtitle fetch, Jina Reader, search-engine aggregation, Reddit/LinkedIn/X authenticated adapters). |
| **ChatGPT / Gemini** | **[Vendor-Claimed]** Integrated web search, Deep Research multi-step browsing, citations, and multimodal search across live web indexes. | **[Known Zalmoxis Gap]** Live web search & Deep Research breadth in ChatGPT/Gemini vastly exceeds Zalmoxis's targeted URL/GitHub/RSS fetcher. |
| **ReadyWhen** | **[Vendor-Claimed]** Researches across connected internal workspace tools rather than open web research. | Different scope (SaaS workspace vs web). |
| **PocketPal / Layla / Gallery / Tasker / MacroDroid** | **[Vendor-Claimed]** PocketPal & Gallery have no built-in web research pipeline; Layla offers optional web-search plugins; Tasker/MacroDroid offer raw HTTP GET actions. | Zalmoxis enforces explicit SSRF + prompt-injection sanitization at the ingestion boundary. |

### 3.10 Device Automation & Safety Gates

| Product | Observed / Code-Verified or Vendor-Claimed Behavior | Requires Physical Measurement / Known Gaps |
| :--- | :--- | :--- |
| **Zalmoxis** | **[Code-Verified]** `ThreeTierExecutionEngine` (Tier 1 Instant Skills, Tier 2 Deterministic Workflows, Tier 3 Proposal-only `AgentReasoningLoop`), `ActionApprovalPolicy` (SHA-256 payload binding), `BiometricAuthManager`, `ScopedDelegationPolicy` (1-hour expiring grants, spending caps, Panic Kill Switch), `SubAgentDivergenceMonitor`, `LocalSecretsVault` (model reads throw `SecurityException`), `ZalmoxisAccessibilityService` (disabled by default in `direct`, **omitted in `play`**), and `ZalmoxisNotificationListenerService` (disabled by default, OTP-redacted). | **[Requires Measurement]** BiometricPrompt & scoped workflow UX on real handsets. **[Known Gap]** Due to Google Play's Jan 28, 2026 Accessibility AI agent ban, the `play` flavor cannot perform cross-app UI clicking (`ZalmoxisAccessibilityService` removed); only native intents (Calendar, Alarm, `ACTION_SENDTO`, scoped local files) operate in Play builds. |
| **Tasker / MacroDroid** | **[Vendor-Claimed]** Deep non-AI Android OS automation (200+ actions, intents, settings, optional non-AI Accessibility macros, Wear OS). | MacroDroid/Tasker do not execute untrusted LLM proposals over sensitive personal memories, whereas Zalmoxis's primary focus is protecting against the *Lethal Trifecta* (private data + untrusted prompt injection + egress). |
| **Gemini** | **[Vendor-Claimed]** OS-privileged Android assistant extensions (Calls, Messages, Alarms, Smart Home, Settings, AppFunctions on Android 16/17). | **[Known Zalmoxis Gap]** First-party Google system integration (`AICore`, `AppFunctions`, `Hey Google`) grants capabilities unavailable to third-party Play apps. |
| **ReadyWhen / ChatGPT / PocketPal / Layla / Gallery** | **[Vendor-Claimed]** None provide Android device-state automation with local cryptographic parameter-bound approval firewalls and hardware kill switches. | ReadyWhen relies on cloud OAuth action modes; ChatGPT relies on cloud chat/connector confirmations. |

### 3.11 Cost, Monetization & Privacy Model

| Product | Observed / Code-Verified or Vendor-Claimed Behavior | Epistemic & Commercial Assessment |
| :--- | :--- | :--- |
| **Zalmoxis** | **[Code-Verified]** Free to run locally with zero account, zero telemetry, zero ads, `allowBackup=false`, and optional BYOK (`ProviderCostCircuitBreaker` + `SessionCostMeter`) or self-hosted Cloudflare bridge. Planned unvalidated pricing hypothesis: Free (`EUR 0`), Pro (`EUR 19.99` one-time), Connect (`EUR 4.99/mo` only if justified). | **[Unvalidated Commercial Hypothesis]** `strategic.007`–`011` (`0%`): zero paying users or WTP interviews completed as of `2026-12-09`. Note also current `bridge/` D1 relay stores bodies in plaintext until expiry (requires E2EE hardening before paid Connect launch). |
| **ReadyWhen** | **[Vendor-Claimed]** Free beta (`readywhen.ai`), custom Enterprise; cloud SaaS processing customer emails/Slack/transcripts on vendor servers. | Users trade cloud custody of sensitive inbox data for zero-friction SaaS automation. |
| **Layla** | **[Vendor-Claimed]** ~$19.99 one-time app purchase (+ IAP tiers); private local GGUF by default unless Layla Cloud opted in. | Closest monetization precedent for Zalmoxis's `EUR 19.99` one-time Pro hypothesis. |
| **PocketPal AI / Google AI Edge Gallery** | **[Vendor-Claimed]** Free open-source local inference (PocketPal includes optional IAP); zero server data transmission. | Strong free baseline: Zalmoxis cannot monetize raw local chat alone—paid value must come from structured commitment workflows, document intelligence, governance, and optional Connect sync. |
| **ChatGPT / Gemini** | **[Vendor-Claimed]** Free tiers + $4.99–$20+/mo subscriptions; cloud data processed under provider consumer/workspace policies (with telemetry/training opt-outs depending on tier). | Zalmoxis avoids $20/mo subscription fatigue for offline/private use, while allowing opt-in BYOK API spend with daily caps (`$1/$5/$10`). |
| **Tasker / MacroDroid** | **[Vendor-Claimed]** Low one-time fees (~$3.50–$7); MacroDroid Data Safety listing notes optional app info/device IDs/ad-supported free tier. | Demonstrates Android power users willingly pay one-time fees for durable local utility without subscriptions. |

---

## 4. Strategic Summary: Where Zalmoxis Must Prove Value Next

1. **Do not compete on raw local GGUF chat alone:** PocketPal AI and Google AI Edge Gallery already offer free on-device chat. Zalmoxis's defensible value proposition is the **local-first commitment & provenance loop** (`Today` brief + verified hard deletion + deterministic action approvals) without surrendering inbox/document custody to cloud SaaS servers.
2. **Validate the unbuilt gaps honestly:** Before making any comparative launch claims, execute:
   - Physical Pixel qualification ([PHYSICAL-DEVICE-QUALIFICATION-PACKAGE.md](../qa/PHYSICAL-DEVICE-QUALIFICATION-PACKAGE.md)),
   - 5–10 target-user discovery interviews and Gate 3 pilot testing ([ROADMAP.md](../../ROADMAP.md)),
   - `play` flavor policy separation ([GOOGLE-PLAY-POLICY-COMPLIANCE.md](../compliance/GOOGLE-PLAY-POLICY-COMPLIANCE.md)), and
   - End-to-end encryption on the hosted D1 bridge relay if offering `Connect`.
