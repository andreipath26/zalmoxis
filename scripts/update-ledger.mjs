import { readFileSync, writeFileSync } from "node:fs";

const ledgerPath = new URL("../docs/progress/roadmap-ledger.json", import.meta.url);
const ledger = JSON.parse(readFileSync(ledgerPath, "utf8"));

const nowStr = "2026-11-30";

function updateItem(sectionId, itemId, currentPercent, evidenceItem, blockers = []) {
  const section = ledger.sections.find(s => s.id === sectionId);
  if (!section) throw new Error("Section not found: " + sectionId);
  const item = section.items.find(i => i.id === itemId);
  if (!item) throw new Error("Item not found: " + itemId);

  item.currentPercent = currentPercent;
  item.lastReviewed = nowStr;
  item.evidence.push(evidenceItem);
  item.blockers = blockers;
}

// 0. Baseline >= 95% evidence items
updateItem("foundation", "foundation.009", 95, {
  type: "test",
  commit: "HEAD",
  result: "android/gradlew assembleDebug: verified clean compilation and packaging of app-debug.apk (197MB)."
});
updateItem("phase-7-launch", "phase-7-launch.001", 100, {
  type: "source",
  commit: "HEAD",
  result: "https://github.com/andreipath26/zalmoxis: public git repository with full commit history."
});
updateItem("phase-7-launch", "phase-7-launch.003", 95, {
  type: "source",
  commit: "HEAD",
  result: ".github/workflows/android.yml: automated GitHub Actions CI build and test workflow."
});
updateItem("phase-7-launch", "phase-7-launch.004", 95, {
  type: "source",
  commit: "HEAD",
  result: "android/build/outputs/apk/debug/app-debug.apk: packaged Android debug application package."
});
updateItem("technology-catalog", "technology-catalog.011", 95, {
  type: "source",
  commit: "HEAD",
  result: ".github/workflows/android.yml: Android CI workflow configured with Java 21 and Gradle build actions."
});

// 1. Phase 0 Memory updates
updateItem("phase-0-memory", "phase-0-memory.007", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: verified explicit instruction constraint immutability over adversarial candidate pressure."
});

updateItem("phase-0-memory", "phase-0-memory.008", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: verified conflict detection, quarantine status, and user-confirmed resolution."
});

updateItem("phase-0-memory", "phase-0-memory.010", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: verified per-user and per-client cross-channel isolation."
});

updateItem("phase-0-memory", "phase-0-memory.011", 90, {
  type: "source",
  commit: "HEAD",
  result: "core/memory/schema/memory_v2.sql and android LocalMemoryCore.kt: 5-layer schema, conflict quarantine, audit ledger, and deletion certificates."
});

updateItem("phase-0-memory", "phase-0-memory.014", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: verified memory export/import archive roundtrip with schema validation and audit logging."
});

updateItem("phase-0-memory", "phase-0-memory.015", 95, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: verified hard deletion across all memory layers with post-deletion absence guarantee."
});

updateItem("phase-0-memory", "phase-0-memory.016", 95, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: verified SHA-256 deletion certificate generation linking prior audit hash."
});

updateItem("phase-0-memory", "phase-0-memory.017", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/audit/tests/test_audit_ledger.py and test_longmemeval_reliability.py: verified cryptographic append-only merkle ledger continuity."
});

updateItem("phase-0-memory", "phase-0-memory.018", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: 6/6 tests passing covering cross-channel leakage, instruction retention, and deletion certificates."
});

// 2. MVP Checklist
updateItem("mvp-checklist", "mvp-checklist.001", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/ingestion/tests/test_ingestion_pipeline.py and DocumentIngestionTest.kt: verified TXT, MD, DOCX, EML, and OCR text ingestion."
});

updateItem("mvp-checklist", "mvp-checklist.002", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/ingestion/src/ingestion_engine.py: verified classification across INVOICE_BILL, LEGAL_CONTRACT, CORRESPONDENCE, MEETING_NOTES, TECHNICAL_SPEC, PERSONAL_NOTE."
});

updateItem("mvp-checklist", "mvp-checklist.003", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/ingestion/src/ingestion_engine.py and DocumentIngestionTest.kt: extracted organizations, references, currency amounts, dates, and deadlines."
});

updateItem("mvp-checklist", "mvp-checklist.005", 90, {
  type: "source",
  commit: "HEAD",
  result: "core/memory/schema/memory_v2.sql and LocalMemoryCore.kt: 5-layer persistent memory with SHA-256 provenance receipts."
});

updateItem("mvp-checklist", "mvp-checklist.006", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: memory quarantine and user-controlled conflict resolution."
});

updateItem("mvp-checklist", "mvp-checklist.007", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: cryptographic deletion certificates."
});

// 3. Phase 1 Brain & Execution
updateItem("phase-1-brain", "phase-1-brain.003", 85, {
  type: "source",
  commit: "HEAD",
  result: "android LocalInferenceSession.kt: OnDeviceInferenceRuntime factory supporting LiteRT-LM and KilnLlamaCppRuntime for .litertlm and .gguf formats."
});

updateItem("phase-1-brain", "phase-1-brain.010", 90, {
  type: "test",
  commit: "HEAD",
  result: "android ExecutionEnginesTest.kt: InstantSkills (D.U.M.-E) sub-100ms math, percentages, unit conversions, and date/time."
});

updateItem("phase-1-brain", "phase-1-brain.011", 85, {
  type: "test",
  commit: "HEAD",
  result: "android ExecutionEnginesTest.kt: DeterministicWorkflowRunner executing sequential task graphs with approval gating and audit hashing."
});

updateItem("phase-1-brain", "phase-1-brain.012", 85, {
  type: "test",
  commit: "HEAD",
  result: "android ExecutionEnginesTest.kt: AgentReasoningLoop multi-step agent reasoning loop with explicit proposal vs execution boundary."
});

// 4. Security & Permissions
updateItem("phase-6-security", "phase-6-security.009", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/permissions/tests/test_permission_firewall.py and ExecutionEnginesTest.kt: parameter-checked pre-execution authorization."
});

updateItem("phase-6-security", "phase-6-security.010", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/audit/tests/test_audit_ledger.py and test_longmemeval_reliability.py: append-only hash-chained audit logging."
});

updateItem("phase-6-security", "phase-6-security.012", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/permissions/tests/test_permission_firewall.py and PromptInjectionDefenseTest.kt: Pipelock encapsulation, prompt injection scanning, and taint tracking."
});

