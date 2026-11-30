package com.zalmoxis.app.bridge

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * NectarLink E2EE Envelope for Android
 * Uses standard AES-256-GCM authenticated encryption.
 * Interoperable with desktop KILN bridge and nectarlink_crypto.mjs.
 */
data class EncryptedEnvelope(
    val ivHex: String,
    val tagHex: String,
    val ciphertextHex: String,
)

object NectarLinkCryptoPolicy {

    private const val SALT = "zalmoxis-nectarlink-v1"

    fun deriveSharedKey(pairingSecret: String): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest((SALT + pairingSecret).toByteArray(Charsets.UTF_8))
    }

    fun encrypt(plaintext: String, key: ByteArray): EncryptedEnvelope {
        val iv = ByteArray(12)
        SecureRandom().nextBytes(iv)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val keySpec = SecretKeySpec(key, "AES")
        val gcmSpec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmSpec)

        val cipherWithTag = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        // In Java/Android, GCM appends the 16-byte auth tag to the end of ciphertext
        val cipherBytes = cipherWithTag.copyOfRange(0, cipherWithTag.size - 16)
        val tagBytes = cipherWithTag.copyOfRange(cipherWithTag.size - 16, cipherWithTag.size)

        return EncryptedEnvelope(
            ivHex = iv.toHex(),
            tagHex = tagBytes.toHex(),
            ciphertextHex = cipherBytes.toHex(),
        )
    }

    fun decrypt(envelope: EncryptedEnvelope, key: ByteArray): String {
        val iv = envelope.ivHex.decodeHex()
        val tag = envelope.tagHex.decodeHex()
        val cipherBytes = envelope.ciphertextHex.decodeHex()

        // Combine ciphertext + tag
        val combined = cipherBytes + tag

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val keySpec = SecretKeySpec(key, "AES")
        val gcmSpec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.DECRYPT_MODE, keySpec, gcmSpec)

        val decryptedBytes = cipher.doFinal(combined)
        return String(decryptedBytes, Charsets.UTF_8)
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.decodeHex(): ByteArray {
        check(length % 2 == 0) { "Must have an even length" }
        return chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }
}
