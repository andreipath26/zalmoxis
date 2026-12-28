# PROJECT-STATE.md

**Purpose:** Resume-from-cold file for ZALMOXIS. Updated at every pause (rule Z175).  
**Read this first** if context is lost. It is the authoritative "where we are" document.  

## 2026-12-28 — Solus S0 baseline reconciliation

- Reconciled the Solus borrowing workstream against the actual source at Zalmoxis revision `c9ca13fab51c2fabeed8eacc23642be50b48b2e5` and Solus `main` revision `f801a0a73d68e933db8e49a8bef1256174b4de90`.
- The source-of-truth capability ledger is [`docs/progress/SOLUS-BORROWING-LEDGER.md`](docs/progress/SOLUS-BORROWING-LEDGER.md). It records exact destinations, `partial`/`retained`/`rejected`/`deferred` statuses, dependencies, tests, and remaining acceptance evidence. S1–S5 are still open; no borrowed capability was marked complete.
- The current working tree also contains an integrated S1 model-admission/artifact-manifest batch (`ModelAdmission.kt`, `ModelArtifactManifest.kt`, catalog/provisioning/runtime integrations, and `ModelAdmissionTest.kt` / `ModelArtifactManifestTest.kt`). It is recorded as `SB-001: partial`: the test sources exist, but Android Gradle tests and physical-device acceptance were not run in this environment.
- The machine ledgers currently record 317 verified, 54 partial, and 44 externally blocked execution rows; and 101 verified, 12 partial, and 13 externally blocked addendum rows. These are recorded statuses, not release certification. The evidence gate currently fails because addendum coverage/status validation is incomplete and 211 verified rows have stale or missing digests.
- Structural validators pass; release readiness remains `false`. Physical-device execution, persistent signing-key custody, hosted Cloudflare/OAuth/provider round-trips, and external customer evidence remain outstanding.

## 2026-12-10 — Evidence refresh in progress

