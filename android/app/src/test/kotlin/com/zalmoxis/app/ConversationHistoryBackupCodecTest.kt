package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationHistoryBackupCodecTest {
    private val sample = ConversationHistoryArchive(
        createdAtEpochMs = 1_767_000_000_000,
        conversations = listOf(
            ConversationHistoryRecord(
                id = "conversation-1",
                title = "Private plan",
                createdAtMillis = 1_766_000_000_000,
                updatedAtMillis = 1_766_000_000_020,
                archived = true,
                pinned = false,
                messages = listOf(
                    ConversationHistoryMessage(
                        id = "message-1", conversationId = "conversation-1", role = "user",
                        content = "A confidential question", createdAtMillis = 1_766_000_000_000,
                    ),
                    ConversationHistoryMessage(
                        id = "message-2", conversationId = "conversation-1", role = "assistant",
                        content = "A private answer", createdAtMillis = 1_766_000_000_020,
                    ),
                ),
            ),
        ),
    )

    @Test fun encryptedConversationArchiveRoundTripsAndDoesNotExposeContent() {
        val phrase = "a sufficiently long passphrase"
        val encoded = ConversationHistoryBackupCodec.encode(sample, phrase)
        val serialized = encoded.toString(Charsets.ISO_8859_1)
        assertTrue(serialized.startsWith("ZALMOXIS_CONVERSATIONS_V1"))
        assertFalse(serialized.contains("A confidential question"))
        assertEquals(sample, ConversationHistoryBackupCodec.decode(encoded, phrase))
    }

    @Test fun tamperingAndWrongPassphraseAreRejected() {
        val phrase = "another long passphrase"
        val encoded = ConversationHistoryBackupCodec.encode(sample, phrase)
        val tampered = encoded.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        assertTrue(runCatching { ConversationHistoryBackupCodec.decode(tampered, phrase) }.isFailure)
        assertTrue(runCatching {
            ConversationHistoryBackupCodec.decode(encoded, "incorrect but long phrase")
        }.isFailure)
    }

    @Test fun unsupportedSchemaAndUnknownFieldsAreRejected() {
        val serialized = ConversationHistoryBackupCodec.encodeDocument(sample)
        assertTrue(runCatching {
            ConversationHistoryBackupCodec.decodeDocument(serialized.replace("\"schema_version\":1", "\"schema_version\":2"))
        }.isFailure)
        assertTrue(runCatching {
            ConversationHistoryBackupCodec.decodeDocument(serialized.replace("\"title\":", "\"unknown\":true,\"title\":"))
        }.isFailure)
    }

    @Test fun invalidRolesCrossConversationMessagesAndOversizedDataAreRejected() {
        assertTrue(runCatching {
            ConversationHistoryBackupCodec.encodeDocument(
                sample.copy(conversations = listOf(sample.conversations.single().copy(
                    messages = listOf(sample.conversations.single().messages.single().copy(role = "credential")),
                ))),
            )
        }.isFailure)
        assertTrue(runCatching {
            ConversationHistoryBackupCodec.encodeDocument(
                sample.copy(conversations = listOf(sample.conversations.single().copy(
                    messages = listOf(sample.conversations.single().messages.single().copy(conversationId = "other")),
                ))),
            )
        }.isFailure)
        assertTrue(runCatching {
            ConversationHistoryBackupCodec.encodeDocument(
                sample.copy(conversations = (1..1001).map { sample.conversations.single().copy(id = "conversation-$it") }),
            )
        }.isFailure)
    }
}