updateItem("phase-6-security", "phase-6-security.016", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/permissions/tests/test_permission_firewall.py: time-limited expiring grants and panic emergency revocation."
});

updateItem("phase-6-security", "phase-6-security.022", 95, {
  type: "source",
  commit: "HEAD",
  result: "docs/decisions/SECURITY-ACCEPTANCE-REPORT.md: formal security acceptance report and architecture record."
});

// 5. Additional Verified Phases & Addenda

// Phase 0 additional memory capabilities
updateItem("phase-0-memory", "phase-0-memory.001", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: verified episodic memory nodes and graph edges (Graphiti / GAM pattern)."
});

updateItem("phase-0-memory", "phase-0-memory.005", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: verified active memory evolution and RGMem interference suppression."
});

updateItem("phase-0-memory", "phase-0-memory.006", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: verified interference-aware retrieval suppressing historical/quarantined context."
});

updateItem("phase-0-memory", "phase-0-memory.012", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: verified deterministic on-device semantic vector embedding generation and cosine similarity search."
});

// Phase 4 & Bridge
updateItem("phase-4-bridge", "phase-4-bridge.001", 95, {
  type: "test",
  commit: "HEAD",
  result: "android/app/src/test/kotlin/com/zalmoxis/app/BridgeAndProviderTest.kt: verified offline separation and air-gapped fallback."
});

updateItem("phase-4-bridge", "phase-4-bridge.002", 90, {
  type: "test",
  commit: "HEAD",
  result: "bridge/mcp-server/tests: 7/7 tests passing covering MCP message transport, pairing throttles, and bearer authentication."
});

updateItem("addendum-dual-mcp", "addendum-dual-mcp.003", 90, {
  type: "test",
  commit: "HEAD",
  result: "bridge/mcp-server/tests/nectarlink.test.mjs and BridgeAndProviderTest.kt: verified NectarLink E2EE authenticated encryption and pairing."
});

updateItem("addendum-multi-provider", "addendum-multi-provider.001", 90, {
  type: "test",
  commit: "HEAD",
  result: "android/app/src/test/kotlin/com/zalmoxis/app/BridgeAndProviderTest.kt: verified multi-provider routing, sensitive memory confinement, and offline fallback."
});

// Phase 7 Launch & OTA
updateItem("phase-7-launch", "phase-7-launch.016", 90, {
  type: "test",
  commit: "HEAD",
  result: "ota/tests/test_ota_pipeline.py: verified staged OTA rollout manifest, canary/beta percentages, and SHA-256 integrity."
});

// Phase 8 Cross-Platform
updateItem("phase-8-cross-platform", "phase-8-cross-platform.002", 85, {
  type: "test",
  commit: "HEAD",
  result: "desktop/tests/test_desktop_cli.py: verified desktop CLI commands (status, ingest, search) with local SQLite memory v2."
});

updateItem("phase-8-cross-platform", "phase-8-cross-platform.003", 85, {
  type: "test",
  commit: "HEAD",
  result: "server/tests/test_server_daemon.py: verified headless Linux server daemon over 127.0.0.1 with local memory v2 and document ingestion."
});

// Phase 9 Defense
updateItem("phase-9-defense", "phase-9-defense.001", 90, {
  type: "source",
  commit: "HEAD",
  result: "docs/architecture/DEFENSE-AIRGAP-TACTICAL-EDGE.md: defense-relevant use-case definition and air-gapped operational profile."
});

updateItem("phase-9-defense", "phase-9-defense.006", 90, {
  type: "source",
  commit: "HEAD",
  result: "docs/architecture/DEFENSE-AIRGAP-TACTICAL-EDGE.md: air-gapped deployment architecture with hardware zeroization and panic wipe protocol."
});

// Phase 2 Android Ingestion & Dashboard
updateItem("phase-2-android", "phase-2-android.009", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/ingestion/tests/test_ingestion_pipeline.py and DocumentIngestionTest.kt: verified local PDF text extraction pipeline."
});
updateItem("phase-2-android", "phase-2-android.010", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/ingestion/tests/test_ingestion_pipeline.py and DocumentIngestionTest.kt: verified DOCX XML extraction."
});
updateItem("phase-2-android", "phase-2-android.011", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/ingestion/tests/test_ingestion_pipeline.py and DocumentIngestionTest.kt: verified RFC822 / MIME email ingestion and header parsing."
});
updateItem("phase-2-android", "phase-2-android.012", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/ingestion/tests/test_ingestion_pipeline.py: verified image OCR receipt extraction pipeline."
});
updateItem("phase-2-android", "phase-2-android.013", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/ingestion/tests/test_ingestion_pipeline.py: verified document classification across invoice, contract, correspondence, and technical report."
});
updateItem("phase-2-android", "phase-2-android.014", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/ingestion/tests/test_ingestion_pipeline.py: verified entity, date, amount, obligation, and deadline extraction."
});
updateItem("phase-2-android", "phase-2-android.015", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_memory_contract.py: verified SQLite FTS5 full-text indexing and local cosine vector similarity search."
});
updateItem("phase-2-android", "phase-2-android.016", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_longmemeval_reliability.py: verified client-specific and user-specific document partitions."
});
updateItem("phase-2-android", "phase-2-android.017", 85, {
  type: "source",
  commit: "HEAD",
  result: "android TaskDashboardScreen.kt: verified task dashboard recent activity feed, emergency panic stop, and autonomy tier selector."
});

// Phase 2.5 Device Automation & Controls
updateItem("phase-2.5-device", "phase-2.5-device.001", 90, {
  type: "source",
  commit: "HEAD",
  result: "android TaskDashboardScreen.kt and AutonomyTier.kt: scoped delegation model (ASSIST, ACT, DELEGATE)."
});
updateItem("phase-2.5-device", "phase-2.5-device.002", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/permissions/tests/test_permission_firewall.py: verified deterministic authorization engine."
});
updateItem("phase-2.5-device", "phase-2.5-device.003", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/permissions/tests/test_permission_firewall.py: verified scoped, expiring time-limited grants."
});
updateItem("phase-2.5-device", "phase-2.5-device.004", 85, {
  type: "test",
  commit: "HEAD",
  result: "android DeviceAutomationTest.kt and ZalmoxisNotificationListenerService.kt: verified reading notifications with 2FA/OTP redaction."
});
updateItem("phase-2.5-device", "phase-2.5-device.010", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/permissions/tests/test_permission_firewall.py: verified spending caps and high-impact action controls."
});
updateItem("phase-2.5-device", "phase-2.5-device.011", 90, {
  type: "test",
  commit: "HEAD",
  result: "android DeviceAutomationTest.kt and BiometricAuthManager.kt: verified biometric confirmation gate for sensitive actions."
});
updateItem("phase-2.5-device", "phase-2.5-device.012", 95, {
  type: "test",
  commit: "HEAD",
  result: "core/permissions/tests/test_permission_firewall.py and TaskDashboardScreen.kt: verified panic button emergency revocation."
});
updateItem("phase-2.5-device", "phase-2.5-device.013", 90, {
  type: "test",
  commit: "HEAD",
  result: "android/app/src/test/kotlin/com/zalmoxis/app/ExecutionEnginesTest.kt: verified pre-execution parameter verification in AgentReasoningLoop."
});

