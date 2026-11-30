import { test } from "node:test";
import assert from "node:assert/strict";
import { deriveSharedKey, encryptPayload, decryptPayload } from "../../src/nectarlink_crypto.mjs";

test("NectarLink E2EE encryption and decryption roundtrip", () => {
  const pairingSecret = "safe-local-pairing-token-998877";
  const key = deriveSharedKey(pairingSecret);

  const secretMessage = JSON.stringify({
    instruction: "Run local inference",
    model: "kiln-gemma-27b",
    query: "Summarize Q3 earnings report",
  });

  const envelope = encryptPayload(secretMessage, key);
  assert.ok(envelope.iv);
  assert.ok(envelope.tag);
  assert.ok(envelope.ciphertext);
  assert.notEqual(envelope.ciphertext, secretMessage);

  const decrypted = decryptPayload(envelope, key);
  assert.equal(decrypted, secretMessage);
  const parsed = JSON.parse(decrypted);
  assert.equal(parsed.model, "kiln-gemma-27b");
});

test("NectarLink tampering detection fails closed", () => {
  const pairingSecret = "safe-token-12345";
  const key = deriveSharedKey(pairingSecret);
  const envelope = encryptPayload("Tamper-proof payload", key);

  // Tamper with ciphertext
  const tamperedCipher = envelope.ciphertext.slice(0, -2) + (envelope.ciphertext.endsWith("0") ? "1" : "0");
  const tamperedEnvelope = { ...envelope, ciphertext: tamperedCipher };

  assert.throws(() => {
    decryptPayload(tamperedEnvelope, key);
  });
});
