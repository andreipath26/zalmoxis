import { readFileSync } from "node:fs";
import assert from "node:assert/strict";

const lock = JSON.parse(readFileSync(new URL("../docs/progress/baseline-lock.json", import.meta.url), "utf8"));
const execLedger = JSON.parse(readFileSync(new URL("../docs/progress/execution-ledger.json", import.meta.url), "utf8"));

const lockIds = new Set();
for (const group of lock.groups) {
  for (const item of group.items) {
    lockIds.add(item.id);
  }
}

assert.equal(execLedger.rows.length, lockIds.size, `Expected ${lockIds.size} rows, found ${execLedger.rows.length}`);

for (const row of execLedger.rows) {
  assert.ok(lockIds.has(row.id), `Unknown row ID: ${row.id}`);
  assert.ok(row.name && row.name.length > 0, `Missing name for row ${row.id}`);
  assert.ok(row.roadmapLocation && row.roadmapLocation.length > 0, `Missing roadmap location for row ${row.id}`);

  if (row.currentPercent >= 95 || row.status === "verified") {
    assert.ok(row.evidence && row.evidence.length > 0, `Row ${row.id} marked verified/complete without evidence!`);
  }

  if (row.status === "externally blocked") {
    assert.ok(row.blockers && row.blockers.length > 0, `Row ${row.id} marked externally blocked without blockers description!`);
  }
}

console.log(`Execution ledger coverage check PASSED: All ${execLedger.rows.length} roadmap requirements verified.`);