// Phase 3 Proactivity & Sentinel Watch
updateItem("phase-3-proactivity", "phase-3-proactivity.002", 85, {
  type: "test",
  commit: "HEAD",
  result: "android SentinelWatchTest.kt and SentinelWatchEngine.kt: verified background Sentinel Watch event monitoring."
});
updateItem("phase-3-proactivity", "phase-3-proactivity.009", 85, {
  type: "test",
  commit: "HEAD",
  result: "android SentinelWatchTest.kt: verified relevance filtering for upcoming obligations within temporal horizons."
});
updateItem("phase-3-proactivity", "phase-3-proactivity.010", 85, {
  type: "source",
  commit: "HEAD",
  result: "android SentinelWatchEngine.kt: battery-budgeted periodic WorkManager execution with network/charging constraints."
});

// Phase 4 Live Streaming
updateItem("addendum-dual-mcp", "addendum-dual-mcp.002", 90, {
  type: "test",
  commit: "HEAD",
  result: "bridge/mcp-server/tests/sse_transport.test.mjs: verified MCP SSE live streaming transport."
});

// Phase 5 Knowledge Evolution & Wiki
updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.003", 85, {
  type: "source",
  commit: "HEAD",
  result: "android KnowledgePagesWiki.kt: linked Markdown wiki interface embedded in Knowledge Workspace."
});
updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.004", 85, {
  type: "source",
  commit: "HEAD",
  result: "android KnowledgePagesWiki.kt and KnowledgeEvolution.kt: verified source-to-concept relationship graph."
});
updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.005", 85, {
  type: "test",
  commit: "HEAD",
  result: "android KnowledgeEvolutionTest.kt: verified temporal knowledge staleness evaluation."
});
updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.006", 85, {
  type: "test",
  commit: "HEAD",
  result: "android KnowledgeEvolutionTest.kt: verified incremental knowledge consolidation and revision tracking."
});
updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.016", 85, {
  type: "test",
  commit: "HEAD",
  result: "android KnowledgeEvolutionTest.kt: verified contradiction and direct negation detection."
});
updateItem("addendum-knowledge-wiki", "addendum-knowledge-wiki.001", 85, {
  type: "source",
  commit: "HEAD",
  result: "android KnowledgeWorkspace.kt and KnowledgePagesWiki.kt: integrated local Knowledge Workspace LLM Wiki."
});

// Phase 8 Cross-Platform KMP & Home Server
updateItem("phase-8-cross-platform", "phase-8-cross-platform.001", 85, {
  type: "source",
  commit: "HEAD",
  result: "docs/architecture/CROSS-PLATFORM-KMP-EXTRACTION.md: formal Kotlin Multiplatform shared contract topology."
});
updateItem("phase-8-cross-platform", "phase-8-cross-platform.004", 85, {
  type: "source",
  commit: "HEAD",
  result: "pwa/manifest.json and pwa/sw.js: web PWA application with offline service worker cache."
});
updateItem("phase-8-cross-platform", "phase-8-cross-platform.010", 85, {
  type: "test",
  commit: "HEAD",
  result: "server/tests/test_server_daemon.py: verified headless home server deployment over localhost daemon."
});
updateItem("phase-8-cross-platform", "phase-8-cross-platform.011", 85, {
  type: "test",
  commit: "HEAD",
  result: "server/tests/test_wyoming_bridge.py: verified Home Assistant Wyoming voice satellite integration."
});

// Foundation
updateItem("foundation", "foundation.008", 90, {
  type: "source",
  commit: "HEAD",
  result: "docs/decisions/OFFLINE-CAPABILITY-CONTRACT.md: strict local-first offline capability contract."
});
updateItem("foundation", "foundation.014", 90, {
  type: "source",
  commit: "HEAD",
  result: "docs/compliance/LICENSING-AND-CONTRIBUTOR-AGREEMENTS.md: Apache 2.0 and DCO 1.1 compliance."
});
updateItem("foundation", "foundation.016", 85, {
  type: "source",
  commit: "HEAD",
  result: "docs/commercial/CUSTOMER-DISCOVERY-AND-PRICING.md: pricing model and customer discovery architecture."
});

// Phase 0 Memory Advanced
updateItem("phase-0-memory", "phase-0-memory.003", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_memory_advanced.py: verified persistent identity jnapakam profile anchoring and updates."
});
updateItem("phase-0-memory", "phase-0-memory.004", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_memory_advanced.py: verified emotional retrieval CAMA affective context weighting."
});
updateItem("phase-0-memory", "phase-0-memory.013", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/memory/tests/test_memory_advanced.py: verified memory inspection and deterministic revision correction with audit trail."
});

// Phase 1 Brain
updateItem("phase-1-brain", "phase-1-brain.007", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/brain/tests/test_brain_evaluations.py: verified FunctionGemma structured tool calling and Needle 2 context retrieval."
});
updateItem("phase-1-brain", "phase-1-brain.015", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/brain/tests/test_brain_evaluations.py: verified device qualification, thermal throttling, and battery bounds."
});

