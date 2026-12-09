package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class SettingsBackupCodecTest {
    private val sample = SettingsBackupDocument(
        createdAtEpochMs = 1_767_000_000_000,
        persona = "FRIDAY",
        themeMode = "DARK",
        voiceMode = VoiceMode.values().first().name,
        voicePack = "en-US",
        preferKokoro = true,
        kokoroVoiceId = "af_heart",
        dictationLanguage = "en-US",
        publicResearch = true,
        automaticResearch = false,
        backgroundResearch = false,
        multilingualResearch = true,
        notificationsEnabled = false,
        quietHoursEnabled = true,
        quietStartHour = 22,
        quietEndHour = 7,
        maxNotificationsPerDay = 3,
    )

    @Test fun encryptedArchiveRoundTripsAllSettings() {
        val phrase = "a sufficiently long passphrase"
        val encoded = SettingsBackupCodec.encode(sample, phrase)
        assertEquals(sample, SettingsBackupCodec.decode(encoded, phrase))
        assertTrue(encoded.toString(Charsets.ISO_8859_1).startsWith("ZALMOXIS_SETTINGS_V1"))
    }

    @Test fun tamperedArchiveAndWrongPassphraseAreRejected() {
        val encoded = SettingsBackupCodec.encode(sample, "another long passphrase")
        val tampered = encoded.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        assertTrue(runCatching { SettingsBackupCodec.decode(tampered, "another long passphrase") }.isFailure)
        assertTrue(runCatching { SettingsBackupCodec.decode(encoded, "incorrect but long phrase") }.isFailure)
    }

    @Test fun schemaVersionAndInconsistentResearchChoicesAreRejected() {
        val serialized = SettingsBackupCodec.encodeDocument(sample)
        assertTrue(runCatching {
            SettingsBackupCodec.decodeDocument(serialized.replace("\"schema_version\":1", "\"schema_version\":2"))
        }.isFailure)
        val inconsistent = sample.copy(publicResearch = false, automaticResearch = true)
        assertTrue(runCatching { SettingsBackupCodec.encodeDocument(inconsistent) }.isFailure)
    }

    @Test fun unsupportedFieldsAreRejected() {
        val serialized = SettingsBackupCodec.encodeDocument(sample)
        assertTrue(runCatching {
            SettingsBackupCodec.decodeDocument(serialized.replace("}", ",\"unknown\":true}"))
        }.isFailure)
    }

    @Test fun oversizedInputIsRejectedBeforeAccumulatingMoreBytes() {
        val input = ByteArrayInputStream(byteArrayOf(1, 2, 3, 4))
        assertTrue(runCatching { readSettingsBackupBounded(input, maxBytes = 3) }.isFailure)
    }
}
