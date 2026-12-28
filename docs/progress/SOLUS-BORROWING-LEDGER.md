# Solus borrowing ledger — S0 baseline reconciliation

Status: **S0 reconciled; S1–S5 remain open**  
Reviewed: 2026-12-28  
Comparison source snapshot: Zalmoxis `7800039` (S0 reconciliation plus the committed S1 model-admission/artifact batch)
Solus reference: `ShounakPatra/Solus` `main` at `f801a0a73d68e933db8e49a8bef1256174b4de90`

This is the source of truth for the Solus borrowing workstream. It records the
status of the backend patterns in the roadmap Appendix S after checking the
actual Zalmoxis source and tests. `partial` means that code and/or tests exist,
but the roadmap acceptance condition is not complete. It does not mean
production-ready. UI borrowing is intentionally excluded.

## S0 result

S0 is complete as a reconciliation activity. It is not a completion claim for
the borrowed capabilities. The roadmap and project-state claims now point to
this ledger, and the remaining inconsistencies are explicit below.

| Check | Status | Evidence / remaining issue |
| --- | --- | --- |
| Re-read source and classify every capability row | complete | 10 ledger rows below cover the Solus map, including the deferred UI map and non-borrow decisions. |
| Pin comparison revisions | complete | Exact Solus and Zalmoxis revisions are recorded above. |
| Remove overstated status claims | complete | README and PROJECT-STATE now distinguish ledger-recorded software status from evidence-gate and release status. No S1–S5 item is marked complete here. |
| Record source, destination, status, tests, dependencies, and rejection reason | complete | Every row below has all fields; missing acceptance evidence is stated rather than inferred. |
| Keep UI separate | complete | `SB-009` is deferred and rejected for this backend workstream. |

## Capability ledger

Status vocabulary: `partial` = implementation exists but the stated acceptance
is incomplete; `retained` = keep the Zalmoxis implementation/governance rather
than copy Solus; `rejected` = no direct borrowing authorized; `deferred` = not
in S0–S5.