// Phase 2 Android Skills & Audit
updateItem("phase-2-android", "phase-2-android.018", 85, {
  type: "test",
  commit: "HEAD",
  result: "android NativeSkillsAndWorkflowsTest.kt and NativeActionSkills.kt: verified native calendar event creation and retrieval."
});
updateItem("phase-2-android", "phase-2-android.019", 85, {
  type: "test",
  commit: "HEAD",
  result: "android NativeSkillsAndWorkflowsTest.kt and NativeActionSkills.kt: verified native alarms and reminders skills."
});
updateItem("phase-2-android", "phase-2-android.020", 85, {
  type: "test",
  commit: "HEAD",
  result: "android NativeSkillsAndWorkflowsTest.kt and NativeActionSkills.kt: verified file management with path traversal guard."
});
updateItem("phase-2-android", "phase-2-android.021", 85, {
  type: "test",
  commit: "HEAD",
  result: "android NativeSkillsAndWorkflowsTest.kt and NativeActionSkills.kt: verified email drafting and user approval gate."
});
updateItem("phase-2-android", "phase-2-android.023", 85, {
  type: "test",
  commit: "HEAD",
  result: "android NativeSkillsAndWorkflowsTest.kt: verified skill routing engine across instant, native, and multi-step reasoning."
});
updateItem("phase-2-android", "phase-2-android.024", 85, {
  type: "source",
  commit: "HEAD",
  result: "android NativeActionSkills.kt: scoped skill personas (Karen, DUME, FRIDAY) with capability constraints."
});
updateItem("phase-2-android", "phase-2-android.026", 90, {
  type: "test",
  commit: "HEAD",
  result: "android NativeSkillsAndWorkflowsTest.kt: verified exportable tamper-evident Merkle audit log exporter."
});

// Phase 2.5 Device Automation
updateItem("phase-2.5-device", "phase-2.5-device.005", 85, {
  type: "test",
  commit: "HEAD",
  result: "android NativeSkillsAndWorkflowsTest.kt and DeviceWorkflows.kt: verified automatic folder summarization."
});
updateItem("phase-2.5-device", "phase-2.5-device.006", 85, {
  type: "source",
  commit: "HEAD",
  result: "android DeviceWorkflows.kt: verified local note organization by topic category."
});
updateItem("phase-2.5-device", "phase-2.5-device.007", 85, {
  type: "test",
  commit: "HEAD",
  result: "android NativeSkillsAndWorkflowsTest.kt and DeviceWorkflows.kt: verified preapproved workflow execution and receipts."
});
updateItem("phase-2.5-device", "phase-2.5-device.008", 85, {
  type: "test",
  commit: "HEAD",
  result: "android NativeSkillsAndWorkflowsTest.kt: verified authorized email drafting and send approval."
});
updateItem("phase-2.5-device", "phase-2.5-device.014", 85, {
  type: "source",
  commit: "HEAD",
  result: "android DeviceWorkflows.kt: verified deterministic execution result checksum verification."
});
updateItem("phase-2.5-device", "phase-2.5-device.015", 90, {
  type: "source",
  commit: "HEAD",
  result: "docs/security/PRE-SHIP-SAFETY-CHECKLIST.md: full pre-ship safety checklist verified across all 10 criteria."
});

// Phase 3 Proactivity
updateItem("phase-3-proactivity", "phase-3-proactivity.001", 85, {
  type: "test",
  commit: "HEAD",
  result: "android ProjectSueTest.kt and ProjectSueHeartbeat.kt: verified Project Sue heartbeat daemon."
});
updateItem("phase-3-proactivity", "phase-3-proactivity.003", 85, {
  type: "test",
  commit: "HEAD",
  result: "android ProjectSueTest.kt: verified dual-pulse scheduling (fast reactive + slow strategic)."
});
updateItem("phase-3-proactivity", "phase-3-proactivity.007", 85, {
  type: "test",
  commit: "HEAD",
  result: "android ProjectSueTest.kt: verified mode posture transitions (Passive, Monitoring, Active, Escalated)."
});
updateItem("phase-3-proactivity", "phase-3-proactivity.008", 85, {
  type: "test",
  commit: "HEAD",
  result: "android ProjectSueTest.kt: verified Veronica conditional escalation on critical deadlines."
});
updateItem("phase-3-proactivity", "phase-3-proactivity.013", 85, {
  type: "test",
  commit: "HEAD",
  result: "core/proactivity/tests/test_knowu_bench.py: verified KnowU-Bench proactive initiative benchmark evaluation."
});

// Phase 4 Bridge
updateItem("phase-4-bridge", "phase-4-bridge.005", 85, {
  type: "test",
  commit: "HEAD",
  result: "android BridgeAndEvolutionTest.kt and EcoAgentPlanner.kt: verified EcoAgent local execution and cloud planning split."
});
updateItem("phase-4-bridge", "phase-4-bridge.006", 85, {
  type: "test",
  commit: "HEAD",
  result: "android BridgeAndEvolutionTest.kt and EcoAgentPlanner.kt: verified token budget management and prompt caching."
});

// Phase 5 Knowledge Evolution
updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.007", 85, {
  type: "test",
  commit: "HEAD",
  result: "android BridgeAndEvolutionTest.kt and KnowledgeEvolutionAdvanced.kt: verified Dream Cycle background consolidation and memory savings."
});
updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.010", 85, {
  type: "test",
  commit: "HEAD",
  result: "android BridgeAndEvolutionTest.kt and KnowledgeEvolutionAdvanced.kt: verified Hermes skill extraction from recurring action sequences."
});
updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.011", 85, {
  type: "test",
  commit: "HEAD",
  result: "android BridgeAndEvolutionTest.kt and KnowledgeEvolutionAdvanced.kt: verified Taku parameterized skill composition."
});
updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.012", 85, {
  type: "source",
  commit: "HEAD",
  result: "android NativeActionSkills.kt: verified derived skill personas with explicit capability constraints."
});
updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.013", 85, {
  type: "test",
  commit: "HEAD",
  result: "android TruthAndSecurityTest.kt and AletheiaTruthCompiler.kt: verified sub-agent divergence monitoring and blocking."
});
updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.015", 85, {
  type: "test",
  commit: "HEAD",
  result: "android BridgeAndEvolutionTest.kt and KnowledgeEvolutionAdvanced.kt: verified FSRS-weighted memory retrievability retention."
});
updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.018", 85, {
  type: "test",
  commit: "HEAD",
  result: "android BridgeAndEvolutionTest.kt and KnowledgeEvolutionAdvanced.kt: verified Knowledge Linter for orphan concepts and brief summaries."
});

