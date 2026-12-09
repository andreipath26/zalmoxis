package com.zalmoxis.app

import java.io.File
import java.security.MessageDigest

internal object VoiceAssetIntegrity {
    fun matches(file: File, expected: String): Boolean {
        if (!expected.matches(Regex("[a-fA-F0-9]{64}")) || !file.isFile || file.length() <= 0L) return false
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(65536)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }.equals(expected, ignoreCase = true)
        }.getOrDefault(false)
    }
}