| ID / decision | Solus pattern or source map | Zalmoxis destination and exact current status | Dependencies / blockers | Acceptance tests and current evidence |
| --- | --- | --- | --- | --- |
| `SB-001` / `BORROW` | Runtime coordination, context capacity, history budgeting, model fit/import/verification, resumable transfer, and GGUF inspection (`ModelRuntimeCoordinator.kt`, `RuntimeContextCapacity.kt`, `ModelMemoryAssessment.kt`, `ModelImportPreflight.kt`, `PortableModelImporter.kt`, `ModelVerificationCache.kt`, `ModelDownloader.kt`, `GgufHeaderProbe.kt`). | `partial`: the current working tree adds and integrates `ModelAdmission.kt` (typed preflight/advisor), `ModelArtifactManifest.kt`, `LocalModelCatalog.kt` atomic manifest/import paths, `ModelProvisioningManager.kt` recommendation, `LocalInferenceSession.kt`, and `NativeGguf.kt`. Typed admission and artifact-manifest logic now have real destinations; one lifecycle owner, full process-death recovery, and device proof remain incomplete. | Android native runtime and real model weights; device RAM/thermal/GPU behavior; process-death and interrupted-import execution on a physical device; Gradle/JUnit execution is unavailable in this sandbox. | Test sources present: `ModelAdmissionTest.kt`, `ModelArtifactManifestTest.kt`, plus `AdaptiveModelLoadPolicyTest.kt`, `DeviceQualificationTest.kt`, `ModelProvisioningTest.kt`, `ModelTransferReliabilityTest.kt`, `ConversationPromptBudgetTest.kt`, `NativeGgufTest.kt`, `ComprehensiveIntegrationTest.kt`. The new S1 tests were not executed here because the Gradle wrapper could not download Gradle 9.5.0; S1 device acceptance remains outstanding. |
| `SB-002` / `BORROW` | Bounded tool loop, cancellation propagation, output limits, response finalization, and untrusted tool-result handling (`ToolCallingLoop.kt`, `BoundedSkillTool.kt`, `SkillCancellation.kt`, `ResponseFinalizer.kt`). | `partial`: `ModelToolApprovalBroker.kt`, `ModelAgnosticToolRouter.kt`, `ZalmoxisModelTools.kt`, `AgentReasoningLoop.kt`, `ThreeTierExecutionEngine.kt`, `ConversationPromptBudget.kt`. Bounded/cancellable paths and approval controls exist, but one envelope and one finalizer are not proven across native, fallback, research, memory, voice, and API paths. The fallback loop now enforces an 8 KiB UTF-8 argument ceiling, a 60-second per-call coroutine timeout, a per-call correlation ID, bounded results, and cancellation propagation; this is an implementation slice, not S2 completion. | Common runtime/tool envelope; cancellation and stale-session cleanup; native and fallback parity. Consequential retries still require fresh approval. | `ModelAgnosticToolRouterTest.kt`, `ExecutionEnginesTest.kt`, `PromptInjectionDefenseTest.kt`, `ConversationPromptBudgetTest.kt`, `SecurityAuditRegressionTest.kt`, `ComprehensiveIntegrationTest.kt`. S2 acceptance is open. |
| `SB-003` / `BORROW` | VAD boundary, offline recognition, sentence-aware speech chunks, paced captions, barge-in, and voice asset policy (`SileroVadDetector.kt`, `WhisperOnnxRecognizer.kt`, `SentenceSpeechChunker.kt`, `AudioPacedVoiceCaptionTracker.kt`, `TinyVocaManager.kt`). | `partial`: `VoiceSessionLifecycleController.kt`, `OnDeviceSpeechInput.kt`, `OfflineSpeechOutput.kt`, `VoicePhraseBuffer.kt`, `VoiceAudioRoute.kt`, `VoiceAssetIntegrity.kt`, `KokoroVoicePolicy.kt`, `LiveVoiceService.kt`. Existing lifecycle/policy coverage is real, but the complete cross-state machine and device behavior are not established. | Physical microphone/audio-focus/Bluetooth/OEM behavior; speech and voice model assets; low-memory, rotation, screen-lock, interruption, and repeated start/stop runs. | `VoiceLifecycleHardeningTest.kt`, `VoiceTurnStressTest.kt`, `VoicePhraseBufferTest.kt`, `VoiceAssetIntegrityTest.kt`, `VoiceExperiencePolicyTest.kt`, `VoiceChatRuntimeAcceptanceTest.kt` (instrumentation source; not a recorded handset run). S3 remains open. |
| `SB-004` / `BORROW` | Compact local RAG, optional `bge-small-en-v1.5`-class neural embeddings, original/derived store separation, resumable indexing, and explicit provenance (`RagCoreLogic.kt`, `RagOriginalStore.kt`, `PersistentWorkspaceManager.kt`, `PersistentMemoryManager.kt`, `MemoryVectorIndex.kt`). | `partial`: `LocalMemoryCore.kt`, `MemoryVectorAndContract.kt`, `KnowledgeWorkspace.kt`, `ReachKnowledgeIndex.kt`, `ReachEvidence.kt`, `StructuredKnowledgeIngestionCoordinator.kt`, `KnowledgeEvolution*`. Governed memory, lexical/vector/graph retrieval, scope, provenance, conflict quarantine, and deletion evidence exist; optional neural execution, unified retrieval explanation, and resumable original/index lifecycle are not complete. | Embedding model/runtime availability and device qualification; large/hostile document limits; preservation of scope, correction, quarantine, provenance, and hard-delete semantics. | `MemoryVectorAndContractTest.kt`, `MemoryScopePolicyTest.kt`, `KnowledgeWorkspaceTest.kt`, `KnowledgeEvolutionTest.kt`, `Wave2MemoryIngestionAndWorkflowTest.kt`, `core/memory/tests/test_memory_contract.py`, `core/memory/tests/test_memory_advanced.py`. S4 acceptance is open. |
| `SB-005` / `BORROW-SIMPLICITY-ONLY` | Solus local API claims and `/v1/chat/completions`, SSE, `/v1/models`, `/v1/embeddings` references were not accepted as an authoritative compatibility contract. | `partial`: Zalmoxis `server/src/zalmoxis_server.py`, `server/headless_cli.py`, `server/tests/test_server_daemon.py`, and bridge/MCP server paths provide secured local/headless behavior. Bounded memory pagination was implemented, but a versioned inference/model/embedding/streaming capability contract is not complete. | Keep loopback-only default, bearer/origin/DNS-rebinding/body/rate-limit controls; hosted deployment and live provider round-trips require external credentials. | `server/tests/test_server_daemon.py`, `server/tests/test_reach_relay.py`, `server/tests/test_federated_aggregator.py`, `bridge/mcp-server/tests/*.test.mjs`. No direct Solus API behavior is treated as verified. S5 contract work remains open. |
| `SB-006` / `BORROW` | Portable model bundle manifest, per-artifact checksums/roles, atomic staging/verification, interrupted-transfer recovery, and separated backup scopes (`PortableModelBundle.kt`, `PortableModelImporter.kt`). | `partial`: `ModelProvisioningManager.kt`, `ModelTransferEngine.kt`, `SettingsBackup.kt`, `ConversationHistoryBackup.kt`, `KnowledgeWorkspace.kt`. Settings and conversation backups have encryption/validation/scope tests; a unified model-artifact manifest, restore dry-run, checksum receipts, and failed-import rollback are not all present as one contract. | Model artifact formats and native runtime admission; storage exhaustion/process death; never combine credentials, permissions, private memory, conversations, and model binaries. | `ModelProvisioningTest.kt`, `ModelTransferReliabilityTest.kt`, `SettingsBackupCodecTest.kt`, `ConversationHistoryBackupCodecTest.kt`, `MemoryFactsPortabilityTest.kt`, `WorkspaceOperationsPolicyTest.kt`. S5 portability acceptance is open. |
| `SB-007` / `BORROW-LATER` | Searchable settings metadata, compact inference telemetry, actionable error taxonomy, and privacy-safe operational diagnostics (`SettingsSearchIndex.kt`, `InferenceTelemetryBar.kt`). | `partial`: `SettingsCatalogTest.kt`, device/model/voice diagnostics, audit logs, and settings surfaces exist. A single normalized diagnostics schema, searchable backend index, privacy-safe export, and correlation IDs across every runtime are not complete. UI presentation remains deferred. | Correlation-ID contract across chat/tools/memory/voice/runtime/server/bridge; privacy review for exported diagnostics; no raw prompt/native logs in the primary UX. | `SettingsCatalogTest.kt`, `DeviceQualificationTest.kt`, `SecurityAuditRegressionTest.kt`, `AirRuntimeOrchestratorTest.kt`. S5 diagnostics acceptance is open. |
| `SB-008` / `BORROW` | Feature-to-test-to-release traceability and boundary-condition regression discipline. | `partial`: Android unit/instrumentation sources, Python/Node bridge tests, QA docs, CI workflows, and machine-readable ledgers exist. The current evidence gate fails, and the project ledgers contain stale/contradictory claims; clean-environment release qualification is not established. | Fresh evidence digests, complete roadmap/addendum coverage, physical-device runs, persistent signing keys, hosted OAuth/D1 deployment, and provider round-trips. | `node scripts/validate-roadmap-ledger.mjs` and `node scripts/validate-execution-ledger.mjs` pass structural checks. `python3 scripts/zalmoxis_evidence_gate.py --json` fails; see Test evidence below. |
| `SB-009` / `DEFERRED` | Solus UI shell, navigation, branding, empty-state layout, and quick-suggestion components. | `deferred` and explicitly not borrowed in S0–S5. No Zalmoxis destination is authorized by this ledger. | Requires a separately approved product/UI comparison; must not be used to imply backend maturity. | No acceptance test is applicable to this backend ledger. Existing Android UI tests do not authorize copying Solus UI. |
| `SB-010` / `REJECTED` | Direct Solus API compatibility, broad native/runtime format parity, image generation, mandatory neural embeddings, hidden always-on voice, and flat RAG replacement. | `rejected`: retain Zalmoxis governance and only adopt a format/capability after its own runtime, license, tests, device, and deployment evidence exist. | Unverified Solus endpoint contract; native ABI/size/crash/licensing cost; image storage/safety/device budget; memory scope/provenance/deletion requirements. | Rejection is supported by `docs/decisions/SOLUS-ZALMOXIS-MATURITY-AUDIT.md`, `THREAT-MODEL.md`, `core/memory/contracts/MEMORY_CONTRACT.md`, `core/permissions/contracts/PERMISSIONS_CONTRACT.md`, and the security/bridge test suites. |