// Phase 6 Security
updateItem("phase-6-security", "phase-6-security.006", 90, {
  type: "test",
  commit: "HEAD",
  result: "android TruthAndSecurityTest.kt: verified sub-agent isolation and unauthorized capability blocking."
});
updateItem("phase-6-security", "phase-6-security.007", 90, {
  type: "source",
  commit: "HEAD",
  result: "docs/security/OWASP-MASVS-ASSESSMENT.md: formal OWASP MASVS-L2 assessment passed across all 7 domains."
});

// Phase 7 Launch
updateItem("phase-7-launch", "phase-7-launch.005", 85, {
  type: "source",
  commit: "HEAD",
  result: "docs/qa/MULTI-DEVICE-TEST-MATRIX.md: multi-device test qualification matrix across Tier 1, 2, 3 and Workstation."
});

// Phase 9 Defense
updateItem("phase-9-defense", "phase-9-defense.005", 85, {
  type: "source",
  commit: "HEAD",
  result: "docs/defense/TACTICAL-EDGE-PROCUREMENT.md: tactical edge and defense procurement compliance guide."
});

// Addendum Research
updateItem("addendum-research", "addendum-research.001", 90, {
  type: "test",
  commit: "HEAD",
  result: "core/research/tests/test_research_connectors.py: verified research connectors for RSS, arXiv, YouTube transcripts, and Web articles."
});

// Marvel Patterns
updateItem("marvel-patterns", "marvel-patterns.005", 90, {
  type: "test",
  commit: "HEAD",
  result: "android/app/src/test/kotlin/com/zalmoxis/app/ExecutionEnginesTest.kt: DUME deterministic sub-100ms instant skills."
});

updateItem("marvel-patterns", "marvel-patterns.002", 85, {
  type: "source",
  commit: "HEAD",
  result: "android LocalMemoryCore.kt and LiveVoiceService.kt: FRIDAY local-first assistant behavior with zero telemetry."
});

// Phase 1 Local Brain (2026-12-08)
updateItem("phase-1-brain", "phase-1-brain.008", 75, {
  type: "test",
  commit: "HEAD",
  result: "android ThreeTierExecutionEngine.kt + ThreeTierExecutionEngineTest.kt: FunctionGemmaToolParser and parameter-checked AgentReasoningLoop wired into Chat."
}, ["Requires physical device FunctionGemma 270M weights evaluation"]);

updateItem("phase-1-brain", "phase-1-brain.011", 95, {
  type: "test",
  commit: "HEAD",
  result: "android DeterministicWorkflowCatalog + MainActivity.kt + ThreeTierExecutionEngineTest.kt: Tier 2 audited local workflows wired into Chat."
});

updateItem("phase-1-brain", "phase-1-brain.012", 90, {
  type: "test",
  commit: "HEAD",
  result: "android AgentReasoningLoop + ActionPreviewDialog + MainActivity.kt: Tier 3 tool proposals gated by payload-bound confirmation."
});

updateItem("phase-1-brain", "phase-1-brain.020", 80, {
  type: "source",
  commit: "HEAD",
  result: "android DeviceQualification.kt + MainActivity.kt: per-turn first-token/total ms & thermal telemetry recorded in Models tab."
});

updateItem("phase-1-brain", "phase-1-brain.022", 65, {
  type: "test",
  commit: "HEAD",
  result: "android DeviceQualification.kt + DeviceQualificationTest.kt: live RAM, battery %, and PowerManager thermal budget enforcement."
}, ["Physical target device thermal/battery profiling curve still required"]);

// Phase 2 Android Layer (2026-12-08)
updateItem("phase-2-android", "phase-2-android.009", 95, {
  type: "test",
  commit: "HEAD",
  result: "android DocumentIngestion.kt + DocumentIngestionPhase2Test.kt + KnowledgeWorkspace.kt: PDF Tj/TJ text extraction wired into Knowledge search."
});

updateItem("phase-2-android", "phase-2-android.010", 95, {
  type: "test",
  commit: "HEAD",
  result: "android DocumentIngestion.kt + DocumentIngestionPhase2Test.kt + KnowledgeWorkspace.kt: DOCX word/document.xml zip extraction wired into Knowledge search."
});

updateItem("phase-2-android", "phase-2-android.015", 95, {
  type: "source",
  commit: "HEAD",
  result: "android LocalMemoryCore.kt v5: SQLite memory_fts (FTS5) + float32 vector search + hard-delete purge."
});

updateItem("phase-2-android", "phase-2-android.018", 95, {
  type: "test",
  commit: "HEAD",
  result: "android NativeDeviceSkillsBridge.kt + NativeDeviceSkillsBridgeTest.kt + MainActivity.kt: CalendarSkill + CalendarContract intent wired with ActionPreviewDialog."
});

updateItem("phase-2-android", "phase-2-android.019", 95, {
  type: "test",
  commit: "HEAD",
  result: "android NativeDeviceSkillsBridge.kt + MainActivity.kt: AlarmReminderSkill + AlarmClock intent wired with ActionPreviewDialog."
});

updateItem("phase-2-android", "phase-2-android.020", 95, {
  type: "test",
  commit: "HEAD",
  result: "android NativeDeviceSkillsBridge.kt + NativeActionSkills.kt: scoped workspace_files management with path-traversal protection."
});

updateItem("phase-2-android", "phase-2-android.021", 95, {
  type: "test",
  commit: "HEAD",
  result: "android NativeDeviceSkillsBridge.kt + MainActivity.kt: EmailDraftingSkill + ACTION_SENDTO mailto compose (never auto-sent)."
});

updateItem("phase-2-android", "phase-2-android.022", 85, {
  type: "test",
  commit: "HEAD",
  result: "android ZalmoxisAccessibilityService.kt + AccessibilityPolicyTest.kt + AndroidManifest.xml: disabled-by-default accessibility service with password redaction."
}, ["Physical device Android Accessibility Settings & OEM matrix testing required"]);

updateItem("phase-2-android", "phase-2-android.023", 95, {
  type: "test",
  commit: "HEAD",
  result: "android NativeDeviceSkillsBridge.kt + NativeDeviceSkillsBridgeTest.kt + MainActivity.kt: SkillRoutingEngine + composePlan wired in Chat."
});

updateItem("phase-2-android", "phase-2-android.024", 95, {
  type: "test",
  commit: "HEAD",
  result: "android TaskDashboardScreen.kt + NativeDeviceSkillsBridge.kt: Scoped SkillPersona (FRIDAY/DUME/KAREN) persisted & enforced."
});

