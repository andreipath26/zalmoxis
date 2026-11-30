import { randomBytes, createCipheriv, createDecipheriv, createHash } from "node:crypto";

/**
 * NectarLink E2EE Envelope
 * Authenticated symmetric encryption using AES-256-GCM.
 * Protects bridge communications and local desktop KILN sync.
 */

export function deriveSharedKey(pairingSecret, salt = "zalmoxis-nectarlink-v1") {
  return createHash("sha256").update(salt + pairingSecret).digest();
}

export function encryptPayload(plaintext, key) {
  const iv = randomBytes(12); // 96-bit standard GCM nonce
  const cipher = createCipheriv("aes-256-gcm", key, iv);
  const encrypted = Buffer.concat([cipher.update(plaintext, "utf8"), cipher.final()]);
  const tag = cipher.getAuthTag();

  return {
    iv: iv.toString("hex"),
    tag: tag.toString("hex"),
    ciphertext: encrypted.toString("hex"),
  };
}

export function decryptPayload(envelope, key) {
  const iv = Buffer.from(envelope.iv, "hex");
  const tag = Buffer.from(envelope.tag, "hex");
  const ciphertext = Buffer.from(envelope.ciphertext, "hex");

  const decipher = createDecipheriv("aes-256-gcm", key, iv);
  decipher.setAuthTag(tag);
  const decrypted = Buffer.concat([decipher.update(ciphertext), decipher.final()]);
  return decrypted.toString("utf8");
}
