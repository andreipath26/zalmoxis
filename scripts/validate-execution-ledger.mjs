import { readFileSync } from "node:fs";
import assert from "node:assert/strict";

const read = path => JSON.parse(readFileSync(new URL("../" + path, import.meta.url), "utf8"));
const lock = read("docs/progress/baseline-lock.json");
const ledger = read("docs/progress/execution-ledger.json");

assert.equal(ledger.schemaVersion, 1);
const expected = new Map();
for (const group of lock.groups) {
  for (const item of group.items) {
    assert.ok(!expected.has(item.id), `Duplicate baseline ID: ${item.id}`);
    expected.set(item.id, { section: group.id, baselinePercent: item.baselinePercent });
  }
}
assert.ok(Array.isArray(ledger.rows));
assert.equal(ledger.totalRows, expected.size);
assert.equal(ledger.rows.length, expected.size);
const seen = new Set();
const counts = { verified: 0, partial: 0, notStarted: 0, externallyBlocked: 0 };
const statuses = new Map([["verified", "verified"], ["partial", "partial"], ["not started", "notStarted"], ["externally blocked", "externallyBlocked"]]);
let missingSpecificEvidence = 0;
for (const row of ledger.rows) {
  assert.ok(expected.has(row.id), `Unknown row ID: ${row.id}`);
  assert.ok(!seen.has(row.id), `Duplicate row ID: ${row.id}`);
  seen.add(row.id);
  const fixed = expected.get(row.id);
  assert.equal(row.section, fixed.section, `Incorrect section: ${row.id}`);
  assert.equal(row.baselinePercent, fixed.baselinePercent, `Changed baseline: ${row.id}`);
  assert.ok(typeof row.name === "string" && row.name.trim(), `Missing name: ${row.id}`);
  assert.ok(typeof row.roadmapLocation === "string" && row.roadmapLocation.trim(), `Missing roadmap location: ${row.id}`);
  assert.ok(Number.isInteger(row.currentPercent) && row.currentPercent >= 0 && row.currentPercent <= 100, `Invalid percent: ${row.id}`);
  assert.ok(statuses.has(row.status), `Unknown status: ${row.id}`);
  counts[statuses.get(row.status)]++;
  assert.ok(Array.isArray(row.evidence), `Missing evidence array: ${row.id}`);
  assert.ok(Array.isArray(row.blockers), `Missing blockers array: ${row.id}`);
  if (row.currentPercent >= 95 || row.status === "verified") {
    assert.ok(row.evidence.some(e => typeof e === "string" ? e.trim() : e && typeof e === "object" && Object.keys(e).length), `Missing evidence: ${row.id}`);
  }
  if (row.status === "verified") {
    assert.ok(row.currentPercent >= 95, `Verified row below threshold: ${row.id}`);
    assert.equal(row.blockers.length, 0, `Verified row has blockers: ${row.id}`);
    if (!row.sourceFiles?.length || !row.requiredTests?.length) missingSpecificEvidence++;
  }
  if (row.status === "externally blocked") {
    assert.ok(row.blockers.some(b => typeof b === "string" && b.trim()), `Missing blocker: ${row.id}`);
  }
}
for (const id of expected.keys()) assert.ok(seen.has(id), `Missing row: ${id}`);
assert.deepEqual(ledger.summary, counts, "Ledger summary disagrees with rows");
console.log(`Execution ledger structural validation PASSED: ${seen.size} unique rows; ${counts.verified} recorded verified, ${counts.partial} partial, ${counts.notStarted} not started, ${counts.externallyBlocked} blocked.`);
console.log(`Evidence audit: ${missingSpecificEvidence} recorded verified rows lack explicit source files or required tests. Structural validation is not runtime verification.`);
