import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

import { l2Norm, validateAndAggregateDeltas } from "../../src/federated_aggregator.mjs";
import { phoneFetch } from "../src/phone.ts";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, "../../..");

function createMockDb() {
  const bridges = new Map();
  const messages = [];
  const attempts = [];

  return {
    bridges,
    messages,
    attempts,
    prepare(sql) {
      let params = [];
      const stmt = {
        bind(...args) {
          params = args;
          return stmt;
        },
        async first() {
          if (sql.includes("SELECT COUNT(*) AS count FROM pairing_attempts")) {
            const [actor, cutoff] = params;
            return {
              count: attempts.filter((a) => a.actor === actor && a.attempted_at > cutoff).length,
            };
          }
          if (sql.includes("SELECT id,provider FROM bridges WHERE pair_hash=?")) {
            const [pairHash, nowTs] = params;
            for (const row of bridges.values()) {
              if (
                row.pair_hash === pairHash &&
                row.pair_expires > nowTs &&
                row.revoked === 0 &&
                row.device_token_hash === null
              ) {
                return { id: row.id, provider: row.provider };
              }
            }
            return null;
          }
          if (sql.includes("SELECT id FROM bridges WHERE device_token_hash=?")) {
            const [tokenHash] = params;
            for (const row of bridges.values()) {
              if (row.device_token_hash === tokenHash && row.revoked === 0) {
                return { id: row.id };
              }
            }
            return null;
          }
          return null;
        },
        async all() {
          return { results: [] };
        },
        async run() {
          if (sql.includes("DELETE FROM pairing_attempts")) {
            const [cutoff] = params;
            for (let i = attempts.length - 1; i >= 0; i -= 1) {
              if (attempts[i].attempted_at < cutoff) attempts.splice(i, 1);
            }
            return { meta: { changes: 0 } };
          }
          if (sql.includes("INSERT INTO pairing_attempts")) {
            attempts.push({ actor: params[0], attempted_at: params[1] });
            return { meta: { changes: 1 } };
          }
          if (sql.includes("UPDATE bridges SET device_token_hash=?")) {
            const [tokenHash, id, nowTs] = params;
            const row = bridges.get(id);
            if (!row || row.device_token_hash !== null || row.pair_expires <= nowTs) {
              return { meta: { changes: 0 } };
            }
            row.device_token_hash = tokenHash;
            row.pair_hash = "";
            row.pair_expires = 0;
            return { meta: { changes: 1 } };
          }
          return { meta: { changes: 0 } };
        },
      };
      return stmt;
    },
  };
}

async function sha256Hex(value) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join("");
}

test("federated_aggregator l2Norm and bounded average validate inputs strictly", () => {
  assert.equal(l2Norm([3, 4]), 5);
  assert.equal(l2Norm([0, 0, 0]), 0);

  const avg = validateAndAggregateDeltas(
    [
      [0.6, 0.8],
      [0.3, 0.4],
    ],
    1.5
  );
  assert.ok(Math.abs(avg[0] - 0.45) < 1e-9);
  assert.ok(Math.abs(avg[1] - 0.6) < 1e-9);

  assert.throws(() => validateAndAggregateDeltas([]), /At least one delta vector/);
  assert.throws(() => validateAndAggregateDeltas([[0.1, 0.2], [0.1]], 1.5), /Inconsistent delta vector dimensions/);
  assert.throws(() => validateAndAggregateDeltas([[Number.NaN, 0.1]], 1.5), /Non-finite value/);
  assert.throws(() => validateAndAggregateDeltas([[1.2, 1.6]], 1.5), /exceeds max bound/);
});

test("DeepSeek pairing and OAuth-to-phone credential boundary enforced in MCP bridge", async () => {
  const indexTs = fs.readFileSync(path.join(repoRoot, "bridge/mcp-server/src/index.ts"), "utf8");
  const deepseekReadme = fs.readFileSync(path.join(repoRoot, "bridge/deepseek/README.md"), "utf8");

  assert.match(indexTs, /create_pairing_code/);
  assert.match(indexTs, /provider:\s*z\.enum\(\[\s*"chatgpt"\s*,\s*"claude"\s*,\s*"mistral"\s*,\s*"deepseek"\s*,\s*"perplexity"\s*,\s*"other"\s*\]\)/);
  assert.match(indexTs, /requiredScopes:\s*\["mcp:read"\]/);
  assert.match(indexTs, /mcp:write/);
  assert.match(deepseekReadme, /OAuth/i);
  assert.match(deepseekReadme, /create_pairing_code/);

  const db = createMockDb();
  const pairingCode = "A1B2C3D4E5F60718";
  db.bridges.set("bridge-deepseek-1", {
    id: "bridge-deepseek-1",
    owner_id: "user-1",
    client_id: "deepseek-harness",
    provider: "deepseek",
    pair_hash: await sha256Hex(pairingCode),
    pair_expires: Math.floor(Date.now() / 1000) + 600,
    revoked: 0,
    device_token_hash: null,
  });

  const pairResp = await phoneFetch(
    new Request("https://bridge.example/v1/pair", {
      method: "POST",
      headers: { "Content-Type": "application/json", "cf-connecting-ip": "127.0.0.1" },
      body: JSON.stringify({ pairing_code: pairingCode }),
    }),
    { DB: db }
  );
  assert.equal(pairResp.status, 201);
  const pairJson = await pairResp.json();
  assert.equal(pairJson.provider, "deepseek");
  assert.equal(pairJson.bridge_id, "bridge-deepseek-1");
  assert.match(pairJson.device_token, /^[a-f0-9]{64}$/);

  const statusResp = await phoneFetch(
    new Request("https://bridge.example/v1/device/status", {
      method: "GET",
      headers: { Authorization: `Bearer ${pairJson.device_token}` },
    }),
    { DB: db }
  );
  assert.equal(statusResp.status, 200);
  assert.deepEqual(await statusResp.json(), { paired: true, bridge_id: "bridge-deepseek-1" });

  // OAuth JWT / short token must NOT be accepted on /v1/device/* phone routes
  const oauthRejectResp = await phoneFetch(
    new Request("https://bridge.example/v1/device/status", {
      method: "GET",
      headers: { Authorization: "Bearer oauth-access-token-not-device-hex" },
    }),
    { DB: db }
  );
  assert.equal(oauthRejectResp.status, 401);
});