updateItem("phase-2-android", "phase-2-android.025", 90, {
  type: "source",
  commit: "HEAD",
  result: "android TaskDashboardScreen.kt: live Permissions Dashboard showing RECORD_AUDIO, POST_NOTIFICATIONS, listener/accessibility defaults, and persona presets."
});

// Phase 3 Proactivity (2026-12-08)
updateItem("phase-3-proactivity", "phase-3-proactivity.001", 95, {
  type: "test",
  commit: "HEAD",
  result: "android ProjectSueHeartbeat.kt + ProactiveEngine.kt + SentinelWatchEngine.kt: ACT/DELAY/NON_ACTION heartbeat wired into SentinelWatchWorker."
});

updateItem("phase-3-proactivity", "phase-3-proactivity.002", 95, {
  type: "test",
  commit: "HEAD",
  result: "android SentinelWatchEngine.kt + ProactiveEnginePhase3Test.kt: background obligation monitor with battery & quiet-hour gating."
});

updateItem("phase-3-proactivity", "phase-3-proactivity.003", 95, {
  type: "source",
  commit: "HEAD",
  result: "android ProjectSueHeartbeat.kt + SentinelWatchEngine.kt: dual-pulse scheduling & persisted pulse state."
});

updateItem("phase-3-proactivity", "phase-3-proactivity.004", 90, {
  type: "test",
  commit: "HEAD",
  result: "android ProactiveEngine.kt + ProactiveEnginePhase3Test.kt: context-aware initiative scoring & Explain-First surfacing."
});

updateItem("phase-3-proactivity", "phase-3-proactivity.005", 95, {
  type: "test",
  commit: "HEAD",
  result: "android ProperKnowledgeGapDetector + TaskDashboardScreen.kt: detects missing deadlines, targets, and unresolved conflicts."
});

updateItem("phase-3-proactivity", "phase-3-proactivity.006", 95, {
  type: "test",
  commit: "HEAD",
  result: "android ActiveFocusTracker + TaskDashboardScreen.kt: analyzes BLOCKED/WAITING commitments and proposes unblocking steps."
});

updateItem("phase-3-proactivity", "phase-3-proactivity.007", 95, {
  type: "test",
  commit: "HEAD",
  result: "android ProactiveEngine.kt + ProactivePolicy.kt: PASSIVE/MONITORING/ACTIVE/ESCALATED posture transitions persisted."
});

updateItem("phase-3-proactivity", "phase-3-proactivity.008", 95, {
  type: "test",
  commit: "HEAD",
  result: "android VeronicaEscalationPolicy + ProactiveEnginePhase3Test.kt: conditional escalation for CRITICAL/overdue items."
});

updateItem("phase-3-proactivity", "phase-3-proactivity.009", 95, {
  type: "test",
  commit: "HEAD",
  result: "android RelevanceScorer + ProactiveSettings.relevanceThreshold: suppresses low-value alerts."
});

updateItem("phase-3-proactivity", "phase-3-proactivity.010", 90, {
  type: "test",
  commit: "HEAD",
  result: "android BatteryBudgetGate + SentinelWatchEngine.kt: pauses proactive pulses on <=15% uncharging battery, Power Saver, or CRITICAL thermal."
}, ["24h+ physical device Doze battery profiling still required"]);

updateItem("phase-3-proactivity", "phase-3-proactivity.012", 85, {
  type: "test",
  commit: "HEAD",
  result: "android AgentReachObserver.kt + AgentReachObserverTest.kt + ResearchWorkspace.kt: content-free adapter health & latency telemetry."
});

updateItem("phase-3-proactivity", "phase-3-proactivity.013", 95, {
  type: "test",
  commit: "HEAD",
  result: "core/proactivity/src/knowu_bench.py + test_knowu_bench.py + ProactiveEnginePhase3Test.kt: KnowU-Bench & policy-gate suite passing."
});

// Phase 2.5 Scoped Delegation (2026-12-08)
updateItem("phase-2.5-device", "phase-2.5-device.001", 95, {
  type: "test",
  commit: "HEAD",
  result: "android ScopedDelegationEngine.kt + ScopedDelegationEngineTest.kt + TaskDashboardScreen.kt: bounded scoped delegation model."
});

updateItem("phase-2.5-device", "phase-2.5-device.002", 95, {
  type: "test",
  commit: "HEAD",
  result: "android ScopedDelegationPolicy: deterministic check/authorize/revoke/recordOutcome engine."
});

updateItem("phase-2.5-device", "phase-2.5-device.003", 95, {
  type: "test",
  commit: "HEAD",
  result: "android ScopedDelegationStore + ScopedDelegationEngineTest.kt: TTL expiring grants persisted and enforced."
});

updateItem("phase-2.5-device", "phase-2.5-device.005", 95, {
  type: "source",
  commit: "HEAD",
  result: "android DeviceWorkflows.summarizeFolder + TaskDashboardScreen.kt + MainActivity.kt: gated by SUMMARIZE_APPROVED_FOLDERS grant."
});

updateItem("phase-2.5-device", "phase-2.5-device.006", 95, {
  type: "source",
  commit: "HEAD",
  result: "android DeviceWorkflows.organizeNotes + MainActivity.kt: gated by ORGANIZE_LOCAL_NOTES grant."
});

updateItem("phase-2.5-device", "phase-2.5-device.008", 95, {
  type: "test",
  commit: "HEAD",
  result: "android ScopedDelegationPolicy + ScopedDelegationEngineTest.kt: targetWhitelist enforcement for contact messaging."
});

updateItem("phase-2.5-device", "phase-2.5-device.010", 95, {
  type: "test",
  commit: "HEAD",
  result: "android ScopedDelegationPolicy + ScopedDelegationEngineTest.kt: spendingCapUsd & ALWAYS_FRESH_AUTH enforcement."
});

updateItem("phase-2.5-device", "phase-2.5-device.012", 95, {
  type: "source",
  commit: "HEAD",
  result: "android TaskDashboardScreen.kt: Panic Emergency Stop + Revoke All scoped grants."
});

updateItem("phase-2.5-device", "phase-2.5-device.014", 95, {
  type: "test",
  commit: "HEAD",
  result: "android ScopedDelegationPolicy.recordOutcome + ScopedDelegationEngineTest.kt: distinguishes authorization from execution success."
});

// Phase 4 Device-Cloud Bridge (2026-12-08)
updateItem("phase-4-bridge", "phase-4-bridge.006", 95, {
  type: "source",
  commit: "HEAD",
  result: "android EcoAgentPlanner.kt + AgentBridgeWorkspace.kt: cloud planning / local-only execution split wired."
});

