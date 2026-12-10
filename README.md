<div align="center">

# ZALMOXIS

### Private AI, built for your Android device.

**A local-first Android AI assistant with on-device language models, personal knowledge, and user-controlled connections to other AI agents.**

[Overview](#overview) · [Features](#features) · [Install](#get-the-app) · [Build](#build-from-source) · [MCP](#connect-other-ai-agents) · [Roadmap](ROADMAP.md)

[![Android build](https://github.com/andreipath26/zalmoxis/actions/workflows/android-build.yml/badge.svg)](https://github.com/andreipath26/zalmoxis/actions/workflows/android-build.yml)
[![Bridge SDK checks](https://github.com/andreipath26/zalmoxis/actions/workflows/bridge-check.yml/badge.svg)](https://github.com/andreipath26/zalmoxis/actions/workflows/bridge-check.yml)

**Android 8.0+** · **Kotlin / Jetpack Compose** · **Local-first** · **Under active development**

</div>

---

## Overview

Zalmoxis is an Android assistant designed to make capable AI more useful **without making cloud inference the default**. Compatible models run on your phone. Personal source material stays in app-private storage. Interactions with outside services—such as model downloads, public GitHub research, or agent messaging—are explicit and visible.

The project combines six main experiences: **Today, Chat, Voice, Knowledge, Models, and Workspace**, backed by an on-device SQLite/FTS5/graph memory core, a local loopback MCP server, an optional hosted Cloudflare bridge, a PWA workbench, a browser clipper extension, and a headless self-hosted server mode.

> [!IMPORTANT]
> **Development status:** This is an actively developed source project—not a production-certified Android release. The [execution ledger](docs/progress/execution-ledger.json) tracks 415 baseline requirements with immutable baseline percentages preserved: **317 software-verified** (source/test SHA-256 digest-pinned), **54 partial** (software complete and unit/integration tested; physical handset benchmarks, bundled native runtime binaries/weights, on-device Keystore/Biometric/Accessibility validation, or third-party audits pending), **44 externally blocked** (customer discovery/pilots, persistent owner release-signing secrets, live Cloudflare Worker/D1 hosting, and live third-party provider OAuth round-trips including DeepSeek live OAuth), and **0 not started**. The [addendum ledger](docs/progress/addendum-ledger.json) separately tracks 126 unchecked roadmap items: **101 verified** (source/test/digest-pinned), **12 partial**, **13 externally blocked** (live human usability studies & external SaaS connectors), and **0 unverified**. Debug APK (`app-debug.apk`), instrumentation APK (`app-debug-androidTest.apk`), ephemeral release-signing verification, and cross-stack Python/Node/Android CI suites pass; structural and digest gates do not replace physical-device testing or certify production release readiness (`release_ready: false`).

## The Zalmoxis experience

![Zalmoxis V2: Chat, Voice, Knowledge, Models, Workspace](docs/assets/zalmoxis-v2-mockup.svg)

*Zalmoxis V2 design storyboard. This is a concept illustration, not screenshots captured from a running Android device.*

## Features

| Area | What is implemented in source | Important limitations |
| --- | --- | --- |
| **Today & Proactive Agency** | Ranked commitments, multi-item Brain Dump parser, Motion/Reclaim-style `FocusTimePlanner`, 1-tap `Follow-Up` local email drafts, `WaitingOnTracker`, recurrence rules, and meeting capture (`.vtt`/`.srt`) | Live `NotificationListenerService` and `AccessibilityService` remain disabled by default; live Gmail/Calendar OAuth requires external credentials |
| **On-device Chat & Personas** | LiteRT-LM integration, streamed answers, 1-tap `FRIDAY`/`DUME`/`KAREN` Persona chips, `AletheiaTruthCompiler` grounding, `ProjectContextFirewall`, and `InstructionPrecedenceLock` | `KilnLlamaCppRuntime` stays fail-closed until `libllama.so` (ARM64 NDK) is bundled |
| **Model Library & Provisioning** | Gallery 1.0.24 chat-model catalog (`ModelCatalog`), revision/size-pinned Hugging Face downloads, and local SHA-256 receipts; one-tap provisioning defaults to Gemma 4 E2B | Models are not bundled inside the APK; device compatibility follows the Gallery model RAM metadata and LiteRT backend settings |
| **Personal Knowledge & Ingestion** | App-private SQLite/FTS5 + recursive CTE graph memory, Obsidian/Logseq Markdown sync, Office (`.docx`/`.pptx`/`.xlsx`/`.epub`), CSV/JSONL profiler, safe ZIP extractor, ChatGPT/WhatsApp/Telegram/Evernote/mbox/RSS/Kindle/ICS/VCF importers, and cryptographic forget | Bundled ONNX embedding models (`all-MiniLM-L6-v2`) are external model assets |
| **Air Cognitive & Neural Primitives** | 10,000-bit HDC `HyperVector`s, 2-bit `PackedTernaryWeights`, `DeterministicFastPathEngine`, `TeachableAbstainingRouter`, content-addressed revisions, temporal truth claims, symbolic deduction, and content-bound skill approvals | Experimental CPU-first primitives; physical-device latency benchmarks remain to be measured |
| **Voice & Quick Settings** | Android on-device STT/TTS, `ZalmoxisVoiceTileService` Quick Settings tile, streaming sentence chunker, and barge-in controller | Neural ONNX voice packs (Kokoro/Piper/Moonshine) are external downloads |
| **Research & Browser Clipper** | Public GitHub + Web Article / RSS reader guarded by `EgressGuardPolicy` (SSRF/private-IP blocking) & `PromptInjectionSanitizer`, plus WebExtension `clipper/` | Blocks private/loopback/metadata IPs and redirects by design |
| **Security, Trust & Updates** | `EgressGuardPolicy`, `LocalSecretsVault` (AES-256-GCM), `ActionPreviewDialog` gates, `PrivacyScorecard`, `OfflineAuditLog` CSV/JSON, `.zalmoxis` encrypted backups, and `ota/verify_ota.py` | Signed-update publishing requires maintainer signing secrets; real-device validation required |
| **Agent Bridge & Multi-Device** | Loopback MCP server (`status`, `submit_task`, `read_reply`, `clip_web_item`), optional Cloudflare hosted bridge, `pwa/` offline workbench, and `server/` headless Docker CLI | Hosted Cloudflare deployment and live messaging daemons require external setup |

Zalmoxis does **not** claim to be a fully autonomous phone-controlling agent. Remote inputs do not receive blanket permission to read your files, operate Android, or write to Knowledge.

## Exhaustive Capability Inventory

### 1. Proactive Agency, Commitments & Executive Loops
- **Today & Commitment Engine (`Commitments.kt`, `ui/TodayScreen.kt`):** Explicit/implicit commitment capture, SHA-256 provenance, duplicate/conflict detection, ranking, confirm/complete/snooze/delete, multi-item `parseBrainDump`, `FocusTimePlanner.planDay`, and 1-tap `Follow-Up` drafts via `ActionPreviewDialog` (`CREATE_EMAIL_DRAFT` → `EmailDraftingSkill` + `Intent.ACTION_SENDTO`).
- **Proactive Engine & Heartbeats (`proactive/`):** `ProactiveEngine.kt`, `ProactivePolicy.kt` (quiet hours & daily notification caps), `ProjectSueHeartbeat.kt`, `SentinelWatchEngine.kt`, and `AgentReachObserver.kt`.
- **Notification, Calendar & Context (`expansion/ProactiveCommitmentsExpansion.kt`, `expansion/ExecutiveProactiveLoopExpansion.kt`, `expansion/LifeOsProactiveFeatures.kt`):**
  - `NotificationCommitmentExtractor`, `ZalmoxisNotificationListenerService.kt` (disabled by default), `CalendarContractSyncAdapter`, `RecurrenceRuleEngine`, `WaitingOnTracker`, `ContextTriggerEngine`, `BriefNotificationActionHandler`, `FocusTimerController`, `MeetingPrepGenerator`, `TodayWidgetSnapshotProvider`, `ShareSheetRouter`.
  - `PreSendCommitmentAuditor`, `SentMessageOpenLoopDetector`, `TimezoneNormalizer`, `NoiseFreeEmailDigest`, `FocusHabit`, `CapacityOverloadMonitor`, `TaskDependencyScheduler`, `BotFreeMeetingBriefBuilder`, `ThreadReplySuggester`, `DelegationCadenceTracker`.
  - `TravelItineraryParser`, `SubscriptionRenewalRadar`, `RelationshipCrmNudger`, `CommuteBufferPlanner`, `EnergyAwareScheduler`, `WeeklyRetrospective`, `OkrProgress`, `HandoffPacketBuilder`, `SpecialDateTracker`, `TaxDocumentTagger`, `HabitStreakState`, `PreTripOfflineBundle`.

### 2. Three-Tier Execution, Workflows & Native Skills
- **Execution Engine (`execution/`):** `ThreeTierExecutionEngine.kt`, `InstantSkills.kt` (instant offline calculations, conversions, dates, daily brief), `DeterministicWorkflows.kt`, `DeviceWorkflows.kt`, and `AgentReasoningLoop.kt`.
- **Native Action Skills (`skills/`):** `NativeActionSkills.kt`, `NativeDeviceSkillsBridge.kt`, and `ZalmoxisAccessibilityService.kt` (disabled by default, gated by `AccessibilityMacroGuard` and `ActionPreviewDialog`).
- **No-Code & Template Workflows (`expansion/AutonomousWorkflowsAndOsExpansion.kt`, `expansion/EcosystemAndSyncExpansion.kt`):** `NoCodeWorkflowEngine`, `ZeroCliTemplateMarketplace`, `BranchingWorkflowExecutor`, `AutonomousBudgetGuard`, `StepModelRouter`, `LocalFileWatcherTrigger`, `LoopbackWebhookReceiver`, `AndroidAppSearchIndexer`, `VoicemailSmsSummaryCard`, and `ChannelInteractiveApproval`.

### 3. On-Device AI, Models & Cloud BYOK (10 Providers)
- **LiteRT-LM & Provisioning (`ModelCatalog.kt`, `LocalModelCatalog.kt`, `ModelProvisioningManager.kt`, `LocalInferenceSession.kt`, `DeviceQualification.kt`, `OfflineContract.kt`):** Gallery 1.0.24 chat models with pinned revisions, sizes, sampler defaults and accelerator order; Gemma 4 E2B is the default required model. Catalog digests are checked when published; other downloads receive local SHA-256 receipts. SAF imports and non-LiteRT runtime budgets remain available.
- **Model Transfer & Background Downloads (`ModelDownloadCoordinator.kt`, `ModelDownloadJobService.kt`, `ModelDownloadWorker.kt`, `ModelTransferEngine.kt`):** Android 14+ user-initiated data transfer jobs, WorkManager fallback for Android 8–13, and `ResumableModelDownloader`.
- **Native Runtime, Personas & Synthesis (`expansion/OnDeviceAiAndVoiceExpansion.kt`, `expansion/ResearchSynthesisAndVoiceExpansion.kt`, `MainActivity.kt`):** `NativeRuntimeBridge` (`libllama.so` probe, fail-closed until NDK binary bundled), `GpuDelegatePolicy` (QNN/Vulkan/CPU), `PromptPrefixCache`, `SpeculativeDecodingPolicy`, `ThermalBatteryGovernor`, 1-tap `FRIDAY`/`DUME`/`KAREN` Persona chips, `CustomPersonaRegistry`, `InteractiveCanvasSession`, `MapReduceDocumentSynthesizer`, `ProjectContextFirewall`, `InstructionPrecedenceLock`, `ChatTableAndChartFormatter`, `DocumentSemanticDiffEngine`, and `InterpreterTurn`.
- **Opt-In BYOK Cloud Providers (`cloud/CloudLlmProviderClient.kt`):** Disabled by default; supports **OpenAI, Anthropic, Google Gemini, DeepSeek, Groq, Mistral, xAI, Together AI, OpenRouter, and Custom OpenAI-Compatible** endpoints—guarded by `LocalSecretsVault`, `EgressGuardPolicy`, `ConfidentialContactGuard`, and `ProviderCostCircuitBreaker`.

### 4. Voice, Audio & Live Device Interaction
- **Full-Duplex Voice & Kokoro (`OnDeviceSpeechInput.kt`, `OfflineSpeechOutput.kt`, `LiveVoiceService.kt`, `DuplexMicrophone.kt`, `AdaptiveVoiceGate.kt`, `EmbeddedKokoro.kt`, `ExtraVoicePacks.kt`, `KokoroPack.kt`, `KokoroSettings.kt`, `KokoroVoicePolicy.kt`, `KokoroVoices.kt`, `VoiceAudioRoute.kt`, `VoiceDevicePolicy.kt`, `VoiceExperienceSettings.kt`, `VoiceInteractionPolicy.kt`, Gallery `TtsTextNormalizer.kt`, `VoicePhraseBuffer.kt`, `VoiceTools.kt`, `service/ZalmoxisVoiceTileService.kt`):** Offline STT/TTS, duplex mic routing, Kokoro voice pack management, Quick Settings `TileService`, `NeuralVoicePackManager`, `WakeWordAndTilePolicy`, `StreamingVoiceChunker`, and `VoiceBargeInController`.
- **Multimodal Sensor Fusion (`fusion/MultimodalContextFusionEngine.kt`):** Opt-in, disabled-by-default event-driven pipeline combining VAD audio cues, frame-change gating, and device context (`calendar`, `commute`, `activeApp`), governed by `ThermalBatteryGovernor`, volatile buffer wiping, `ActionPreviewRequest`, and `OfflineAuditLog`.
- **Vision & Interaction Contracts (`expansion/VoiceVisionInteractionExpansion.kt`):** `CameraQaRequest`, `CarModeBriefFormatter`, `FloatingBubblePolicy`, `LockScreenGlanceState`, `PostCallPromptPolicy`, `WakeWordProfile`, `ProsodyUrgencyDetector`, `HapticCuePattern`, `ScannedPdfPage`, and `WhiteboardStitcher`.

### 5. Memory, Knowledge Graph, Evolution & Ingestion
- **SQLite + FTS5 + Recursive CTE Graph (`LocalMemoryCore.kt`, `MemoryFactsPanel.kt`, `MemoryVectorAndContract.kt`, `KnowledgeWorkspace.kt`, `core/memory/`):** Hybrid lexical + recursive CTE graph retrieval (`queryTemporalGraphNeighbors`), `memory_v2.sql` schema, and Python `memory_engine.py` + `longmemeval` reliability suites.
- **Knowledge Evolution & Wiki (`knowledge/KnowledgeEvolution.kt`, `knowledge/KnowledgeEvolutionPhase5.kt`, `knowledge/KnowledgeEvolutionAdvanced.kt`, `ui/KnowledgePagesWiki.kt`):** Hindsight Knowledge Pages, pre-understanding synthesis, contradiction resolution, and memory evolution tracking.
- **Vector, PKM & Graph Reasoning (`expansion/MemoryAndKnowledgeExpansion.kt`, `expansion/PkmCaptureAndMemoryEvolutionExpansion.kt`, `expansion/GraphReasoningUpgrades.kt`):** `OnDeviceVectorIndex` (cosine + RRF), `MemoryInspectorEngine`, `ContradictionResolver`, `NightlyMemoryCompactor`, `EphemeralIncognitoSession`, `EntityTimelineBuilder`, `CitationFormatter`, `CryptographicForgetEngine`, `NamespaceMemoryIsolation`, `BatteryBudgetCapturePolicy`, `TransparentAutoTagger`, `KhojObsidianBridgeExporter`, `QuietHoursCheckInScheduler`, `SpacedRepetitionEngine`, `DuplicateNoteDetector`, `TimeTravelQueryParser`, `SafeReadOnlySqlGuard`, `EntityCentralityScorer`, `TemporalGraphDiffEngine`, `WorkspaceAcronymBuilder`, `CrossLingualQueryHelper`, `TemporalDecayScorer`, `ActiveLearningClarifier`, `CitationConfidenceHeatmap`, `GraphPathExplainer`, `ProjectExecutiveBriefBuilder`, `BookmarkDeduplicator`, and `SyntheticQuizGenerator`.
- **Document & Archive Ingestion (`DocumentIngestion.kt`, `MeetingCaptureEngine.kt`, `core/ingestion/`, `knowledge/OfficeAndArchiveIngestion.kt`, `knowledge/PersonalTakeoutAndFeedIngestion.kt`, `knowledge/DeepIngestionFormats.kt`):**
  - PDF (`EncryptedPdfDetector`), Markdown/Obsidian (`ObsidianVaultSyncEngine`), `.vtt`/`.srt` meeting transcripts, OCR receipts/cards (`OcrVisionIngestionPipeline`), audio/video (`MediaTranscriptMetadataIngestor`, `AudioDiarizationPipeline`).
  - Office & e-books: `.docx`, `.pptx`, `.xlsx`, `.epub` (`OfficeDocumentParser`).
  - Tabular & code: CSV/TSV/JSONL (`TabularDataProfiler`), codebase/OpenAPI (`CodebaseAndOpenApiIngestor`), Git log (`GitHistoryMiner`), Jira/Linear/Notion (`WorkIssueExportImporter`).
  - Archives & takeout: Zip-slip/zip-bomb-guarded ZIP (`SafeZipArchiveExtractor`), ChatGPT `conversations.json` (`AiChatArchiveImporter`), WhatsApp `.txt` & Telegram `result.json` (`MessagingArchiveImporter`), Evernote `.enex` (`NotesTakeoutImporter`), `.mbox`/`.eml` (`EmailArchiveImporter`).
  - Feeds, highlights, calendar & specialized: RSS/Atom/OPML (`RssAtomOpmlParser`), Kindle `My Clippings.txt` (`BookHighlightsImporter`), `bookmarks.html` (`BookmarksAndReadLaterImporter`), `.ics`/`.vcf` (`CalendarAndContactsImporter`), BibTeX/LaTeX (`AcademicFormatParser`), QIF (`FinancialStatementImporter`), FHIR (`HealthFhirImporter`), `IsbnBarcodeParser`, `InkSvgTextExtractor`, `PodcastChapterParser`, and `LegalClauseDetector`.
  - Incremental indexing: `SemanticDocumentChunker` + `IncrementalHashRegistry` (`SHA-256`).

### 6. Air-Adapted Cognitive, Neural & Symbolic Primitives (`android/.../air/`)
- **Neural & Weightless (`AirNeuralPrimitives.kt`):** 10,048-bit HDC `HyperVector` (XOR bind, permute, bundle, Hamming similarity, n-gram text encoding), 2-bit `PackedTernaryWeights`, `DeterministicFastPathEngine`, `TeachableAbstainingRouter`, `TransitionPredictor`, `WeightlessRamPatternNet`, and `CompactQuantizedArchive`.
- **Cognitive & Symbolic (`AirCognitiveAndSymbolicEngine.kt`):** `ContentAddressedRevisionStore`, `CompressedColdBlockStore`, `CausalAndBayesianEngine`, `DataflowValue`, `SpreadingActivationIndex`, `SymbolicDeductionEngine`, `AdaptiveRepresentationSelector`, `TemporalTruthStore`, `WorkingMemoryConsolidator`, `QuoteProvenanceCurator`, `GapDiscoveryAndElicitor`, `LocaleQueryNormalizer`, `DeterministicCodeRepair`, `EpistemicRecord`, and `MultiIndexFactualStore`.
- **Packaging & Runtime Safety (`AirPackagingAndRuntimeSafety.kt`):** `ContentBoundSkillApprovals`, `PortableKnowledgePackage`, `IncrementalCheckpointStore`, and `ResidentRuntimeMetrics`.

### 7. Research, MCP, Hosted Bridge, Federated Learning & Multi-Device Ecosystem
- **Research (`NativeResearch.kt`, `ResearchWorkspace.kt`, `core/research/`):** Public GitHub search, Perplexity-style Web Article / RSS reader (`fetchPublicArticle`), `DeepResearchPlanner`, `HybridLocalWebSynthesizer`.
- **Edge Federated Learning & Local Personalization (`federated/`, `server/src/federated_aggregator.py`, `bridge/src/federated_aggregator.mjs`):** `LocalPreferenceTrainer` + `IdlePreferenceTrainingWorker` (`requiresCharging=true`, `requiresDeviceIdle=true`), `FederatedDeltaPackager` (L2 norm clipping, Laplacian DP noise, `EgressGuardPolicy`, `NectarLinkCryptoPolicy` E2EE), and FedAvg checkpoint aggregation (`/federated/submit`, `/federated/checkpoint`).
- **Local & Hosted MCP Bridge (`LocalMcpServerService.kt`, `LocalMcpPanel.kt`, `AgentBridgeClient.kt`, `AgentBridgeHandoff.kt`, `AgentBridgeWorkspace.kt`, `bridge/`):** Loopback MCP server (`status`, `submit_task`, `read_reply`, `clip_web_item`), `BridgeRoutingEngine.kt`, `EcoAgentPlanner.kt`, `NectarLinkEnvelope.kt` + `nectarlink_crypto.mjs`, `ProviderRouter.kt`, `sse_transport.mjs`, `tealkit_headless.mjs`, Cloudflare `auth-server` + `mcp-server` + D1 migrations (`0001`–`0003`).
- **Cross-Platform, PWA, Clipper & Headless Server (`platform/PlatformContracts.kt`, `pwa/`, `clipper/`, `server/`, `expansion/PowerUserEcosystemExpansion.kt`):** `HardwareBackendSelector`, `StorageAgnosticMemoryPort`, `MemoryFederationSync`, `FederationSyncClient.buildEncryptedDeltaEnvelope`, `DeploymentProfile`, `CrossPlatformSkillRegistry`, `DefenseAirGapProfile`, offline PWA (`pwa/`), WebExtension clipper (`clipper/`), headless Python server + Wyoming bridge (`server/headless_cli.py`, `wyoming_bridge.py`, `zalmoxis_server.py`, `Dockerfile`), `LanInferenceEndpoint`, `DesktopHandoffPayload`, `AutomationIntentActions`, `InAppSqlConsole`, `PromptTemplateLibrary`, `GitVaultBackupConfig`, `VaultProfile`, and `SftpMountConfig`.

### 8. Security, Privacy, Trust, OTA & Release Engineering
- **Security & Governance (`security/`, `core/audit/`, `core/identity/`, `core/permissions/`, `expansion/SecurityUxReleaseExpansion.kt`, `expansion/TrustCostAndPortabilityExpansion.kt`, `expansion/TrustGovernanceScaleExpansion.kt`):**
  - `EgressGuardPolicy`, `PromptInjectionDefense.kt` + `PromptInjectionSanitizer`, `LocalSecretsVault`, `ActionApproval.kt` + `ActionPreviewDialog.kt`, `AletheiaTruthCompiler.kt`, `BiometricAuthManager.kt` + `BiometricGatePolicy`, `ScopedDelegationEngine.kt`, `OwaspMasvsAudit`, `SignedSkillVerifier`, `SkillSandboxPolicy`, `AutonomousBudgetGuard`, `EncryptedVaultBackup` (`.zalmoxis` PBKDF2 + AES-256-GCM), `PrivacyScorecard`, `AirplaneModeVerifier`, `OfflineAuditLog`, `PromptReplayDebugger`, `OfflineConflictDiffResolver`, `DuressVaultPolicy`, `ExpiringNoteRule`, `MdmManagedPolicy`, `TufUpdateMetadataVerifier`, `CapabilityStateMachine`, and `McpL4TunnelPolicy`.
- **UI, Updates, OTA & CI (`ZalmoxisTheme.kt`, `ZalmoxisV2Components.kt`, `ZalmoxisV2Icons.kt`, `AppUpdateSettings.kt`, `GitHubAppUpdates.kt`, `BetaFeedbackExporter.kt`, `ota/`, `metadata/`, `scripts/`, `tests/`, `.github/workflows/`):**
  - Jetpack Compose V2 UI + `TaskDashboardScreen.kt` + `OnboardingWizardState` + `LocalCrashFreeTelemetry`.
  - GitHub release updater + `ota/verify_ota.py` + `scripts/configure-android-update-signing.sh` + F-Droid/Play `metadata/`.
  - 5 GitHub Actions workflows (`android-build.yml`, `bridge-check.yml`, `bridge-deploy.yml`, `roadmap-ledger-check.yml`, `sbom-security.yml`), `validate-roadmap-ledger.mjs`, `validate-execution-ledger.mjs`, `zalmoxis_evidence_gate.py`, `core/*/tests/`, `core/proactivity/src/knowu_bench.py`, and `tests/benchmark_recall.py`.


## Get the app

### Download a development APK

The [Android build workflow](https://github.com/andreipath26/zalmoxis/actions/workflows/android-build.yml) creates a **debug APK** on successful builds.

1. Open [GitHub Actions → Android build](https://github.com/andreipath26/zalmoxis/actions/workflows/android-build.yml).
2. Select a recent **successful** run on `main`.
3. Under **Artifacts**, download `zalmoxis-debug-apk` and extract the ZIP.
4. Transfer the APK to your Android device, open it and follow Android's installation prompts.

A debug APK is intended for testing. It is not a Google Play release, may have limited support, and is not necessarily signed with the certificate used for installable updates. **Back up app-private data before replacing a build signed with a different certificate.**

A persistently signed `zalmoxis-update.apk` can be published as a GitHub pre-release **only when the required repository signing secrets are configured and the publication job succeeds**. Check [Releases](https://github.com/andreipath26/zalmoxis/releases) rather than assuming every successful debug build creates a signed release.

### Build and verify from source

**Prerequisites:** JDK 17, Android SDK Platform **37.1**, Android SDK Build Tools **36.0.0**, Python 3.12, and Node.js 22.

```bash
git clone https://github.com/andreipath26/zalmoxis.git
cd zalmoxis/android
./gradlew testDebugUnitTest assembleDebug --no-daemon
```

Output: `android/app/build/outputs/apk/debug/app-debug.apk` (relative to the repository root).

Verify ledgers, Python memory tests, golden benchmarks, and evidence gates from the repository root:

```bash
node scripts/validate-roadmap-ledger.mjs && node scripts/validate-execution-ledger.mjs
python3 -m unittest discover -s core/memory/tests -p "test_*.py"
python3 -m unittest tests/benchmark_recall.py
python3 scripts/zalmoxis_evidence_gate.py --json
```

Install on a connected test device with Android Debug Bridge:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The `adb` command above is run from the `android/` directory. Use the device manufacturer's installation and developer-mode guidance where applicable.

## Connect other AI agents

Zalmoxis supports **two independently operated MCP connection paths**. They serve different purposes, and neither is a substitute for authorization.

### 1. Local MCP server — on your phone

Inside the Android app, open **Workspace → Agent Bridge → Start local server**.

| Setting | Value |
| --- | --- |
| Transport | MCP Streamable HTTP, via the [official Kotlin MCP SDK](https://github.com/modelcontextprotocol/kotlin-sdk) and Ktor |
| Local endpoint | `http://127.0.0.1:8765/mcp` |
| Network binding | `127.0.0.1` (phone loopback only) |
| Authentication | Locally generated bearer token; reveal or copy it from the Agent Bridge screen |
| Tools | `status`, `submit_task`, `read_reply`, `clip_web_item` |
| Execution model | Incoming tasks and clipped URLs wait for explicit user review and response |

The local server runs as a user-started Android foreground service with a visible notification. The Android UI also provides reply drafting using the on-device model, subject to user review. **The local server does not require a Cloudflare account or a model API key.**

**Important:** `127.0.0.1` is reachable from the phone itself, not from ChatGPT or another service somewhere on the internet. A localhost MCP server does not, by itself, create a remote connection. Do not publish the bearer token in screenshots, issues, logs, or messages.

### 2. Internet-hosted MCP bridge — optional

The repository also contains the hosted implementation:

- [MCP resource server](bridge/mcp-server/) using the MCP TypeScript SDK, Cloudflare Agents and OAuth resource authorization.
- [OAuth authorization service](bridge/auth-server/) using Cloudflare Access identity and user consent.
- [Cloudflare D1 schema](bridge/migrations/) for paired message queues.
- [Android hosted bridge client](android/app/src/main/kotlin/com/zalmoxis/app/AgentBridgeClient.kt) with secure device-token storage.
- [Deployment and security guide](bridge/README.md) and [DeepSeek Harness notes](bridge/deepseek/README.md).

The intended hosted workflow is: deploy the OAuth/MCP Workers, authorize a compatible MCP client, generate a short-lived pairing code, then pair the phone in **Workspace → Agent Bridge**. Agent requests are queued for user approval, and replies can be collected through the provider's MCP connection.

**Hosted availability is not guaranteed by the source repository.** Cloudflare resources, domain/Access configuration, account authorization and live connection tests must be completed by the deployer. No hosted instance is advertised as already operational.

### 3. Using both

The Agent Bridge interface can show **Off**, **Local**, **Hosted**, or **Hybrid**, depending on which services are active. Today, **Hybrid means the local server and hosted client can operate at the same time**; it does not yet provide automatic task forwarding, seamless failover, or unified encrypted routing. A direct secure tunnel from the phone to the internet is planned, not shipped.

### No model API key ≠ no account requirements

On-device inference does not require a commercial inference API key. The bridge is designed to work with compatible account-authenticated MCP clients, including DeepSeek Harness integrations, without embedding their model API keys in Zalmoxis. External clients may nevertheless require **their own account, product-plan capability, OAuth consent or hosting credentials**, and integration support depends on the provider. Do not assume that a consumer chat session can be contacted or awakened automatically.

## Privacy and security

**Local by default** describes the inference and personal storage design; it does not mean every feature is offline:

- Model downloads contact the model host (including Hugging Face for catalog assets).
- Research searches public GitHub endpoints or public HTTPS articles/RSS **only when initiated**, and enforces `EgressGuardPolicy` SSRF checks + `PromptInjectionSanitizer`.
- Hosted Agent Bridge messages leave the device over HTTPS when that mode is used.
- **The current hosted D1 queue stores message bodies as plaintext until expiry. Do not send sensitive personal data or private Knowledge through it.** `FederationSyncClient.buildEncryptedDeltaEnvelope` provides AES-256-GCM delta packaging for sync payloads, while full hosted relay E2E deployment remains an integration step.
- The local MCP server listens on loopback and still requires a bearer token; other phone apps can potentially reach localhost.
- The app does not silently grant third-party agent messages access to Android controls or the Knowledge database.
- On-device model availability, Android permissions and background service behavior depend on the handset and OS configuration.

For threat assumptions and planned mitigations, see the [threat model](THREAT-MODEL.md).

## Architecture

```text
                          ZALMOXIS Android
 ┌────────────────────────────────────────────────────────────┐
 │  Today · Chat · Voice · Models · Knowledge · Workspace     │
 │                                                            │
 │  On-device LiteRT-LM + Air   App-private SQLite/FTS5/Graph │
 │  HDC/Ternary Fast-Paths      + Egress/Taint/Audit Guards   │
 │              │                            │                │
 │              └──────── User review / approval ────────────┤
 │                                            │               │
 │  Local MCP server (127.0.0.1) ◄────────────┤               │
 │  Hosted bridge client ─────────────────────┘               │
 └────────────────────────────────────────────────────────────┘
                          │ optional HTTPS
                          ▼
            Hosted MCP + OAuth + message queue
                          │
                          ▼
              Compatible external MCP clients
```

| Component | Technology |
| --- | --- |
| Android app | Kotlin, Jetpack Compose, Material 3, Quick Settings `TileService` |
| Local model runtime | Google AI Edge LiteRT-LM (`ModelProvisioningManager`), fail-closed `KilnLlamaCppRuntime` |
| Cognitive & Air primitives | 10k-bit HDC `HyperVector`, 2-bit `PackedTernaryWeights`, symbolic/temporal/causal engines |
| Local memory & ingestion | SQLite + FTS5 + recursive CTE graph, Office/EPUB/Takeout/RSS/ICS/VCF/Safe-ZIP parsers |
| Local MCP server | Official Kotlin MCP SDK, Ktor CIO, Android foreground service |
| Hosted bridge | TypeScript MCP SDK, Cloudflare Workers/Agents, OAuth, D1 |
| Companion & headless | Offline PWA (`pwa/`), WebExtension clipper (`clipper/`), Python headless server (`server/`) |
| Build, OTA & CI | Gradle, GitHub Actions (Android, Bridge, Ledgers, CycloneDX SBOM), `ota/verify_ota.py` |

## Project status and direction

This repository tracks implementation and validation separately. **A feature present in source is not automatically considered deployed, tested on real devices, or safe for unrestricted external access.**

**Implemented in source:** Today/Commitments/Focus planner, 1-tap Required Models Bundle provisioning, Air-adapted HDC/ternary/symbolic/evidence-gate primitives, 15+ knowledge ingestion formats, security hardening (`EgressGuardPolicy`, `LocalSecretsVault`, `PromptInjectionSanitizer`, `PrivacyScorecard`), embedded local MCP server, hosted OAuth/MCP bridge modules, PWA workbench, browser clipper, headless Docker CLI, and full unit/ledger/SBOM CI checks.

**Still requiring external hardware/credentials/deployment:** Bundled `libllama.so` (ARM64 NDK) and ONNX voice/embedding weights, physical Snapdragon/Wear OS device benchmarks, live Cloudflare/OAuth/Gmail/messaging deployments, and persistent Play Store / F-Droid release signing keys.

For the full development plan and acceptance criteria, read the [master roadmap](ROADMAP.md) and [project state](PROJECT-STATE.md).

## Repository guide

| Path | Purpose |
| --- | --- |
| [`android/`](android/) | Android application, Air cognitive port, expansion modules, ingestion parsers, and local MCP server |
| [`core/`](core/) | Python memory core and unit tests (`core/memory/tests/`) |
| [`bridge/`](bridge/) | Hosted MCP bridge, OAuth services, schema and deployment documentation |
| [`pwa/`](pwa/) | Offline-capable Browser Workbench PWA |
| [`clipper/`](clipper/) | WebExtension browser clipper (`manifest.json`, `popup.js`) |
| [`server/`](server/) | Headless self-hosted Python CLI & `Dockerfile` |
| [`ota/`](ota/) | Staged OTA verification & rollout bucketing (`verify_ota.py`) |
| [`metadata/`](metadata/) | F-Droid / Play Store reproducible build metadata |
| [`scripts/`](scripts/) | Roadmap/execution ledger validators & `zalmoxis_evidence_gate.py` |
| [`tests/`](tests/) | Golden recall & commitment extraction benchmark (`benchmark_recall.py`) |
| [`docs/assets/`](docs/assets/) | UI design illustrations and project assets |
| [`ROADMAP.md`](ROADMAP.md) | Master roadmap & 415-requirement ledger |
| [`PROJECT-STATE.md`](PROJECT-STATE.md) | Authoritative resume-from-cold project state |
| [`THREAT-MODEL.md`](THREAT-MODEL.md) | Security and trust boundaries |
| [`RECOVERY-PLAN.md`](RECOVERY-PLAN.md) | Recovery and continuity plan |
| [`KILL-CRITERIA.md`](KILL-CRITERIA.md) | Criteria for reconsidering or stopping an approach |

## Contributing and feedback

Zalmoxis is in active development. Bug reports and technical feedback are welcome through [GitHub Issues](https://github.com/andreipath26/zalmoxis/issues). Useful reports include the Android version, device model, affected screen or feature, reproduction steps and a sanitized log. **Never include local MCP bearer tokens, account credentials or personal Knowledge contents.**

Before contributing code, review the roadmap and project security boundaries. New integrations should preserve local-first defaults, explicit user consent and separation between untrusted model output and privileged device actions.

## Licensing

**Component-specific licensing.** See [LICENSE](LICENSE), [LICENSE-SCOPE.md](LICENSE-SCOPE.md), and [third-party notices](THIRD_PARTY_NOTICES.md). Newly designated community material uses Apache 2.0; other original material is reserved unless separately licensed. Prior grants and upstream licenses remain effective. Commercial and consumer agreements are drafts pending clearance. Public visibility alone does not authorize redistribution of reserved code.

---

<div align="center">

**Zalmoxis is being built to make personal AI useful without giving up control of the device or your data.**

[View the roadmap](ROADMAP.md) · [Report an issue](https://github.com/andreipath26/zalmoxis/issues) · [See build results](https://github.com/andreipath26/zalmoxis/actions)

</div>
