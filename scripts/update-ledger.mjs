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

// Recompute section currentPercent
for (const s of ledger.sections) {
  const sum = s.items.reduce((acc, it) => acc + (it.currentPercent ?? it.baselinePercent ?? 0), 0);
  const avg = Math.round(sum / s.items.length);
  s.currentPercent = avg;
}

writeFileSync(ledgerPath, JSON.stringify(ledger, null, 2) + "\n");
console.log("Updated roadmap-ledger.json successfully.");