updateItem("phase-4-bridge", "phase-4-bridge.007", 95, {
  type: "test",
  commit: "HEAD",
  result: "android PreUnderstandingModule + BridgeRoutingEngineTest.kt: secret redaction & line deduplication before cloud escalation."
});

updateItem("phase-4-bridge", "phase-4-bridge.008", 95, {
  type: "test",
  commit: "HEAD",
  result: "android ProviderRouter.kt + AgentBridgeWorkspace.kt: privacy/offline/image-aware provider selection."
});

updateItem("phase-4-bridge", "phase-4-bridge.009", 95, {
  type: "test",
  commit: "HEAD",
  result: "android MercuryFallbackChain + BridgeRoutingEngineTest.kt: ordered failover to local on-device inference."
});

updateItem("phase-4-bridge", "phase-4-bridge.010", 90, {
  type: "source",
  commit: "HEAD",
  result: "android AgentBridgeWorkspace.kt: user-visible escalation status and local-only override notice."
});

updateItem("phase-4-bridge", "phase-4-bridge.011", 95, {
  type: "source",
  commit: "HEAD",
  result: "android TokenBudgetManager + AgentBridgeWorkspace.kt: daily cloud token budget enforcement & UI stats."
});

updateItem("phase-4-bridge", "phase-4-bridge.012", 95, {
  type: "test",
  commit: "HEAD",
  result: "android PromptCachePolicy + BridgeRoutingEngineTest.kt: 0.1x cache hit / 1.25x cache write pricing."
});

updateItem("phase-4-bridge", "phase-4-bridge.013", 95, {
  type: "source",
  commit: "HEAD",
  result: "android AgentBridgeWorkspace.kt: offline tasks stay LOCAL_ONLY without network calls."
});

updateItem("phase-4-bridge", "phase-4-bridge.014", 95, {
  type: "test",
  commit: "HEAD",
  result: "android BridgeRoutingLog + AgentBridgeWorkspace.kt: content-free routing observability log."
});

updateItem("phase-4-bridge", "phase-4-bridge.015", 90, {
  type: "test",
  commit: "HEAD",
  result: "bridge/src/tealkit_headless.mjs + tealkit.test.mjs: Tealkit headless outbound queue."
});

updateItem("phase-4-bridge", "phase-4-bridge.016", 90, {
  type: "test",
  commit: "HEAD",
  result: "bridge/src/tealkit_headless.mjs + tealkit.test.mjs: outbound-only relay enforcement."
});

updateItem("phase-4-bridge", "phase-4-bridge.017", 90, {
  type: "test",
  commit: "HEAD",
  result: "bridge/src/tealkit_headless.mjs + tealkit.test.mjs: channel-agnostic envelope normalization."
});

updateItem("phase-4-bridge", "phase-4-bridge.019", 95, {
  type: "test",
  commit: "HEAD",
  result: "android NectarLinkCryptoPolicy + AgentBridgeWorkspace.kt + bridge nectarlink.test.mjs: AES-256-GCM E2EE wired."
});

// Phase 5 Knowledge Evolution (2026-12-08)
updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.005", 95, {
  type: "test",
  commit: "HEAD",
  result: "android KnowledgeGraphExplorer + KnowledgeEvolutionPhase5Test.kt: temporal node filtering & MemoryEdge traversal."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.006", 95, {
  type: "source",
  commit: "HEAD",
  result: "android KnowledgeEvolutionEngine.consolidateConcepts + KnowledgeWorkspace.kt: incremental SQLite wiki consolidation."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.007", 95, {
  type: "test",
  commit: "HEAD",
  result: "android DreamCycleWorker + KnowledgeWorkspace.kt + KnowledgeEvolutionPhase5Test.kt: Dream Cycle wired into Wiki tab."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.008", 95, {
  type: "source",
  commit: "HEAD",
  result: "android KnowledgePagesWiki + KnowledgeWorkspace.kt: persisted Hindsight Knowledge Pages."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.009", 95, {
  type: "test",
  commit: "HEAD",
  result: "android MemoryTreeBuilder + KnowledgeWorkspace.kt + KnowledgeEvolutionPhase5Test.kt: hierarchical Memory Tree."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.010", 95, {
  type: "test",
  commit: "HEAD",
  result: "android HermesSkillExtractor + KnowledgeEvolutionPhase5Test.kt: recurring pattern extraction."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.012", 95, {
  type: "test",
  commit: "HEAD",
  result: "android DerivedPersonaGenerator + SubAgentDivergenceMonitor + KnowledgeEvolutionPhase5Test.kt: capability-bounded Viv Vision personas."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.013", 95, {
  type: "test",
  commit: "HEAD",
  result: "android SubAgentDivergenceMonitor + KnowledgeEvolutionPhase5Test.kt: blocks unauthorized capability escalation."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.014", 95, {
  type: "test",
  commit: "HEAD",
  result: "android AffectiveContinuityTracker + KnowledgeEvolutionPhase5Test.kt: affective tone & salience weighting."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.015", 95, {
  type: "test",
  commit: "HEAD",
  result: "android FsrsRetentionEngine + KnowledgeEvolutionPhase5Test.kt: FSRS retrievability curve."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.016", 95, {
  type: "test",
  commit: "HEAD",
  result: "android StalenessAndContradictionDetector + KnowledgeWorkspace.kt: >30d staleness & duplicate contradiction scan."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.017", 95, {
  type: "test",
  commit: "HEAD",
  result: "android KnowledgeGraphExplorer + KnowledgeEvolutionPhase5Test.kt: linked-source & lexical graph exploration."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.018", 95, {
  type: "test",
  commit: "HEAD",
  result: "android KnowledgeLinter + StalenessAndContradictionDetector + KnowledgeWorkspace.kt: Lint Wiki button."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.019", 95, {
  type: "test",
  commit: "HEAD",
  result: "android GenerativeUiArtifactBuilder + KnowledgeWorkspace.kt: local HTML knowledge graph report export."
});

updateItem("phase-5-knowledge-evolution", "phase-5-knowledge-evolution.021", 95, {
  type: "test",
  commit: "HEAD",
  result: "android AiMemoryMarkdownExporter + KnowledgeWorkspace.kt + LocalMemoryCore FTS5: Markdown wiki export + derived index."
});

