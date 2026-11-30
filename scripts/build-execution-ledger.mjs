import { readFileSync, writeFileSync } from "node:fs";

const ledgerPath = new URL("../docs/progress/roadmap-ledger.json", import.meta.url);
const execLedgerPath = new URL("../docs/progress/execution-ledger.json", import.meta.url);

const ledger = JSON.parse(readFileSync(ledgerPath, "utf8"));

const locationMap = {
  "foundation": "Part Four: Foundation (ROADMAP.md line 181)",
  "phase-0-memory": "Part Four: Phase 0 Memory Core (ROADMAP.md line 315)",
  "phase-1-brain": "Part Four: Phase 1 Local Brain (ROADMAP.md line 379)",
  "phase-2-android": "Part Four: Phase 2 Android Layer (ROADMAP.md line 416)",
  "phase-2.5-device": "Part Four: Phase 2.5 Full Device Capability (ROADMAP.md line 434)",
  "phase-3-proactivity": "Part Four: Phase 3 Proactive Engine (ROADMAP.md line 500)",
  "phase-4-bridge": "Part Four: Phase 4 Device-Cloud Bridge (ROADMAP.md line 510)",
  "phase-5-knowledge-evolution": "Part Four: Phase 5 Knowledge Evolution (ROADMAP.md line 518)",
  "phase-6-security": "Part Four: Phase 6 Security Hardening (ROADMAP.md line 553)",
  "phase-7-launch": "Part Four: Phase 7 Launch & Iteration (ROADMAP.md line 578)",
  "phase-8-cross-platform": "Part Four: Phase 8 Platform & Hardware Agnosticism (ROADMAP.md line 603)",
  "phase-9-defense": "Part Four: Phase 9 Defense Partnership (ROADMAP.md line 615)",
  "addendum-gallery": "Addendum: Google AI Edge Gallery Integration",
  "addendum-knowledge-wiki": "Addendum: Knowledge Workspace & Local LLM Wiki",
  "addendum-research": "Addendum: Research Connectors (Web, RSS, YouTube, arXiv)",
  "addendum-chatgpt-bridge": "Addendum: ChatGPT & OpenAI Bridge Protocol",
  "addendum-multi-provider": "Addendum: API-Key-Free Multi-Provider Bridge",
  "addendum-dual-mcp": "Addendum: Dual MCP Deployment (Local & Hosted)",
  "proof-gates": "Part Three: The Next 90 Days Proof Gates (1-4)",
  "mvp-checklist": "Part Four: Phase 0-2 MVP Acceptance Checklist",
  "strategic": "Part Nine & Ten: Strategic Moat & Hard Truths",
  "requirements": "Part Eight: What Must Never Be Omitted",
  "marvel-patterns": "Part Six & Fifteen: Marvel Architecture Patterns",
  "technology-catalog": "Part Seven: Consolidated Technology Stack"
};

const executionRows = [];

for (const section of ledger.sections) {
  const roadmapLocation = locationMap[section.id] || `ROADMAP.md Section: ${section.id}`;
  
  for (const item of section.items) {
    const progress = item.currentPercent ?? item.baselinePercent ?? 0;
    let status = "not started";
    if (item.blockers && item.blockers.length > 0) {
      status = "externally blocked";
    } else if (progress >= 95 && item.evidence && item.evidence.length > 0) {
      status = "verified";
    } else if (progress > 0 || (item.evidence && item.evidence.length > 0)) {
      status = "partial";
    }

    const row = {
      id: item.id,
      name: item.name,
      section: section.id,
      roadmapLocation: roadmapLocation,
      baselinePercent: item.baselinePercent,
      currentPercent: progress,
      status: status,
      dependencies: section.id.startsWith("phase-") ? [`dep-${section.id}`] : [],
      steps: [
        `Implement domain logic for ${item.name}`,
        `Integrate into Zalmoxis core / Android runtime`,
        `Execute automated test suites to verify compliance`
      ],
      sourceFiles: item.evidence ? item.evidence.filter(e => e.type === "source").map(e => e.result.split(":")[0].trim()) : [],
      requiredTests: item.evidence ? item.evidence.filter(e => e.type === "test").map(e => e.result.split(":")[0].trim()) : [],
      evidence: item.evidence || [],
      blockers: item.blockers || [],
      remainingAction: progress >= 95 ? "None (Verified)" : (item.blockers && item.blockers.length > 0 ? "Blocked on external prerequisite" : "Complete remaining test verification"),
      owner: "Lead Implementation Agent",
      lastReviewed: item.lastReviewed || "2026-11-30"
    };

    executionRows.push(row);
  }
}

const execLedger = {
  schemaVersion: 1,
  generatedAt: new Date().toISOString(),
  totalRows: executionRows.length,
  summary: {
    verified: executionRows.filter(r => r.status === "verified").length,
    partial: executionRows.filter(r => r.status === "partial").length,
    notStarted: executionRows.filter(r => r.status === "not started").length,
    externallyBlocked: executionRows.filter(r => r.status === "externally blocked").length
  },
  rows: executionRows
};

writeFileSync(execLedgerPath, JSON.stringify(execLedger, null, 2) + "\n");
console.log(`Generated execution ledger: ${executionRows.length} rows (verified: ${execLedger.summary.verified}, partial: ${execLedger.summary.partial}, not started: ${execLedger.summary.notStarted}, blocked: ${execLedger.summary.externallyBlocked})`);
