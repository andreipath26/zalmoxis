package com.zalmoxis.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class VoiceAssetIntegrityTest {
    @Test fun verifiesBytesAndRejectsSameLengthReplacement() {
        val file = File.createTempFile("voice-asset", ".bin")
        try {
            file.writeText("abc")
            val digest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
            assertTrue(VoiceAssetIntegrity.matches(file, digest))
            assertFalse(VoiceAssetIntegrity.matches(file, digest.take(32)))
            file.writeText("xyz")
            assertFalse(VoiceAssetIntegrity.matches(file, digest))
            file.writeText("ab")
            assertFalse(VoiceAssetIntegrity.matches(file, digest))
            file.writeText("")
            assertFalse(VoiceAssetIntegrity.matches(file, digest))
        } finally {
            file.delete()
        }
        assertFalse(VoiceAssetIntegrity.matches(file, "0".repeat(64)))
    }
}
