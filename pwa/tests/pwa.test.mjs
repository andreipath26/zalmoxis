import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

import { evalSafeArithmetic } from "../math_eval.mjs";
import { isAllowedLocalUrl } from "../app.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const pwaDir = path.resolve(__dirname, "..");

test("evalSafeArithmetic evaluates nested arithmetic safely", () => {
  assert.equal(evalSafeArithmetic("2 + 3 * 4"), 14);
  assert.equal(evalSafeArithmetic("(12.5 * 4) - 10 / 2"), 45);
  assert.equal(evalSafeArithmetic("-3 + +5"), 2);
  assert.equal(evalSafeArithmetic("10 % 3"), 1);
  assert.equal(evalSafeArithmetic("-0"), 0);
});

test("evalSafeArithmetic rejects code injection and invalid syntax", () => {
  for (const bad of [
    "",
    "   ",
    "process.exit(1)",
    "1; alert(1)",
    "Math.max(1,2)",
    "(2 + 3",
    "1 / 0",
    "10 % 0",
    "2 ** 3",
    "'.'"
  ]) {
    assert.throws(() => evalSafeArithmetic(bad));
  }
});

test("PWA HTML enforces CSP and omits Function() and innerHTML sinks", () => {
  const html = fs.readFileSync(path.join(pwaDir, "index.html"), "utf8");
  const appJs = fs.readFileSync(path.join(pwaDir, "app.js"), "utf8");
  const swJs = fs.readFileSync(path.join(pwaDir, "sw.js"), "utf8");

  assert.match(html, /http-equiv="Content-Security-Policy"/);
  assert.match(html, /script-src 'self'/);
  assert.equal(/\bFunction\s*\(/.test(html), false);
  assert.equal(/\beval\s*\(/.test(html), false);
  assert.equal(/\.innerHTML/.test(html), false);
  assert.equal(/\bFunction\s*\(/.test(appJs), false);
  assert.equal(/\.innerHTML/.test(appJs), false);
  assert.match(appJs, /textContent/);
  assert.match(appJs, /createElement/);

  assert.match(swJs, /zalmoxis-pwa-v2/);
  assert.match(swJs, /\.\/math_eval\.mjs/);
  assert.match(swJs, /\.\/app\.js/);
});

test("PWA loopback URL validator permits localhost and blocks remote hosts", () => {
  assert.equal(isAllowedLocalUrl("http://127.0.0.1:8765/health"), true);
  assert.equal(isAllowedLocalUrl("http://localhost:8765/health"), true);
  assert.equal(isAllowedLocalUrl("https://evil.example/steal"), false);
  assert.equal(isAllowedLocalUrl("javascript:alert(1)"), false);
});