## Ledger and release evidence at this review

The existing machine ledgers are not silently rewritten by this S0 document.
Their recorded counts are:

- `docs/progress/execution-ledger.json`: 415 rows — 317 `verified`, 54
  `partial`, 44 `externally blocked`, 0 `not started`.
- `docs/progress/addendum-ledger.json`: 126 rows — 101 `verified`, 12
  `partial`, 13 `externally blocked`, 0 `unverified`.
- `docs/progress/baseline-lock.json`: immutable baseline remains 415 rows;
  baseline percentages were not changed.

These are recorded ledger statuses, not release certification. The evidence
gate currently reports `passed: false` because:

- roadmap unchecked requirements are not in exact one-to-one coverage with the
  addendum ledger (`addenda_coverage: false`);
- some addendum rows fail the allowed/evidence validation
  (`valid_addenda_status: false`); and
- 211 recorded verified rows have stale or missing source/test SHA-256 evidence
  digests (`fresh_evidence_digests: false`).

The execution and roadmap structural validators pass, but structural validation
does not prove runtime correctness. Release readiness remains `false`. Physical
device execution, persistent release-key custody, hosted Cloudflare/OAuth
round-trips, provider acceptance, and external customer evidence are not
available in this checkout.

## Next authorized batch

S1 implementation has begun and is recorded as `partial` against `SB-001`.
Typed admission, model fit/advisor logic, manifest-backed raw imports, portable
bundle staging, transfer verification, catalog-identity-aware verification
caching, GGUF header probing, and LiteRT/GGUF integration are now in
the committed source. S1 remains open until Android unit tests, process-death
and interrupted-import tests, and physical-device admission/recovery evidence
are available. S2–S5 must not be reported as complete. Any future status change
in this ledger must include the changed source files, required tests, deployment
or device dependency, reviewer/date, and the exact missing acceptance evidence.