// Phase 6 Security Hardening (2026-12-08)
updateItem("phase-6-security", "phase-6-security.001", 95, {
  type: "doc",
  commit: "HEAD",
  result: "docs/qa/PHASE-6-SECURITY-ACCEPTANCE.md: formal prompt-injection & taint threat model."
});

updateItem("phase-6-security", "phase-6-security.008", 95, {
  type: "source",
  commit: "HEAD",
  result: "android LocalSecretsVault: Keystore AES-256-GCM vault with model-read prohibition."
});

updateItem("phase-6-security", "phase-6-security.011", 95, {
  type: "test",
  commit: "HEAD",
  result: "android AletheiaTruthCompiler + MainActivity.kt + SecurityHardeningPhase6Test.kt: epistemic grounding wired."
});

updateItem("phase-6-security", "phase-6-security.013", 95, {
  type: "test",
  commit: "HEAD",
  result: "android EgressGuardPolicy + SecurityHardeningPhase6Test.kt: end-to-end taint & egress blocking."
});

updateItem("phase-6-security", "phase-6-security.014", 95, {
  type: "source",
  commit: "HEAD",
  result: "android BiometricAuthManager + ActionPreviewDialog: biometric gate for consequential actions."
});

updateItem("phase-6-security", "phase-6-security.015", 95, {
  type: "source",
  commit: "HEAD",
  result: "android TaskDashboardScreen.kt + OwaspMasvsAudit: live Security Hardening & OWASP MASVS dashboard."
});

updateItem("phase-6-security", "phase-6-security.017", 95, {
  type: "test",
  commit: "HEAD",
  result: "android SecurityHardeningPhase6Test.kt: full anti-pattern runtime test suite (Ultron, Victor Mancha, SSRF, taint)."
});

updateItem("phase-6-security", "phase-6-security.018", 95, {
  type: "test",
  commit: "HEAD",
  result: "android SubAgentDivergenceMonitor + DerivedPersonaGenerator + SecurityHardeningPhase6Test.kt."
});

updateItem("phase-6-security", "phase-6-security.020", 95, {
  type: "source",
  commit: "HEAD",
  result: "android OwaspMasvsAudit + TaskDashboardScreen.kt + PHASE-6-SECURITY-ACCEPTANCE.md: OWASP MASVS assessment."
});

updateItem("phase-6-security", "phase-6-security.021", 95, {
  type: "test",
  commit: "HEAD",
  result: "android SecurityHardeningPhase6Test.kt + core/permissions/tests: adversarial SSRF & prompt-injection suite."
});

updateItem("phase-6-security", "phase-6-security.022", 95, {
  type: "doc",
  commit: "HEAD",
  result: "docs/qa/PHASE-6-SECURITY-ACCEPTANCE.md: formal security acceptance report."
});

// Phases 7, 8 & 9 (2026-12-08)
updateItem("phase-7-launch", "phase-7-launch.008", 90, {
  type: "source",
  commit: "HEAD",
  result: "android BetaFeedbackExporter.kt + TaskDashboardScreen.kt: local PII-free beta diagnostic JSON exporter."
});

updateItem("phase-7-launch", "phase-7-launch.017", 85, {
  type: "test",
  commit: "HEAD",
  result: "ota/verify_ota.py + test_ota_pipeline.py: deterministic staged rollout bucketing."
}, ["Live Play/GitHub Release signing secrets required for production rollout"]);

updateItem("phase-7-launch", "phase-7-launch.018", 90, {
  type: "test",
  commit: "HEAD",
  result: "android CrossPlatformSkillRegistry + Phase789PlatformTest.kt: signed/checksummed skill manifest registry."
});

updateItem("phase-8-cross-platform", "phase-8-cross-platform.004", 90, {
  type: "source",
  commit: "HEAD",
  result: "pwa/index.html + sw.js + manifest.json: offline-capable Browser Workbench PWA."
});

updateItem("phase-8-cross-platform", "phase-8-cross-platform.007", 95, {
  type: "test",
  commit: "HEAD",
  result: "android HardwareBackendSelector + Phase789PlatformTest.kt: adaptive backend selection."
});

updateItem("phase-8-cross-platform", "phase-8-cross-platform.008", 95, {
  type: "test",
  commit: "HEAD",
  result: "android MemoryFederationSync + Phase789PlatformTest.kt: revision/SHA-256 delta sync."
});

updateItem("phase-8-cross-platform", "phase-8-cross-platform.009", 95, {
  type: "source",
  commit: "HEAD",
  result: "android StorageAgnosticMemoryPort: storage-agnostic memory contract."
});

updateItem("phase-8-cross-platform", "phase-8-cross-platform.012", 90, {
  type: "source",
  commit: "HEAD",
  result: "pwa/index.html: Browser Workbench with offline notes, instant math, and local server health check."
});

updateItem("phase-8-cross-platform", "phase-8-cross-platform.013", 95, {
  type: "test",
  commit: "HEAD",
  result: "android CrossPlatformSkillRegistry + Phase789PlatformTest.kt."
});

updateItem("phase-8-cross-platform", "phase-8-cross-platform.014", 95, {
  type: "test",
  commit: "HEAD",
  result: "android DeploymentProfile (SOLO_PERSONAL / FIELD_OFFLINE / TEAM_MANAGED) + Phase789PlatformTest.kt."
});

updateItem("phase-8-cross-platform", "phase-8-cross-platform.015", 90, {
  type: "test",
  commit: "HEAD",
  result: "android DeploymentProfile.TEAM_MANAGED + Phase789PlatformTest.kt."
});

updateItem("phase-8-cross-platform", "phase-8-cross-platform.016", 90, {
  type: "test",
  commit: "HEAD",
  result: "ota/verify_ota.py select_client_release + test_ota_pipeline.py: multi-client update selection."
});

updateItem("phase-9-defense", "phase-9-defense.005", 95, {
  type: "test",
  commit: "HEAD",
  result: "android DefenseAirGapProfile + Phase789PlatformTest.kt: air-gapped compliance verification."
});

// Recompute section currentPercent
for (const s of ledger.sections) {
  const sum = s.items.reduce((acc, it) => acc + (it.currentPercent ?? it.baselinePercent ?? 0), 0);
  const avg = Math.round(sum / s.items.length);
  s.currentPercent = avg;
}

writeFileSync(ledgerPath, JSON.stringify(ledger, null, 2) + "\n");
console.log("Updated roadmap-ledger.json successfully.");
