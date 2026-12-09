import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

import {
  validateLoopbackTarget,
  buildClipPayload,
  sendClip
} from "../popup.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const clipperDir = path.resolve(__dirname, "..");

test("manifest uses MV3 popup and restricts host_permissions to loopback", () => {
  const manifest = JSON.parse(
    fs.readFileSync(path.join(clipperDir, "manifest.json"), "utf8")
  );
  assert.equal(manifest.manifest_version, 3);
  assert.equal(manifest.action.default_popup, "popup.html");
  assert.deepEqual(manifest.host_permissions, [
    "http://127.0.0.1/*",
    "http://localhost/*"
  ]);
  assert.equal(fs.existsSync(path.join(clipperDir, "popup.html")), true);
});

test("validateLoopbackTarget accepts loopback and rejects non-loopback/schemes", () => {
  assert.equal(validateLoopbackTarget("http://127.0.0.1:8765/mcp"), "http://127.0.0.1:8765");
  assert.equal(validateLoopbackTarget("http://localhost:9000"), "http://localhost:9000");

  for (const bad of [
    "",
    "https://evil.example",
    "http://192.168.1.50:8765",
    "ftp://127.0.0.1:8765",
    "http://user:pass@127.0.0.1:8765"
  ]) {
    assert.throws(() => validateLoopbackTarget(bad));
  }
});

test("buildClipPayload allows HTTPS pages and blocks insecure/internal schemes", () => {
  const clip = buildClipPayload({
    url: "https://example.com/article?id=1",
    title: "  Sample Title  ",
    snippet: "Hello world",
    notes: "Follow up"
  });
  assert.equal(clip.url, "https://example.com/article?id=1");
  assert.equal(clip.title, "Sample Title");
  assert.equal(clip.untrusted_source, true);

  for (const badUrl of [
    "http://example.com/insecure",
    "chrome://settings",
    "file:///etc/passwd",
    "javascript:alert(1)",
    "data:text/html,hi",
    "https://user:secret@example.com"
  ]) {
    assert.throws(() => buildClipPayload({ url: badUrl, title: "x" }));
  }
});

test("sendClip posts authenticated JSON-RPC clip_web_item to loopback /mcp", async () => {
  let capturedUrl = "";
  let capturedInit = null;
  const mockFetch = async (url, init) => {
    capturedUrl = url;
    capturedInit = init;
    return {
      ok: true,
      status: 200,
      json: async () => ({ jsonrpc: "2.0", result: { accepted: true } })
    };
  };

  const res = await sendClip({
    endpointUrl: "http://127.0.0.1:8765/ignored-path",
    bearerToken: "secret-token",
    page: { url: "https://docs.example.org/guide", title: "Guide", notes: "Read" },
    fetchImpl: mockFetch
  });

  assert.equal(capturedUrl, "http://127.0.0.1:8765/mcp");
  assert.equal(capturedInit.method, "POST");
  assert.equal(capturedInit.headers.Authorization, "Bearer secret-token");
  const parsedBody = JSON.parse(capturedInit.body);
  assert.equal(parsedBody.method, "tools/call");
  assert.equal(parsedBody.params.name, "clip_web_item");
  assert.equal(parsedBody.params.arguments.url, "https://docs.example.org/guide");
  assert.equal(res.result.accepted, true);
});