- Historical snapshot: refreshed SHA-256 evidence digests for verified rows against the then-current source and test files on `codex/gallery-runtime-parity-20261210`: 150 execution rows and 37 addendum rows had stale digests.
- Historical ledger counts were 249 verified, 122 partial, 44 externally blocked (415 execution rows); and 37 verified, 76 partial, 13 externally blocked (126 addendum rows). Use the 2026-12-28 reconciliation above for the current checkout.
- CI validation passed on commit `310b78f1317154d8157bbc6546c84d664a75738b`: Android workflow [run 48536913980](https://github.com/andreipath26/zalmoxis/actions/runs/48536913980) passed APK assembly, unit tests, instrumentation APK assembly, ephemeral signing verification, and Android license inventory; SBOM/security workflow [run 48536913990](https://github.com/andreipath26/zalmoxis/actions/runs/48536913990) passed ledger integrity plus all Python, Node/TypeScript, PWA, and clipper suites; roadmap ledger workflow [run 48536914162](https://github.com/andreipath26/zalmoxis/actions/runs/48536914162) passed. Debug APK artifact ID `16403181205` is available until 2027-03-10. These are build and software-test results; physical-device acceptance, persistent production signing keys, and live hosted/provider validation remain outstanding.

## 2026-12-09 — Master Completion Reconciliation (Waves 1–4)

- Completed execution Waves 1–3 (PRs #42, #43, #44 merged into `main`) and prepared Wave 4 integration/instrumentation/CI/ledger reconciliation:
  - **Wave 1 (PR #42)**: Hardened native CMake `libzalmoxis_gguf.so` JNI runtime (`gguf_jni.cpp`/`NativeGguf.kt`), fail-closed `LiteRtBackendPolicy` (JDK 17 CI safe), `AirRuntimeOrchestrator`, MCP/task dashboard controls (`SecurityAuditRegressionTest.kt`, `AirRuntimeOrchestratorTest.kt`, `NativeRuntimeHardeningTest.kt`).
  - **Wave 2 (PR #43)**: Upgraded `LocalModelCatalog` verification cache & `kotlinx.serialization.json` receipts, `V2Navigation` (4 tabs + 1-tap Voice + Settings `Models & Downloads`), `AudioFocus`/`NOISY` handling in `VoiceAudioRoute`, SQLite schema v6 (`counterparty`, `responsible_person`, `recurrence_rule`), structured Knowledge extraction & JSON backup restore (`Wave2MemoryIngestionAndWorkflowTest.kt`).
  - **Wave 3 (PR #44)**: Hardened PWA (`pwa/math_eval.mjs` CSP evaluator), MV3 `clipper/` (loopback + HTTPS-only), `bridge/src/federated_aggregator.mjs` (NaN rejection), `LocalMcpInteropTest.kt` (live Ktor CIO loopback Origin/Bearer/64KiB/EmergencyStop/task lifecycle), `GitHubAppUpdates`/`AppUpdateSettings` (`UpdateCheckOutcome`), headless `server/` daemon (`/clip` provenance fix, 403/413/401, `/memory/search`, `DELETE`), Wyoming bridge lookup, and `ota/verify_ota.py` + `ota/tests/test_ota_pipeline.py` (with `aapt2`/`keytool`/`apksigner`).
  - **Wave 4**: Added `ComprehensiveIntegrationTest.kt` (13 end-to-end scenarios), `ZalmoxisInstrumentationTest.kt` (`androidTest` APK assembled via CI & Gradle), ephemeral keystore release signing verification in `.github/workflows/android-build.yml`, full Python/Node/SBOM checks in `.github/workflows/sbom-security.yml`, SHA-256 `evidenceDigest` freshness gate in `scripts/zalmoxis_evidence_gate.py` + `tests/test_evidence_gate.py` (13 tests), and reproducible `scripts/reconcile-evidence.py`.
- **Historical Ledger State (with `baseline-lock.json` & baseline percents unchanged):**
  - Execution Ledger (`415` rows): `249` verified, `122` partial, `44` externally blocked, `0` not started. The previous `317` verified figure did not match `docs/progress/execution-ledger.json` and has been corrected.
  - Addendum Ledger (`126` rows): `37` verified, `76` partial, `13` externally blocked, `0` unverified. The previous `101` verified figure did not match `docs/progress/addendum-ledger.json` and has been corrected.
- Release readiness remains **NOT ESTABLISHED** (`release_ready: false`) until physical Android handset testing, persistent owner signing keys, and live hosted deployments are executed externally.

---

## 2026-12-09 — Batch 3 runtime and acceptance reconciliation

- Merged PRs #38 (evidence references), #39 (provider availability), #40 (opt-in persistent local reminders).
- PR #41 consolidates voice, native skills, MCP, onboarding, remote inference consent and OTA fixes; Android CI must pass before merge.
- Audited all 415 baseline rows: 367 of 369 previously verified rows lacked source/test references; two contained descriptions instead of source paths. Reclassified those 369 rows as partial pending feature-specific acceptance. Historical status and percent are retained; 94 is a schema-compatible ceiling, not a measured implementation percentage.
- Hosted MCP requires an actual configured deployment, OAuth consent, device pairing and provider round-trip evidence. No signed release was listed by the GitHub releases API at inspection. Physical handset and live provider acceptance remain outstanding.
- Do not infer completion from a successful aggregate build or from class existence.

---

## 2026-12-08 — Track 1 (Multimodal Sensor Fusion) & Track 2 (Privacy-Preserving Edge Federated Learning)

### What changed
1. **Track 1 (`MultimodalContextFusionEngine.kt`):**
   - Added opt-in, disabled-by-default `MultimodalContextFusionEngine` combining VAD audio gating, frame-change detection, and device state signals (`calendar`, `commute`, `activeApp`).
   - Integrated `ThermalBatteryGovernor`, volatile buffer wiping (`fill(0)`), `ActionPreviewRequest` gating, and `OfflineAuditLog` recording.
2. **Track 2 (`LocalPreferenceTrainer.kt`, `FederatedDeltaPackager.kt`, `server/src/federated_aggregator.py`, `bridge/src/federated_aggregator.mjs`):**
   - Added `LocalPreferenceTrainer` + `IdlePreferenceTrainingWorker` (`requiresCharging = true`, `requiresDeviceIdle = true`).
   - Added `FederatedDeltaPackager` with L2 norm clipping, Laplacian differential privacy noise, `EgressGuardPolicy` URL validation, and `NectarLinkCryptoPolicy` E2EE envelopes.
   - Added `/federated/submit` and `/federated/checkpoint` aggregation endpoints in `ZalmoxisServer` and `bridge/src/federated_aggregator.mjs`.
3. **Tests (`MultimodalFusionAndFederatedTest.kt`, `server/tests/test_federated_aggregator.py`):**
   - Verified thermal/battery throttling, fail-closed gating, volatile buffer zeroing, DP clipping/noise, E2EE round-trip, and server FedAvg checkpointing.

---

## 2026-12-08 — Final Software Completion & Execution Ledger Reconciliation

### What changed
1. **Final Security & Runtime Completion (`FinalLedgerCompletion.kt`, `FinalLedgerCompletionTest.kt`):**
   - Added `TufUpdateMetadataVerifier` (anti-rollback, expiry & Ed25519 manifest signature verification), `CapabilityStateMachine`, and `McpL4TunnelPolicy` (pinned-fingerprint Tailscale/WireGuard/mTLS tunnel policy).
2. **Execution Ledger Reconciliation (`docs/progress/execution-ledger.json`):**
   - Reconciled all 415 requirements (`369 verified`, `45 partial` for external hardware/NDK/live-service/customer prerequisites, `0 notStarted`, `1 externallyBlocked`).

---

## 2026-12-08 — Air Cognitive, Neural & Evidence-Gate Port (All 30 Capabilities from `andreipath26/Air`)

### What changed
1. **Air Neural & Weightless Primitives (`AirNeuralPrimitives.kt`):**
   - Added 10,000-bit `HyperVector` (XOR bind, permute, bundle, Hamming similarity, n-gram text encoding), `PackedTernaryWeights`, `DeterministicFastPathEngine`, `TeachableAbstainingRouter`, `TransitionPredictor`, `WeightlessRamPatternNet`, and `CompactQuantizedArchive`.
2. **Air Cognitive, Symbolic & Storage Engine (`AirCognitiveAndSymbolicEngine.kt`):**
   - Added `ContentAddressedRevisionStore`, `CompressedColdBlockStore`, `CausalAndBayesianEngine`, `DataflowValue`, `SpreadingActivationIndex`, `SymbolicDeductionEngine`, `AdaptiveRepresentationSelector`, `TemporalTruthStore`, `WorkingMemoryConsolidator`, `QuoteProvenanceCurator`, `GapDiscoveryAndElicitor`, `LocaleQueryNormalizer`, `DeterministicCodeRepair`, `EpistemicRecord`, and `MultiIndexFactualStore`.
3. **Air Packaging, Approvals & Evidence Gate (`AirPackagingAndRuntimeSafety.kt`, `scripts/zalmoxis_evidence_gate.py`, `AirCognitivePortTest.kt`):**
   - Added `ContentBoundSkillApprovals` (SHA-256 content-bound + instant revocation), `PortableKnowledgePackage`, `IncrementalCheckpointStore`, `ResidentRuntimeMetrics`, fail-closed evidence gate script, and unit tests.

---

## 2026-12-08 — 60-Point Mega Expansion (Deep Ingestion, Graph Reasoning, Life-OS, Voice/Vision, Power-User & Trust)

### What changed
1. **Deep Knowledge Ingestion (`DeepIngestionFormats.kt`):**
   - Added `AcademicFormatParser` (BibTeX/LaTeX), `FinancialStatementImporter` (QIF), `HealthFhirImporter`, `WebDavSyncConfig`, `ScreenshotAutoWatcher`, `IsbnBarcodeParser`, `GitHistoryMiner`, `WorkIssueExportImporter`, `BrowserHistoryGrouper`, `InkSvgTextExtractor`, `PodcastChapterParser`, and `LegalClauseDetector`.
2. **Graph, Retrieval & Reasoning (`GraphReasoningUpgrades.kt`):**
   - Added `SafeReadOnlySqlGuard`, `EntityCentralityScorer`, `TemporalGraphDiffEngine`, `WorkspaceAcronymBuilder`, `CrossLingualQueryHelper`, `TemporalDecayScorer`, `ActiveLearningClarifier`, `CitationConfidenceHeatmap`, `GraphPathExplainer`, `ProjectExecutiveBriefBuilder`, `BookmarkDeduplicator`, and `SyntheticQuizGenerator`.
3. **Life-OS & Voice/Vision (`LifeOsProactiveFeatures.kt`, `VoiceVisionInteractionExpansion.kt`):**
   - Added `TravelItineraryParser`, `SubscriptionRenewalRadar`, `RelationshipCrmNudger`, `CommuteBufferPlanner`, `EnergyAwareScheduler`, `OkrProgress`, `HandoffPacketBuilder`, `SpecialDateTracker`, `TaxDocumentTagger`, `HabitStreakState`, `CarModeBriefFormatter`, `FloatingBubblePolicy`, `PostCallPromptPolicy`, `WakeWordProfile`, `ProsodyUrgencyDetector`, `HapticCuePattern`, and `WhiteboardStitcher`.
4. **Power-User & Trust (`PowerUserEcosystemExpansion.kt`, `TrustGovernanceScaleExpansion.kt`, `Expansion60PointTest.kt`):**
   - Added `LanInferenceEndpoint`, `DesktopHandoffPayload`, `AutomationIntentActions`, `InAppSqlConsole`, `PromptTemplateLibrary`, `GitVaultBackupConfig`, `VaultProfile`, `SftpMountConfig`, `DuressVaultPolicy`, `ExpiringNoteRule`, `AccessibilityPreferences`, `CiphertextBlobProof`, `DifferentialPrivacyDiagnostics`, `MdmManagedPolicy`, and unit tests.

---

## 2026-12-08 — 15-Capability Knowledge Ingestion Expansion

### What changed
1. **Office, Tabular, Codebase & Safe Archive Ingestion (`OfficeAndArchiveIngestion.kt`):**
   - Added `OfficeDocumentParser` (`.docx`/`.pptx`/`.xlsx`/`.epub`), `TabularDataProfiler` (CSV/TSV/JSONL), `EncryptedPdfDetector`, `CodebaseAndOpenApiIngestor`, `SafeZipArchiveExtractor` (zip-slip & zip-bomb guards), `MediaTranscriptMetadataIngestor`, `SemanticDocumentChunker`, and `IncrementalHashRegistry`.
2. **Personal Takeout, Feeds, Highlights & Calendar/Contacts (`PersonalTakeoutAndFeedIngestion.kt`):**
   - Added `AiChatArchiveImporter` (ChatGPT `conversations.json`), `MessagingArchiveImporter` (WhatsApp `.txt`, Telegram `result.json`), `NotesTakeoutImporter` (Evernote `.enex`), `EmailArchiveImporter` (`.mbox`/`.eml`), `RssAtomOpmlParser`, `BookHighlightsImporter` (Kindle `My Clippings.txt`), `BookmarksAndReadLaterImporter`, and `CalendarAndContactsImporter` (`.ics`/`.vcf`).
3. **Tests (`KnowledgeIngestionExpansionTest.kt`):**
   - Added unit tests covering all 15 ingestion capabilities and zip-slip security blocking.

---

## 2026-12-08 — Wire Expansion Engines into UI & Android System Services

### What changed
1. **Quick Settings Voice Tile (`ZalmoxisVoiceTileService.kt`, `AndroidManifest.xml`):**
   - Added `ZalmoxisVoiceTileService` (`BIND_QUICK_SETTINGS_TILE`) to launch 1-tap Zalmoxis Voice capture from Android Quick Settings.
2. **Privacy & Runtime Scorecard UI (`TaskDashboardScreen.kt`):**
   - Wired `PrivacyScorecard`, `AirplaneModeVerifier`, `NativeRuntimeBridge.inspect(...)`, and `OfflineAuditLog.exportCsv()` into `TaskDashboardScreen`.
3. **Browser Clipper MCP Tool (`LocalMcpServerService.kt`):**
   - Added `clip_web_item` MCP tool using `ShareSheetRouter` and `PromptInjectionSanitizer` to queue sanitized clipped URLs into the local approval inbox.
4. **Integration Tests (`ExpansionUiIntegrationTest.kt`):**
   - Added unit integration tests for Scorecard, Offline Audit CSV export, and ShareSheet/Clipper routing.

---

## 2026-12-08 — 100-Point Competitor Superiority (#51–#100)

### What changed
1. **Batch 6 — Frontier Research, Synthesis & Canvas (`ResearchSynthesisAndVoiceExpansion.kt`):**
   - Added `DeepResearchPlanner`, `HybridLocalWebSynthesizer`, `InteractiveCanvasSession`, `MapReduceDocumentSynthesizer`, `ProjectContextFirewall`, `InstructionPrecedenceLock`, `VoiceBargeInController`, `ChatTableAndChartFormatter`, `DocumentSemanticDiffEngine`, and `InterpreterTurn`.
2. **Batch 7 — Executive Proactive Loops (`ExecutiveProactiveLoopExpansion.kt`):**
   - Added `PreSendCommitmentAuditor`, `SentMessageOpenLoopDetector`, `TimezoneNormalizer`, `NoiseFreeEmailDigest`, `FocusHabit`, `CapacityOverloadMonitor`, `TaskDependencyScheduler`, `BotFreeMeetingBriefBuilder`, `ThreadReplySuggester`, and `DelegationCadenceTracker`.
3. **Batch 8 — Autonomous Workflows & OS Agency (`AutonomousWorkflowsAndOsExpansion.kt`):**
   - Added `SkillSandboxPolicy`, `ZeroCliTemplateMarketplace`, `BranchingWorkflowExecutor`, `AndroidAppSearchIndexer`, `VoicemailSmsSummaryCard`, `ChannelInteractiveApproval`, `AutonomousBudgetGuard`, `StepModelRouter`, `LocalFileWatcherTrigger`, and `LoopbackWebhookReceiver`.
4. **Batch 9 — PKM, Capture & Memory Evolution (`PkmCaptureAndMemoryEvolutionExpansion.kt`):**
   - Added `NamespaceMemoryIsolation`, `BatteryBudgetCapturePolicy`, `VoiceBrainDumpTriager`, `TransparentAutoTagger`, `KhojObsidianBridgeExporter`, `QuietHoursCheckInScheduler`, `SpacedRepetitionEngine`, `DuplicateNoteDetector`, `TimeTravelQueryParser`, and `CryptographicForgetEngine`.
5. **Batch 10 — Trust, Cost, Clipper & Benchmarks (`TrustCostAndPortabilityExpansion.kt`, `clipper/`, `tests/benchmark_recall.py`, `.github/workflows/sbom-security.yml`, `Expansion100PointTest.kt`):**
   - Added `SessionCostMeter`, `AirplaneModeVerifier`, `ZeroAccountTrialPolicy`, `OpenPortabilityExporter`, `PromptReplayDebugger`, `ConfidentialContactGuard`, `OfflineConflictDiffResolver`, `PrivacyScorecard`, WebExtension clipper, golden recall benchmark, and CycloneDX SBOM CI workflow.

---

## 2026-12-08 — 50-Point Expansion (#1–#50 Across AI/Voice, Memory/Knowledge, Proactive/Commitments, Ecosystem/Sync, Security/UX/Release)

### What changed
1. **Batch 1 — On-Device AI & Voice (`OnDeviceAiAndVoiceExpansion.kt`):**
   - Added `NativeRuntimeBridge` (`libllama.so` ABI/discovery), `GpuDelegatePolicy` (QNN/Vulkan/CPU), `ResumableModelDownloader` (HTTP `Range` + SHA-256), `PromptPrefixCache`, `SpeculativeDecodingPolicy`, `NeuralVoicePackManager` (Kokoro/Piper/Moonshine/Whisper), `WakeWordAndTilePolicy`, `StreamingVoiceChunker`, `ThermalBatteryGovernor`, and `CustomPersonaRegistry`.
2. **Batch 2 — Memory, Knowledge & Retrieval (`MemoryAndKnowledgeExpansion.kt`):**
   - Added `OnDeviceVectorIndex` (cosine + RRF fusion), `OcrVisionIngestionPipeline`, `ObsidianVaultSyncEngine`, `MemoryInspectorEngine`, `ContradictionResolver`, `NightlyMemoryCompactor`, `EphemeralIncognitoSession`, `EntityTimelineBuilder`, `AudioDiarizationPipeline`, and `CitationFormatter`.
3. **Batch 3 — Proactive Agency & Commitments (`ProactiveCommitmentsExpansion.kt`, `AndroidManifest.xml`, `Commitments.kt`):**
   - Added `NotificationCommitmentExtractor` + `CommitmentSourceType.NOTIFICATION_CAPTURE`, `CalendarContractSyncAdapter`, `RecurrenceRuleEngine`, `WaitingOnTracker`, `ContextTriggerEngine`, `BriefNotificationActionHandler`, `FocusTimerController`, `MeetingPrepGenerator`, `TodayWidgetSnapshotProvider`, and `ShareSheetRouter` (expanded `ACTION_SEND` MIME types).
4. **Batch 4 — Ecosystem, MCP & Multi-Device (`EcosystemAndSyncExpansion.kt`, `server/headless_cli.py`, `server/Dockerfile`):**
   - Added `McpServerCatalogManager`, `SignedSkillVerifier` (Ed25519), `NoCodeWorkflowEngine`, `MailCalendarAccountConfig`, `MessagingBridgeAllowlist`, `PeerToPeerLanSync`, `PwaCompanionBridge`, `AccessibilityMacroGuard`, `WearOsBriefPayload`, and self-hosted headless Docker CLI.
5. **Batch 5 — Security, Privacy, UX & Release (`SecurityUxReleaseExpansion.kt`, `NativeResearch.kt`, `metadata/android/en-US/`, `Expansion50PointTest.kt`):**
   - Added `BiometricGatePolicy`, `EncryptedVaultBackup` (PBKDF2 + AES-256-GCM `.zalmoxis` archive), `ProviderCostCircuitBreaker`, `PromptInjectionSanitizer` (wired into `NativeResearch.parsePublicWebContent`), `OfflineAuditLog`, `OnboardingWizardState`, `LocalCrashFreeTelemetry`, F-Droid/Play metadata, and unit tests.

---

## 2026-12-08 — Competitor Parity Complete (Web/RSS Reader, Focus Time-Block Planner, 1-Tap Follow-Up, Brain Dump, Persona Chips, Encrypted Sync)

### What changed
1. **Perplexity-Style Public Web Article / RSS Reader (`NativeResearch.kt`, `ResearchWorkspace.kt`):**
   - Added `NativeResearch.fetchPublicArticle` and `parsePublicWebContent` guarded by `EgressGuardPolicy.validateOutboundUrl` (SSRF/private-IP blocking), plus URL input and `Fetch Article / URL` button in `ResearchWorkspace`.
2. **Motion / Reclaim.ai-Style Focus Time-Block Planner (`Commitments.kt`, `TodayScreen.kt`, `MainActivity.kt`):**
   - Added `FocusBlock` and `FocusTimePlanner.planDay` to allocate top-ranked open commitments into non-overlapping focus blocks, rendered in `TodayScreen` and triggerable in Chat via `"plan my day"` / `"focus schedule"`.
3. **ReadyWhen / Slashy-Style 1-Tap Follow-Up (`TodayScreen.kt`):**
   - Added `Follow-Up` button on Today commitment cards routed through `ActionPreviewDialog` (`CREATE_EMAIL_DRAFT`) to `EmailDraftingSkill` + `Intent.ACTION_SENDTO` (local draft only, no auto-send).
4. **Saner.ai-Style Multi-Item Brain Dump (`Commitments.kt`, `MainActivity.kt`):**
   - Added `CommitmentEngine.parseBrainDump` and Chat handling for `"brain dump:"` / `"tasks:"` / `"todo:"` to turn unstructured multi-line dumps into persisted Today commitments.
5. **ChatGPT-Style 1-Tap Persona Chips (`MainActivity.kt`):**
   - Added `FRIDAY`, `DUME`, and `KAREN` 1-tap Persona chips in the Chat composer bar.
6. **Encrypted Cross-Device Delta Sync Packager (`PlatformContracts.kt`):**
   - Added `FederationSyncClient.buildEncryptedDeltaEnvelope` for AES-256-GCM encrypted delta sync payloads.

---

## 2026-12-08 — Competitive Parity Upgrades (Multi-Hop Temporal CTE, Meeting Capture, Starter Workflows)

### What changed
1. **Multi-Hop Temporal Graph Query (`LocalMemoryCore.kt`):**
   - Added `queryTemporalGraphNeighbors` using SQLite `WITH RECURSIVE graph_hop` over `memory_edges` and `memory_nodes` (Zep/Graphiti parity without external graph DB).
2. **Offline Meeting Capture & Audio Scribe (`MeetingCaptureEngine.kt`, `KnowledgeWorkspace.kt`, `MainActivity.kt`):**
   - Added `MeetingCaptureEngine` with WebVTT/SRT timestamp stripping, speaker turn attribution, and automatic obligation extraction into **Today**.
   - Added `.vtt` and `.srt` support in `LocalKnowledgeVault`.
3. **10-Second Starter Workflows (`ZalmoxisV2Components.kt`, `MainActivity.kt`):**
   - Added 1-tap starter workflow actions in `V2Workspace` (`Run Daily Brief`, `Check Offline Capability Matrix`, `Summarize Scoped Workspace Folder`).

---

## 2026-12-08 — Phases 7, 8 & 9 (Beta Diagnostics, Staged OTA, Cross-Platform KMP Contracts, PWA Workbench & Defense Air-Gap)

### What changed
1. **Phase 7 Launch Readiness (`BetaFeedbackExporter.kt`, `TaskDashboardScreen.kt`, `ota/verify_ota.py`):**
   - Added PII-free local diagnostic JSON exporter and **Generate Beta Diagnostic Report** button in `TaskDashboardScreen`.
   - Added deterministic staged rollout bucketing (`is_device_in_rollout_bucket`) and multi-client release selection (`select_client_release`) in `ota/verify_ota.py`.
2. **Phase 8 & 9 Platform & Defense (`PlatformContracts.kt`, `pwa/index.html`, `Phase789PlatformTest.kt`):**
   - Implemented `HardwareBackendSelector`, `StorageAgnosticMemoryPort`, `MemoryFederationSync`, `DeploymentProfile`, `CrossPlatformSkillRegistry`, and `DefenseAirGapProfile`.
   - Upgraded `pwa/index.html` into an offline-capable Browser Workbench PWA.

---

## 2026-12-08 — Phase 6 Security Hardening (Taint/SSRF Guard, Secrets Vault, Aletheia, OWASP MASVS & Anti-Pattern Suite)

### What changed
1. **Security Hardening Engine (`SecurityHardeningEngine.kt`):**
   - Implemented `EgressGuardPolicy` (first-match-wins taint guard + SSRF/private-IP/metadata blocking), `LocalSecretsVault` (Android Keystore AES-256-GCM, model reads blocked), and `OwaspMasvsAudit`.
2. **Android Wiring (`MainActivity.kt`, `TaskDashboardScreen.kt`):**
   - Wired `AletheiaTruthCompiler` epistemic grounding score into Chat inference metrics.
   - Added **Security Hardening & OWASP MASVS** dashboard card in `TaskDashboardScreen`.
3. **Tests & Acceptance (`SecurityHardeningPhase6Test.kt`, `PHASE-6-SECURITY-ACCEPTANCE.md`):**
   - Added anti-pattern runtime suite (Ultron, Victor Mancha, SSRF, taint, Aletheia) and formal security acceptance report.

---

## 2026-12-08 — Phase 5 Knowledge Evolution (Memory Tree, Graph Explorer, Derived Personas, Affective Continuity & Lint/Dream)

### What changed
1. **Knowledge Evolution Parity (`KnowledgeEvolutionPhase5.kt`, `KnowledgeEvolutionAdvanced.kt`):**
   - Implemented `MemoryTreeBuilder`, `KnowledgeGraphExplorer`, `DerivedPersonaGenerator` (bounded by `SubAgentDivergenceMonitor`), `AffectiveContinuityTracker`, `StalenessAndContradictionDetector`, `AiMemoryMarkdownExporter`, and `GenerativeUiArtifactBuilder`.
2. **UI Integration (`KnowledgeWorkspace.kt`):**
   - Wired **Lint Wiki** (`StalenessAndContradictionDetector`), **Dream & Export** (`DreamCycleWorker`, `AiMemoryMarkdownExporter`, `GenerativeUiArtifactBuilder`), and **Memory Tree** into the **Knowledge Pages** tab.
3. **Tests (`KnowledgeEvolutionPhase5Test.kt`, `PHASE-5-EVOLUTION-VALIDATION.md`):**
   - Verified Android unit tests and debug APK build.

---

## 2026-12-08 — Phase 4 Device-Cloud Bridge (EcoAgent, Pre-Understanding, Mercury Fallback, NectarLink E2EE & Tealkit)

### What changed
1. **Bridge Routing & Pre-Understanding (`BridgeRoutingEngine.kt`, `AgentBridgeWorkspace.kt`):**
   - Implemented `PreUnderstandingModule` (deduplication + secret redaction), `PromptCachePolicy` (`0.1x`/`1.25x`), `MercuryFallbackChain`, and `BridgeRoutingLog`.
   - Wired `EcoAgentPlanner`, `TokenBudgetManager`, `NectarLinkCryptoPolicy` (AES-256-GCM toggle), and `BridgeRoutingLog` into `AgentBridgeWorkspace`.
2. **Tealkit Headless Mode (`bridge/src/tealkit_headless.mjs`, `bridge/mcp-server/tests/tealkit.test.mjs`):**
   - Implemented outbound-only `TealkitHeadlessQueue` and channel-agnostic `normalizeChannelEnvelope`.
3. **Tests (`BridgeRoutingEngineTest.kt`, `tealkit.test.mjs`, `PHASE-4-BRIDGE-VALIDATION.md`):**
   - Verified Android unit tests + debug APK build + 11/11 Node bridge tests.

---

## 2026-12-08 — Phase 2.5 Scoped Delegation & Deterministic Policy Engine

### What changed
1. **Scoped Delegation Engine (`ScopedDelegationEngine.kt`):**
   - Implemented `ScopedDelegationPolicy` (`authorize`, `revoke`, `check`, `recordOutcome`), `ScopedDelegationStore` (persisted TTL grants), contact whitelists, spending caps, and `ALWAYS_FRESH_AUTH` rejection for high-impact actions.
2. **UI & Chat Integration (`TaskDashboardScreen.kt`, `MainActivity.kt`, `DeviceWorkflows.kt`):**
   - Added **Scoped Delegation Grants (Phase 2.5)** card with 1h grant issuance, individual/panic revocation, and `DeviceWorkflows.summarizeFolder` / `organizeNotes` execution + outcome verification.
3. **Tests (`ScopedDelegationEngineTest.kt`, `PHASE-2-5-DELEGATION-VALIDATION.md`):**
   - Verified Android unit tests and debug APK build.

---

## 2026-12-08 — Phase 3 Proactive Engine (Project Sue, PROPER, Veronica, Battery Budget & Agent Reach)

### What changed
1. **Proactive Engine (`ProactiveEngine.kt`, `ProactivePolicy.kt`, `SentinelWatchEngine.kt`):**
   - Implemented `RelevanceScorer`, `ProperKnowledgeGapDetector`, `ActiveFocusTracker`, `BatteryBudgetGate`, and `VeronicaEscalationPolicy` (`ACT`/`DELAY`/`NON_ACTION`).
   - Wired `ProjectSueHeartbeat`, `BatteryBudgetGate`, and `VeronicaEscalationPolicy` into `SentinelWatchWorker.doWork()` and persisted `lastPosture` / `lastPulseSummary`.
2. **UI & Agent Reach (`TaskDashboardScreen.kt`, `AgentReachObserver.kt`, `ResearchWorkspace.kt`):**
   - Surfaced Project Sue posture, relevance threshold, PROPER knowledge gaps, and Active Focus obstacles in `TaskDashboardScreen`.
   - Wired content-free `AgentReachObserver` health & latency telemetry into `ResearchWorkspace`.
3. **Tests & KnowU-Bench (`ProactiveEnginePhase3Test.kt`, `AgentReachObserverTest.kt`, `knowu_bench.py`):**
   - Verified Android unit tests + APK build + expanded Python `knowu_bench` tests.

---

## 2026-12-08 — Phase 2 Android Layer (DOCX/PDF, FTS5, Native Skills, Permissions Dashboard & Accessibility)

### What changed
1. **DOCX/PDF Ingestion & SQLite FTS5 (`DocumentIngestion.kt`, `KnowledgeWorkspace.kt`, `LocalMemoryCore.kt`):**
   - Added `parseDocxBytes` (`word/document.xml` zip extraction) and `parsePdfBytes` (`Tj`/`TJ` text extraction) and wired them into `LocalKnowledgeVault.search` and `readIndexedText`.
   - Upgraded `LocalMemoryCore` to SQLite v5 with `memory_fts` (`fts5`), `searchFts(...)`, and FTS purge in `hardDeleteNodeWithCertificate`.
2. **Native Device Skills, Routing & Personas (`NativeDeviceSkillsBridge.kt`, `MainActivity.kt`):**
   - Wired Calendar, Alarm, Email Draft (no auto-send), and scoped File Management into Chat, gated by `SkillPersona` (`F.R.I.D.A.Y.`, `D.U.M.-E`, `Karen`) and `ActionPreviewDialog`.
3. **Permissions Dashboard & Accessibility Service (`TaskDashboardScreen.kt`, `ZalmoxisAccessibilityService.kt`, `AndroidManifest.xml`):**
   - Added live **Permissions Dashboard & Scoped Personas** card in `TaskDashboardScreen`.
   - Implemented disabled-by-default `ZalmoxisAccessibilityService` + `AccessibilityAutomationPolicy` with password redaction and approval gating.

---

## 2026-12-08 — Phase 1 Local Brain (Device Qualification, Offline Contract & Three-Tier Execution)

### What changed
1. **Device Qualification & Resource Budgets (`DeviceQualification.kt`, `MainActivity.kt`):**
   - Added `DeviceQualificationInspector` and `DeviceQualificationPolicy` checking total/available RAM, battery %, charging state, Battery Saver, and `PowerManager` thermal status.
   - Wired live `Device Qualification` card + `RECOMMENDED` / `EXCEEDS RAM` badges + last-run inference telemetry into the **Models** tab, and enforced thermal/battery/RAM guards before heavy LLM inference.
2. **Observable Offline Contract (`OfflineContract.kt`, `ZalmoxisV2Components.kt`, `MainActivity.kt`):**
   - Added `OfflineContractEvaluator` and `OfflineContractInspector` reporting live offline capability statuses, zero cloud telemetry, and local-only crash/audit logs in **Workspace** and Chat (`offline status`).
3. **Three-Tier Execution Engine (`ThreeTierExecutionEngine.kt`, `MainActivity.kt`):**
   - Wired Tier 2 `DeterministicWorkflowCatalog` + `DeterministicWorkflowRunner` (`run daily brief`, `offline status`, `run memory backup`) with SHA-256 `auditHash` into Chat.
   - Added `FunctionGemmaToolParser` (`call:toolName{...}`) and wired Tier 3 `AgentReasoningLoop` + `ActionPreviewDialog` so model-proposed `ACT`/`DELEGATE` actions never self-authorize.
4. **Tests & Validation (`DeviceQualificationTest.kt`, `OfflineContractTest.kt`, `ThreeTierExecutionEngineTest.kt`, `PHASE-1-BRAIN-VALIDATION.md`):**
   - Verified `./gradlew testDebugUnitTest assembleDebug` (`BUILD SUCCESSFUL`) and `core/brain` + `core/memory` Python tests.

---

## 2026-12-08 — Phase 0 Memory Core Parity Across Android & Python

### What changed
1. **Android `LocalMemoryCore` v4 (`LocalMemoryCore.kt`, `MemoryVectorAndContract.kt`):**
   - Upgraded SQLite schema to v4 (`1->4`, `2->4`, `3->4` migrations) adding `memory_edges` and `memory_embeddings` (`float32` BLOB vectors).
   - Implemented deterministic 64-dim `LocalMemoryVectorCodec` (`floatArrayToBlob`/`blobToFloatArray`/cosine similarity) and `searchSemantic(...)`.
   - Updated `correctUserFact` to preserve historical supersession (`status='historical'`, `superseded_by`, `SUPERSEDE` audit entry) instead of mutating in-place.
   - Implemented `MemoryConflictDetector`, `saveFactWithConflictCheck`, `resolveConflictConfirmNew`, `resolveConflictRetainOld`, `buildInterferenceSafePromptContext`, and `importPortableMemoryJson`.
   - Updated `hardDeleteNodeWithCertificate` to purge `memory_nodes`, `memory_conflicts`, `memory_edges`, and `memory_embeddings`.
2. **Android Chat & Memory UI Wiring (`MainActivity.kt`, `MemoryFactsPanel.kt`):**
   - Injected `buildInterferenceSafePromptContext` into `LiteRtLmRuntime` chat prompts for cross-session recall and `instruction_constraint` enforcement.
   - Added **Confirmed fact / Strict rule** toggle, **Quarantined conflicts** resolution cards, **Historical supersessions** viewer, and **Import JSON** dialog in `MemoryFactsPanel.kt`.
3. **Phase 0 Benchmarks & Validation (`MemoryVectorAndContractTest.kt`, `test_longmemeval_benchmark.py`, `PHASE-0-MEMORY-VALIDATION.md`):**
   - Verified `<200ms` retrieval over 1,200 memories in both Kotlin (`float32` BLOB scan) and Python (SQLite + vector search, 19/19 tests passing).

---

## 2026-12-08 — Voice-to-Today, Quiet Hours, Payload-Bound Action Preview & Portable Memory Export

### What changed
1. **Voice-to-Today Continuity (`VoiceTools.kt`, `MainActivity.kt`):**
   - `VoiceTools.execute` now captures spoken commitments (`CommitmentSourceType.VOICE_NOTE`), reads back the ranked **Today** brief (`"what is on my today brief"`), and runs `InstantSkills` offline before any model is loaded.
   - Live voice turns increment `commitmentsVersion` so **Today** updates immediately.
2. **Quiet Hours & Proactive Notification Budget (`ProactivePolicy.kt`, `SentinelWatchEngine.kt`, `TaskDashboardScreen.kt`):**
   - Replaced hardcoded mock obligations in `SentinelWatchWorker` with live `LocalMemoryCore` commitment queries.
   - Added `ProactivePolicy` & `ProactivePreferences` enforcing pause toggle, quiet hours (including overnight wrap), and daily notification cap (`1/3/5` per day), with controls in `TaskDashboardScreen.kt`.
3. **Payload-Bound Action Preview & Portable Memory Export (`ActionApproval.kt`, `ActionPreviewDialog.kt`, `TodayScreen.kt`, `MemoryFactsPanel.kt`):**
   - Added `ActionApprovalPolicy` binding approval to the exact SHA-256 of action type, title, destination, and payload, plus `BiometricAuthManager` gate enforcement for external/consequential actions.
   - Wired **Remind** (`AlarmReminderSkill`) in `TodayScreen.kt` through `ActionPreviewDialog`.
   - Added *"Why Zalmoxis believes this"* provenance attribution and **Export JSON** (facts, commitments, deletion certificates) to `MemoryFactsPanel.kt`.

---

## 2026-12-08 — Commitment Capture, Today Persistence, Document-to-Today Wiring & Stub Cleanup

### What changed
1. **Housekeeping & Sync:**
   - Merged PR #4 (`53fc3f0`: offline chat skills on fresh install) and pulled Dec 6 roadmap updates (`38d4b3a`, `c58affd`, `3ae753a`: ReadyWhen capability backlog + zero-setup default UX).
2. **Canonical Commitment Store & Persistence (`Commitments.kt`, `LocalMemoryCore.kt` SQLite v3):**
   - Upgraded `LocalMemoryCore` from schema v2 to v3 adding `commitments`, `autonomy_state`, and `wiki_concepts` tables with non-destructive migrations (`1 -> 3`, `2 -> 3`).
   - Implemented deterministic offline capture from Chat (`CommitmentEngine.parseFromChat`), Android share-in (`CommitmentEngine.extractFromSharedText`), and imported documents (`CommitmentEngine.extractFromDocument`), with conservative duplicate/date-conflict detection, ambiguity flags, hash-linked audit ledger entries, and cryptographic deletion certificates.
3. **Real Today View & Zero-Setup Wiring (`TodayScreen.kt`, `MainActivity.kt`, `KnowledgeWorkspace.kt`, `ZalmoxisV2Components.kt`, `ZalmoxisV2Icons.kt`):**
   - Added `Today` tab with quick capture, ranked daily brief cards, plain-language "Why surfaced" + source evidence, and in-place Confirm / Done / Snooze 24h / Edit / Dismiss / Permanent Delete actions.
   - Wired `DocumentIngestionPolicy` directly into `LocalKnowledgeVault` import so imported `.txt`/`.md`/`.eml` sources queue unconfirmed candidate commitments into Today for user review.
   - Wired Chat composer to capture commitments offline without a model loaded, and added "Save to Today" to the Android `ACTION_SEND` share-in dialog.
4. **Stub & Honesty Cleanup:**
   - Replaced hardcoded mock wiki concepts in `KnowledgeWorkspace.kt` with SQLite-backed `wiki_concepts` CRUD.
   - Backed `TaskDashboardScreen.kt` with persisted SQLite `autonomy_state`, real Panic Stop cancellation of active inference/voice sessions, live commitment deadline alerts, and real tamper-evident audit ledger / deletion certificate inspection + JSON export.
   - Replaced `V2Workspace` disabled placeholder tiles with real operational local capabilities.
   - Made `KilnLlamaCppRuntime` fail closed honestly (`UnsupportedOperationException`) until native llama.cpp/KILN JNI bindings are bundled (no fake text or fabricated benchmark numbers).
   - Set `android:enabled="false"` on `ZalmoxisNotificationListenerService` in `AndroidManifest.xml` per least-privilege capture policy.

---

## 2026-11-30 — End-to-End Roadmap Implementation Across Phases 0–9 & Addenda

### What changed
1. **Gap Map & Ledger Reconciliation (`docs/progress/gap-map.md`):**
   - Reconciled all 24 roadmap sections and 415 scored requirements against the default branch.
   - Categorized each requirement into verified, partially implemented, not implemented, or externally blocked.
   - Verified immutable baseline integrity via `node scripts/validate-roadmap-ledger.mjs`.

2. **Phase 0 Document Ingestion & Memory Core v2 (`core/ingestion/`, `core/memory/`, `LocalMemoryCore.kt`):**
   - Zero-cloud document parsers for Plaintext, Markdown, OpenXML DOCX, RFC 822 / MIME emails, and OCR image payloads.
   - Classification across 6 document taxonomies (`INVOICE_BILL`, `LEGAL_CONTRACT`, `CORRESPONDENCE`, `MEETING_NOTES`, `TECHNICAL_SPEC`, `PERSONAL_NOTE`).
   - Deterministic entity, currency, date, obligation, and deadline extraction.
   - Canonical 5-layer memory schema (`instruction_constraint`, `semantic_fact`, `episodic_event`, `identity_profile`), conflict quarantine, append-only merkle ledger, and deletion certificates.
   - Deterministic on-device semantic vector embeddings, episodic graph traversal, and interference-suppressed context assembly (RGMem).
   - Verified with 5/5 tests in `test_ingestion_pipeline.py`, 3/3 in `DocumentIngestionTest.kt`, 9/9 in `test_longmemeval_reliability.py`, and 5/5 in `test_memory_contract.py`.

3. **Phase 1 Three-Tier Local Brain Execution:**
   - **Tier 1 Instant Skills (D.U.M.-E):** Sub-100ms deterministic calculator, unit converter, and date/time handlers.
   - **Tier 2 Deterministic Workflows:** Declarative task graph runner with approval gating and audit hashing.
   - **Tier 3 Multi-Step Agent Loop:** Proposal / execution separation with pre-execution parameter verification and emergency kill switch.
   - **Runtime Abstraction:** Extended `LocalInferenceSession.kt` to register and load both `.litertlm` and `.gguf` (KILN/llama.cpp) formats.
   - Verified with 5/5 passing tests in `ExecutionEnginesTest.kt`.

4. **Phases 2.5 & 6 Security, Permissions & Prompt-Injection Defense:**
   - Formal Security Acceptance Report in `docs/decisions/SECURITY-ACCEPTANCE-REPORT.md`.
   - Parameter-checked `DeterministicAuthorizationEngine` with scoped, expiring grants and emergency panic revocation.
   - `PromptInjectionDefense` with Pipelock encapsulation, control-character stripping, and taint tracking.
   - Verified with 7/7 passing tests in `test_permission_firewall.py` and 3/3 passing tests in `PromptInjectionDefenseTest.kt`.

5. **Phases 3 & 5 Proactivity & Knowledge Evolution:**
   - `SentinelWatchEngine.kt` for battery-budgeted proactive background scheduling and relevance filtering (verified in `SentinelWatchTest.kt`).
   - `KnowledgeEvolution.kt` for temporal staleness monitoring, contradiction detection, and source consolidation (verified in `KnowledgeEvolutionTest.kt`).

6. **Phase 4 & Bridge Addenda (E2EE NectarLink & Multi-Provider Router):**
   - Implemented AES-256-GCM NectarLink E2EE cryptographic envelope in JavaScript (`bridge/src/nectarlink_crypto.mjs`) and Kotlin (`NectarLinkEnvelope.kt`).
   - Built `ProviderRouter.kt` enforcing on-device execution for sensitive memory queries and automatic offline fallback.
   - Verified with 7/7 tests in `bridge/mcp-server` and 4/4 tests in `BridgeAndProviderTest.kt`.

7. **Phase 7 Launch & Staged OTA Rollout:**
   - Created canonical release manifest in `ota/ota_manifest.json` specifying canary (5%), beta (25%), and production (100%) rollout tiers.
   - Built `ota/verify_ota.py` validating manifest schema, rollout percentages, and SHA-256 integrity (verified in `test_ota_pipeline.py`).

8. **Phase 8 Cross-Platform & Server Modes:**
   - Built headless Linux server daemon (`server/src/zalmoxis_server.py`) over 127.0.0.1 (verified in `test_server_daemon.py`).
   - Built personal computer desktop CLI (`desktop/src/zalmoxis_cli.py`) with search, ingest, and status commands (verified in `test_desktop_cli.py`).

9. **Phase 9 Defense Architecture:**
   - Authored formal specification `docs/architecture/DEFENSE-AIRGAP-TACTICAL-EDGE.md` detailing air-gapped zero-outbound operational profile, thermal throttling budgets, and hardware zeroization panic wipe protocol.

10. **Phase 2 & 2.5 Android MVP, Dashboard & Device Automation:**
    - `TaskDashboardScreen.kt`: Task and Autonomy Dashboard Compose UI with Panic Button / Emergency Kill Switch, Autonomy Tier selector (`ASSIST`, `ACT`, `DELEGATE`), and Sentinel Watch proactive alerts.
    - `KnowledgePagesWiki.kt`: Interactive Local Knowledge LLM Wiki & Knowledge Pages Compose UI with concept-to-source graph links and staleness indicators.
    - `ZalmoxisNotificationListenerService.kt`: Notification listener service filtering out sensitive 2FA/OTP codes and routing through Pipelock. Declared in `AndroidManifest.xml`.
    - `BiometricAuthManager.kt`: Biometric gate requirements policy.
    - `NativeActionSkills.kt`: Native Calendar, Alarms/Reminders, Path-traversal-guarded File Management, Email drafting with user confirmation, and Scoped Personas (Karen, DUME, FRIDAY).
    - `DeviceWorkflows.kt`: Preapproved workflow execution, folder summarization, and note organization.
    - Verified with 7/7 tests in `NativeSkillsAndWorkflowsTest.kt` and 3/3 in `DeviceAutomationTest.kt`.

11. **Phase 0 & 1 Advanced Memory & Brain Evaluation:**
    - `core/memory/src/memory_engine.py`: Persistent identity profile anchoring (`jnapakam`), CAMA affective/emotional context weighting, and deterministic user memory correction with Merkle audit trail.
    - `core/brain/src/evaluation_engine.py`: FunctionGemma structured tool-calling format parser, Needle-in-a-Haystack (Needle 2) context evaluation harness, and device thermal throttling / battery budget qualification model.
    - Verified with 3/3 tests in `test_memory_advanced.py` and 4/4 tests in `test_brain_evaluations.py`.

12. **Phase 3 Proactivity & KnowU-Bench Benchmark:**
    - `ProjectSueHeartbeat.kt`: Dual-pulse scheduling (fast reactive + slow strategic) and posture state machine with Veronica conditional escalation.
    - `core/proactivity/src/knowu_bench.py`: KnowU-Bench proactivity benchmark evaluating precision, recall, and false alarm rate.
    - Verified with 3/3 tests in `ProjectSueTest.kt` and `test_knowu_bench.py`.

13. **Phase 4 Bridge & Phase 5 Knowledge Evolution:**
    - `EcoAgentPlanner.kt` & `TokenBudgetManager.kt`: Sensitive personal data local confinement and token budgeting with prefix prompt caching.
    - `KnowledgeEvolutionAdvanced.kt`: Dream Cycle background consolidation, FSRS spaced-repetition retrievability scoring, Hermes recurring skill extraction, and Knowledge Linter.
    - Verified with 4/4 tests in `BridgeAndEvolutionTest.kt`.

14. **Phase 6 Security, Aletheia Truth Compiler & Hardening:**
    - `AletheiaTruthCompiler.kt`: Token-ratio semantic ground-truth verification flagging hallucinated/unsupported statements.
    - `SubAgentDivergenceMonitor.kt`: Runtime sub-agent capability boundary enforcement blocking unauthorized tool execution.
    - Verified with 2/2 tests in `TruthAndSecurityTest.kt`.
    - Formal assessments: `docs/security/OWASP-MASVS-ASSESSMENT.md` (MASVS-L2) and `docs/security/PRE-SHIP-SAFETY-CHECKLIST.md`.

15. **Phase 8 Cross-Platform, Wyoming Bridge & PWA:**
    - `server/src/wyoming_bridge.py`: Home Assistant Wyoming voice satellite integration (verified in `test_wyoming_bridge.py`).
    - `pwa/`: Offline-capable progressive web application manifest (`manifest.json`), service worker cache (`sw.js`), and responsive workbench (`index.html`).

16. **Addenda & Commercial / Strategic Documentation:**
    - `core/research/connectors/research_connectors.py`: API-key-free parsers for RSS/Atom feeds, arXiv paper entries, YouTube VTT transcripts, and Web articles (verified in `test_research_connectors.py`).
    - `docs/commercial/CUSTOMER-DISCOVERY-AND-PRICING.md`: Target customer discovery personas, pricing tiers, and willingness-to-pay validation.
    - `docs/decisions/OFFLINE-CAPABILITY-CONTRACT.md`: Strict local-first offline capability contract.
    - `docs/compliance/LICENSING-AND-CONTRIBUTOR-AGREEMENTS.md`: Apache 2.0 and DCO 1.1 compliance.
    - `docs/qa/MULTI-DEVICE-TEST-MATRIX.md`: Hardware qualification matrix across flagship, mid-range, tactical, and desktop tiers.
    - `docs/defense/TACTICAL-EDGE-PROCUREMENT.md`: Defense procurement compliance and hardware zeroization guide.

17. **Build & Test Verification:**
    - Android test suite: **52/52 tests passed** across 19 test classes (`./gradlew testDebugUnitTest`).
    - Python test suite: **52/52 tests passed** across 9 test directories.
    - Node.js test suite: **9/9 tests passed** (`npm test` in `bridge/mcp-server`).
    - Full APK assembly: `app-debug.apk` assembled cleanly (197 MB).
    - Complete Execution Ledger: **415/415 requirements mapped** and validated via `node scripts/validate-execution-ledger.mjs` and `node scripts/validate-roadmap-ledger.mjs`.

---

## 2026-11-30 — Full conversational voice merged & Phase 0 canonical contracts established

### What changed
1. **Live Conversational Voice Merged (PR #3):**
   - Consolidated hands-free voice turns, Google GenAI speech recognition with streaming audio, and MediaPipe Tasks Audio 1.2.2 LiteRT streaming synthesis with embedded Kokoro (54 multilingual voices across 8 languages) and optional Phonon/PocketTTS packs.
   - Integrated full-duplex microphone recording with hardware Acoustic Echo Cancellation (`DuplexMicrophone`), spoken interruption / barge-in filtering (`VoiceInteractionPolicy`), and foreground service lifecycle (`LiveVoiceService`).
   - Fixed UI toggle binding inversion in `MainActivity.kt`.
   - Verified 19/19 Android unit tests passing and assembled 196 MB debug APK (`assembleDebug`).
   - Rebased cleanly and merged PR #3 into `main`.

2. **Phase 0 Core Canonical Contracts & Schemas Established:**
   - Authored canonical SQLite schema v2 in `core/memory/schema/memory_v2.sql` implementing the 5-layer memory hierarchy, explicit instruction constraints, conflict quarantine, append-only cryptographic audit ledger, and verifiable deletion certificates.
   - Authored canonical `core/memory/contracts/MEMORY_CONTRACT.md` guaranteeing deterministic SQL answers to the 8 foundational user questions.
   - Authored `core/audit/contracts/AUDIT_LEDGER_CONTRACT.md`, `core/permissions/contracts/PERMISSIONS_CONTRACT.md`, and `core/identity/contracts/IDENTITY_CONTRACT.md`.
   - Built and passed executable test suites in `core/memory/tests/test_memory_contract.py` and `core/audit/tests/test_audit_ledger.py`.

3. **External Architecture Evaluations Completed:**
   - NectarLink (P0): `docs/decisions/NECTARLINK-LOCAL-TRANSPORT-ASSESSMENT.md` (QUIC/TLS 1.3 encrypted local transport for zero-cloud desktop KILN inference and knowledge sync).
   - XERJ (P1) & RAGFlow (P2): `docs/decisions/KNOWLEDGE-RETRIEVAL-XERJ-RAGFLOW-ASSESSMENT.md` (code search via desktop MCP; deep document intelligence extraction boundaries).
   - Google Skills (P0): `docs/decisions/GOOGLE-SKILLS-ARCHITECTURE-ASSESSMENT.md` and `core/permissions/contracts/SKILLS_CONTRACT.md` (Agent Skills manifest standard, 4-stage progressive disclosure token ceiling, capability-scoped permission sandboxing, zero cloud reliance). Verified by `core/permissions/tests/test_skills_contract.py`.

---

## 2026-10-18 — Session 2: GitHub remote added

### What changed

A private GitHub remote was added. The repo is now backed up to GitHub.

| Item | Value |
|------|-------|
| Remote URL | `https://github.com/andreipath26/zalmoxis` |
| Visibility | **PRIVATE** |
| Remote HEAD before this entry | `f4c2518` |
| Remote files before this entry | 34 |
| Forbidden files on remote | **None** — verified by `git ls-tree -r origin/main` |
| Forbidden files in remote history | **None** — verified by `git log origin/main` |
| Local-only files status | Unchanged. `ROADMAP.md` (53884 bytes) and `RULE SET.md` (25632 bytes) remain on disk, ignored, never committed, never pushed. |

### The verification that was run

`git ls-tree -r origin/main --name-only` — 34 files, no `ROADMAP.md`, no `RULE SET.md`.
`git log origin/main --pretty=format: --name-only | sort -u` — no forbidden file anywhere in remote history.
`gh repo view --json visibility` — `"isPrivate": true`.

### What this means for resume-from-cold

If the local machine is lost, the repo can be cloned from GitHub:

    git clone https://github.com/andreipath26/zalmoxis.git

The clone will contain the 34 tracked files. It will **not** contain `ROADMAP.md` or `RULE SET.md` — those were never pushed and exist only on the original machine. **If the local machine is lost, the roadmap and the rule set are lost with it.** This is the known limitation of the local-only decision. A manual backup of those two files to separate storage is the only protection against that scenario.

### Standing constraint, restated

`ROADMAP.md` and `RULE SET.md` must never be uploaded anywhere. The remote does not change this. The four mechanical layers (`gitignore`, `git/info/exclude`, `pre-commit`, `pre-push`) plus the verified absence from history protect this invariant on every future push.

---

## 2026-10-16 — Session 1: Ground laid

### Where the project lives

    /home/andreipath/Desktop/ZALMOXIS/

Plain local directory. No sync folder. No cloud drive.

### Repository state at pause

| Item | Value |
|------|-------|
| Branch | `main` |
| Commits | 1 |
| HEAD | `050ad767a2e5f5b34cb4f4a184989f8140ca5738` |
| Tracked files | 33 |
| Working tree | Clean |
| Remotes | None |
| Disk usage (working tree) | 280K |
| Disk usage (.git) | 332K |

### What exists on disk

**Tracked (in the commit):**

- `.gitignore` — 46 lines. Excludes Android/Kotlin/IDE/secrets/build/OS junk. Lines 45–46 exclude `ROADMAP.md` and `RULE SET.md`.
- `README.md` — 70 lines. What ZALMOXIS is, what it is not, current status, foundational docs, license TBD.
- `THREAT-MODEL.md` — 128 lines. Adversaries, attack surfaces, blast radius, lethal trifecta, explicit non-goals.
- `RECOVERY-PLAN.md` — 211 lines. Five failure classes, seven recovery procedures, verification, unrecoverable cases.
- `KILL-CRITERIA.md` — 113 lines. Pilot success criteria, kill criteria, stopping condition, meta-principle.
- 28 × `.gitkeep` — directory tree preserved (android/, core/{memory,identity,ingestion,audit,permissions}/{src,tests,contracts,schema}, desktop/, docs/{architecture,research,decisions}, ota/, scripts/, server/, tests/).

**Local-only (present, ignored, never committed, never pushed):**

- `ROADMAP.md` — 53876 bytes. Full V10 roadmap.
- `RULE SET.md` — 25194 bytes. Z1–Z175. Includes Z175 (this file's rule).
- `PROJECT-STATE.md` — this file.

### What is not yet written

Phase 0 remaining deliverables:

1. **Memory Contract** — the eight questions the user must be able to answer about their own memory.
2. **Model Performance Gate** — benchmarks the target device must meet before Phase 1.
3. **Customer Discovery Questions** — 5–10 interview questions for the pilot profile.

### Defense stack for the two local-only files

| Layer | State |
|-------|-------|
| `.gitignore` lines 45–46 | Present |
| `.git/info/exclude` lines 3–4 | Present |
| `.git/hooks/pre-commit` | Present, executable (488 bytes) |
| `.git/hooks/pre-push` | Present, executable (458 bytes) |
| No remote | Confirmed |

`ROADMAP.md` and `RULE SET.md` are not in any commit. Verified at pause.

### How to resume cold

1. `cd /home/andreipath/Desktop/ZALMOXIS/`
2. `git log --oneline` — should show exactly one commit: `050ad76 Initial ZALMOXIS skeleton...`
3. `git status --short` — should be empty.
4. `git remote -v` — should be empty. **If a remote appears, stop and investigate.**
5. Read this file, then `RULE SET.md`, then `ROADMAP.md`.
6. Next session starts with the Memory Contract.

### Decisions made in this session, recorded

- Folder renamed to `ZALMOXIS` (all caps, no spaces).
- `ROADMAP.md` and `RULE SET.md` are local-only, permanently. Five-layer defense installed.
- Phase 0 is scoped to: threat model, recovery plan, kill criteria, memory contract, model performance gate, customer discovery. First three done.
- No remote. No push. No public release. License undecided.
- Z175 added to the rule set: every "we pause" updates this file.

### What to verify first if something looks wrong

    cd ~/Desktop/ZALMOXIS
    git log --all --pretty=format: --name-only | sort -u | grep -E "ROADMAP|RULE"
    git check-ignore -v ROADMAP.md "RULE SET.md"
    ls -la .git/hooks/pre-commit .git/hooks/pre-push

If the first command prints anything, stop. Investigate before any git operation.

---



---

## 2026-11-23 — Owner-directed roadmap tracking change

The repository owner provided the original ZALMOXIS V10 `ROADMAP.md` and directed that the supplied files be reviewed and placed in the repository. The full roadmap is now tracked at the repository root. The `.gitignore` entry excluding `ROADMAP.md` was removed to reflect that decision. The existing `RULE SET.md` exclusion remains in place; no rule-set file was provided in this update. The October 2026 statements above describe the earlier repository state and are preserved as history.

Commits: roadmap `0a3bfe9`; tracking rule `e7a075f`.


---

## 2026-11-23 — Google AI Edge Gallery foundation started

A reviewable Android foundation was added on branch codex/gallery-android-foundation. The initial app uses Jetpack Compose and the LiteRT-LM Android runtime (0.18.1), imports a local .litertlm file into app-private storage, and streams CPU inference. Prompts and inference remain on-device; the Android INTERNET permission is scoped to allowlisted public model downloads. No telemetry SDK, MCP, model-driven tools, or AccessibilityService is wired into inference. The source has not been built because the implementation environment did not include Android SDK 36; do not mark this as validated or deployment-ready.

See android/README.md and docs/decisions/GOOGLE-AI-EDGE-GALLERY-ADOPTION.md for the adopted Gallery patterns and boundaries. The tracked ROADMAP.md remains the project roadmap; this implementation does not change or truncate it.


## 2026-11-23 — Gallery-based model shelf batch

The Android foundation now includes a private local model catalog: import, list, select, delete, and restore the last-used .litertlm model. Model copying runs on an IO dispatcher and replaces an existing model through a temporary-file/backup sequence. The chat view records first-text latency, total elapsed time, and stream-event count; it does not label stream events as token throughput. A Gradle 8.13 wrapper is included. Android SDK 36 is unavailable in this workspace, so the app remains unbuilt and unvalidated.


## 2026-11-23 — Repeatable local inference benchmark

Added a controlled local benchmark: one warm-up is excluded, then three fresh-conversation runs use the same prompt. Each run records first-text latency, total elapsed time, and runtime stream-event count. Device/API level, model filename, backend, protocol, and raw samples are written to a JSON report in app-private storage. Stream events are explicitly not treated as token counts. Build attempt was blocked because the workspace could not download the Gradle 8.13 distribution; Android SDK 36 is also unavailable. No test suite was added or run.

Implementation branch at the start of this batch: codex/gallery-android-foundation (e91d88ab8eadf425b9ae58f4f38669988b1176f2).


## 2026-11-23 — Remote build path

Added a GitHub Actions workflow scoped to the Android foundation branch and Android file changes. It installs JDK 17 and Android SDK 36, runs the Gradle wrapper to assemble a debug APK, and uploads the APK artifact. The local wrapper attempt was blocked before Gradle could start because the sandbox could not reach services.gradle.org. CI status must be checked before treating the source as build-validated.


The branch-scoped workflow was triggered and retried. Both GitHub Actions attempts ended before a runner was assigned (runner ID 0, no job steps); no APK artifact was produced. The failure is currently an Actions runner allocation issue, not a compiler result. Local build is still blocked by the unavailable Gradle distribution and Android SDK 36.


## 2026-11-23 — Local image input

Added optional image attachment through Android's document picker. The selected image is copied into the app's private cache, passed to LiteRT-LM as an image file with the user's prompt, then removed after inference. Startup clears stale temporary image files. No broad photo permission is requested. Image inference requires a multimodal model; this path has not been built or exercised because the local Gradle/Android SDK toolchain is unavailable and the remote runner failed before job startup.


## 2026-11-23 — On-device speech input

Added push-to-dictate using Android SpeechRecognizer's on-device instance (Android 12/API 31+ and only when the device reports availability). RECORD_AUDIO is requested at runtime only after the user presses the dictation control. Denial leaves text entry available, and there is no network-recognition fallback. Manifest includes the speech-service visibility query and marks microphone hardware optional. This is source-only; the local Android build and GitHub Actions runner are still unavailable.


## 2026-11-23 — Runtime adapter boundary

Extracted the app-facing OnDeviceInferenceRuntime interface and retained LiteRT-LM as its first CPU adapter. Model loading now selects the registered runtime by file format and rejects unregistered formats explicitly. Benchmark reports record runtime and backend identifiers. This creates the integration seam for KILN/llama.cpp while making no claim that its Android backend is implemented.


## 2026-11-23 — Offline speech output

Added user-triggered Android TextToSpeech output. The app selects an installed voice only when Android reports that it does not require a network connection, provides stop control, and does not request a new permission. Manifest package visibility includes the TTS service query. Available voices depend on the device and installed speech data. This source has not been built or run on-device; the Android build remains unverified.


## 2026-11-23 — Google AI Edge Gallery adoption and offline TTS

Recorded the full Gallery capability map as an additive appendix to ROADMAP.md, preserving the preceding V10 text. The appendix pins the inspected Gallery source snapshot and maps model discovery/transfers, inference, benchmarking, multimodal media, speech, embeddings, agent tooling, Prompt Lab, WorkManager, Firebase, XR, video, and media cards to Zalmoxis requirements and current source state. Added offline Android TTS and documented retry behavior and the app inventory. Latest implementation source commit before this checkpoint: f697819c039b1e7ee51f56015122db76c55adec5. Android source remains unbuilt and unvalidated.


## 2026-11-23 — Local model provenance and benchmark identity

Local model imports now receive a private provenance receipt with SHA-256, file size, import time, selected-file source label, an explicit unknown-license value, and publisher-authenticity=false. The app verifies the recorded digest before loading and shows the digest and license status in the model shelf. This detects local changes; it is not a publisher signature or license verification. Benchmark JSON now identifies the exact local model file by SHA-256. Source remains unbuilt and unvalidated.


## 2026-11-23 — Provenance visible in model shelf

The Android model shelf now shows the local SHA-256 prefix, selected-file source label, import timestamp, and license status. A malformed provenance receipt blocks automatic restore and requests a reimport for review. This checkpoint follows model provenance and benchmark identity commit e36205788713a39c6a507d856776bc4708592cb2. Android source remains unbuilt and unvalidated.


## 2026-11-23 — User-controlled benchmark export

Added an Android document-picker export for the latest local benchmark JSON report. The app copies the report only after the user chooses a destination; it does not upload the report or share it automatically. Model changes clear the currently displayed export target while previous private reports remain stored. Source remains unbuilt and unvalidated.


## 2026-11-23 — Benchmark export review

Reviewed the report-export UI and gave the summary text a flexible width so the export control fits narrow screens. Updated the Gallery adoption record to include exact model digest, local provenance receipts, offline speech output, and user-controlled JSON export. Android build validation is still outstanding.


## 2026-11-23 — Invalid model receipt recovery

A malformed local provenance receipt no longer aborts model-catalog display. The affected model remains visible, loading is disabled, and reimporting a replacement of the same name can repair the receipt. This preserves a user recovery path while keeping receipt verification fail-closed. Android source remains unbuilt and unvalidated.



## 2026-11-23 — Pinned model catalog and verified download path

Added public catalog entries for Qwen 2.5 1.5B Instruct and Gemma 4 E2B Instruct, pinned to immutable Hugging Face revisions and exact filenames, sizes, SHA-256 digests, and Apache-2.0 labels. The shared transfer engine supports range resume, retries, storage preflight, HTTPS Hugging Face/CDN redirects, progress/cancellation, and size/SHA-256 verification before atomic install with a provenance receipt. The Compose catalog controls show metadata/progress, allow start/cancel/retry, and refresh the shelf after verified success; downloading never auto-loads the model. The coordinator uses API 34+ User-Initiated Data Transfer and WorkManager on API 26–33. Prompts, inference, and benchmark reports stay on device; downloads contact Hugging Face. Source has not been Android-built or validated with an on-device transfer.