## S0 test report

Commands were run from the repository root after the documentation update:

| Command | Result | Interpretation |
| --- | --- | --- |
| `node scripts/validate-roadmap-ledger.mjs` | pass | 24 groups / 415 requirements; immutable baseline unchanged. |
| `node scripts/validate-execution-ledger.mjs` | pass | 415 unique rows; summary matches the execution ledger. |
| `python3 tests/test_evidence_gate.py` | pass | 13 evidence-gate regression tests passed. |
| `python3 -m unittest discover -s tests -p 'test*.py' -v` | pass | Same 13 Python evidence-gate tests discovered and passed. |
| `npm test` in `bridge/mcp-server` | pass | 13 bridge/MCP tests passed. |
| `node --test pwa/tests/*.test.mjs clipper/tests/*.test.mjs` | pass | 8 PWA/clipper tests passed. |
| `python3 scripts/zalmoxis_evidence_gate.py --json` | expected fail | Gate reports `passed: false`: addendum coverage/status validation fails and 211 verified rows have stale or missing digests. |
| `ModelAdmissionTest.kt` and `ModelArtifactManifestTest.kt` via Android Gradle unit-test task | blocked | Test sources are present and integrated, but the Gradle 9.5.0 distribution could not be downloaded in this environment. No pass is claimed. |
| `npm run typecheck` in `bridge/mcp-server` | blocked | Local `tsc` executable is unavailable (`tsc: not found`). |
| `./android/gradlew ...` | blocked | Gradle wrapper could not download Gradle 9.5.0 because network access is unavailable in this environment. |
| `python3 -m unittest discover -v` / `discover -s core` | no tests discovered | Repository test directories are not wired for default recursive unittest discovery; this is not evidence that the suites pass. |

No Android unit, instrumentation, physical-device, hosted bridge, or provider
round-trip result is claimed by this report.
