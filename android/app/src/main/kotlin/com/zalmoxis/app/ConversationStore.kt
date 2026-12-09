package com.zalmoxis.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Durable, app-private chat history. Titles and message bodies are encrypted with an
 * Android Keystore AES-GCM key; only ids, role labels, and timestamps remain queryable.
 */
internal class ConversationStore(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    "zalmoxis_conversations.db",
    null,
    DATABASE_VERSION,
) {
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE conversations (
                id TEXT PRIMARY KEY NOT NULL,
                title_cipher TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                archived INTEGER NOT NULL DEFAULT 0,
                pinned INTEGER NOT NULL DEFAULT 0
            )""",
        )
        db.execSQL(
            """CREATE TABLE messages (
                id TEXT PRIMARY KEY NOT NULL,
                conversation_id TEXT NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
                role TEXT NOT NULL,
                content_cipher TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )""",
        )
        db.execSQL("CREATE INDEX messages_by_conversation_time ON messages(conversation_id, created_at)")
        db.execSQL("CREATE INDEX conversations_by_updated ON conversations(archived, pinned DESC, updated_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 1 || newVersion != DATABASE_VERSION) {
            error("Unsupported conversation database migration: $oldVersion -> $newVersion")
        }
    }

    suspend fun createConversation(title: String = DEFAULT_TITLE): StoredConversation =
        withContext(Dispatchers.IO) { createConversationBlocking(title) }

    suspend fun listConversations(includeArchived: Boolean = false): List<StoredConversation> =
        withContext(Dispatchers.IO) { listConversationsBlocking(includeArchived) }

    suspend fun getMessages(conversationId: String): List<StoredConversationMessage> =
        withContext(Dispatchers.IO) { getMessagesBlocking(conversationId) }

    suspend fun searchConversations(
        query: String,
        includeArchived: Boolean = false,
        limit: Int = 50,
    ): List<StoredConversation> = withContext(Dispatchers.IO) {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return@withContext emptyList()
        val safeLimit = limit.coerceIn(1, 200)
        val conversations = listConversationsBlocking(includeArchived)
        val matches = ArrayList<StoredConversation>(minOf(safeLimit, conversations.size))
        for (conversation in conversations) {
            val messages = getMessagesBlocking(conversation.id)
            if (conversation.title.lowercase().contains(normalized) ||
                messages.any { it.content.lowercase().contains(normalized) }
            ) {
                matches += conversation
                if (matches.size == safeLimit) break
            }
        }
        matches
    }

    suspend fun exportConversation(conversationId: String): ConversationExport? =
        withContext(Dispatchers.IO) {
            val conversation = listConversationsBlocking(includeArchived = true)
                .firstOrNull { it.id == conversationId } ?: return@withContext null
            ConversationExport(conversation, getMessagesBlocking(conversationId))
        }

    /** Snapshot every local conversation, including archived entries, in one read transaction. */
    suspend fun exportAllConversations(): List<ConversationExport> = withContext(Dispatchers.IO) {
        val db = readableDatabase
        db.beginTransaction()
        try {
            val conversations = listConversationsBlocking(includeArchived = true)
            require(conversations.size <= MAX_EXPORT_CONVERSATIONS) { "Too many conversations to export safely." }
            var messagesRemaining = MAX_EXPORT_MESSAGES
            var textBytesRemaining = MAX_EXPORT_TEXT_BYTES
            val snapshot = conversations.map { conversation ->
                val titleBytes = conversation.title.toByteArray(Charsets.UTF_8).size
                require(titleBytes <= textBytesRemaining) { "Conversation export exceeds the supported size limit." }
                val messages = getMessagesBlocking(
                    conversation.id,
                    maxMessages = messagesRemaining,
                    maxUtf8Bytes = textBytesRemaining - titleBytes,
                )
                messagesRemaining -= messages.size
                textBytesRemaining -= titleBytes + messages.sumOf { it.content.toByteArray(Charsets.UTF_8).size.toLong() }
                ConversationExport(conversation, messages)
            }
            db.setTransactionSuccessful()
            snapshot
        } finally {
            db.endTransaction()
        }
    }

    suspend fun updateMessage(messageId: String, content: String): Boolean =
        withContext(Dispatchers.IO) {
            require(content.isNotBlank()) { "Conversation messages cannot be empty." }
            require(content.length <= MAX_MESSAGE_LENGTH) { "Conversation message exceeds the storage limit." }
            val db = writableDatabase
            val conversationId = db.query(
                "messages",
                arrayOf("conversation_id"),
                "id = ?",
                arrayOf(messageId),
                null,
                null,
                null,
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else return@withContext false
            }
            db.beginTransaction()
            try {
                val changed = db.update(
                    "messages",
                    ContentValues().apply {
                        put("content_cipher", encrypt("message", messageId, "content", content))
                    },
                    "id = ?",
                    arrayOf(messageId),
                ) == 1
                if (changed) {
                    db.update(
                        "conversations",
                        ContentValues().apply { put("updated_at", System.currentTimeMillis()) },
                        "id = ?",
                        arrayOf(conversationId),
                    )
                }
                db.setTransactionSuccessful()
                changed
            } finally {
                db.endTransaction()
            }
        }

    suspend fun deleteMessage(messageId: String): Boolean = withContext(Dispatchers.IO) {
        val db = writableDatabase
        val conversationId = db.query(
            "messages",
            arrayOf("conversation_id"),
            "id = ?",
            arrayOf(messageId),
            null,
            null,
            null,
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else return@withContext false
        }
        val deleted = db.delete("messages", "id = ?", arrayOf(messageId)) == 1
        if (deleted) {
            db.update(
                "conversations",
                ContentValues().apply { put("updated_at", System.currentTimeMillis()) },
                "id = ?",
                arrayOf(conversationId),
            )
        }
        deleted
    }

    suspend fun renameConversation(conversationId: String, title: String): Boolean =
        withContext(Dispatchers.IO) {
            val cleanTitle = title.trim().take(MAX_TITLE_LENGTH)
            if (cleanTitle.isEmpty()) return@withContext false
            writableDatabase.update(
                "conversations",
                ContentValues().apply {
                    put("title_cipher", encrypt("conversation", conversationId, "title", cleanTitle))
                    put("updated_at", System.currentTimeMillis())
                },
                "id = ?",
                arrayOf(conversationId),
            ) == 1
        }

    suspend fun setPinned(conversationId: String, pinned: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            writableDatabase.update(
                "conversations",
                ContentValues().apply {
                    put("pinned", if (pinned) 1 else 0)
                    put("updated_at", System.currentTimeMillis())
                },
                "id = ?",
                arrayOf(conversationId),
            ) == 1
        }

    suspend fun setArchived(conversationId: String, archived: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            writableDatabase.update(
                "conversations",
                ContentValues().apply {
                    put("archived", if (archived) 1 else 0)
                    put("updated_at", System.currentTimeMillis())
                },
                "id = ?",
                arrayOf(conversationId),
            ) == 1
        }

    suspend fun deleteConversation(conversationId: String): Boolean =
        withContext(Dispatchers.IO) {
            writableDatabase.delete("conversations", "id = ?", arrayOf(conversationId)) == 1
        }

    /** Atomically delete local conversation history; foreign-key cascade removes each message. */
    suspend fun deleteAllConversations(): Int = withContext(Dispatchers.IO) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val deleted = db.delete("conversations", null, null)
            db.setTransactionSuccessful()
            deleted
        } finally {
            db.endTransaction()
        }
    }

    suspend fun appendMessage(
        conversationId: String,
        role: String,
        content: String,
        createdAtMillis: Long = System.currentTimeMillis(),
    ): StoredConversationMessage = withContext(Dispatchers.IO) {
        val normalizedRole = role.trim().lowercase()
        require(normalizedRole in ALLOWED_ROLES) { "Unsupported conversation message role." }
        require(content.isNotBlank()) { "Conversation messages cannot be empty." }
        require(content.length <= MAX_MESSAGE_LENGTH) { "Conversation message exceeds the storage limit." }

        val id = UUID.randomUUID().toString()
        val db = writableDatabase
        db.beginTransaction()
        try {
            val currentTitleCipher = db.query(
                "conversations",
                arrayOf("title_cipher"),
                "id = ?",
                arrayOf(conversationId),
                null,
                null,
                null,
            ).use { cursor ->
                check(cursor.moveToFirst()) { "Conversation no longer exists." }
                cursor.getString(0)
            }
            val currentTitle = decrypt("conversation", conversationId, "title", currentTitleCipher)
            if (normalizedRole == "user" && currentTitle == DEFAULT_TITLE) {
                val automaticTitle = conversationTitleFromFirstMessage(content)
                db.update(
                    "conversations",
                    ContentValues().apply {
                        put("title_cipher", encrypt("conversation", conversationId, "title", automaticTitle))
                    },
                    "id = ?",
                    arrayOf(conversationId),
                )
            }
            db.insertOrThrow(
                "messages",
                null,
                ContentValues().apply {
                    put("id", id)
                    put("conversation_id", conversationId)
                    put("role", normalizedRole)
                    put("content_cipher", encrypt("message", id, "content", content))
                    put("created_at", createdAtMillis)
                },
            )
            db.update(
                "conversations",
                ContentValues().apply { put("updated_at", createdAtMillis) },
                "id = ?",
                arrayOf(conversationId),
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        StoredConversationMessage(id, conversationId, normalizedRole, content, createdAtMillis)
    }

    private fun createConversationBlocking(title: String): StoredConversation {
        val cleanTitle = title.trim().take(MAX_TITLE_LENGTH).ifEmpty { DEFAULT_TITLE }
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        writableDatabase.insertOrThrow(
            "conversations",
            null,
            ContentValues().apply {
                put("id", id)
                put("title_cipher", encrypt("conversation", id, "title", cleanTitle))
                put("created_at", now)
                put("updated_at", now)
            },
        )
        return StoredConversation(id, cleanTitle, now, now, archived = false, pinned = false)
    }

    private fun listConversationsBlocking(includeArchived: Boolean): List<StoredConversation> {
        val where = if (includeArchived) null else "archived = 0"
        return readableDatabase.query(
            "conversations",
            arrayOf("id", "title_cipher", "created_at", "updated_at", "archived", "pinned"),
            where,
            null,
            null,
            null,
            "pinned DESC, updated_at DESC",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    add(
                        StoredConversation(
                            id = id,
                            title = decrypt("conversation", id, "title", cursor.getString(1)),
                            createdAtMillis = cursor.getLong(2),
                            updatedAtMillis = cursor.getLong(3),
                            archived = cursor.getInt(4) != 0,
                            pinned = cursor.getInt(5) != 0,
                        ),
                    )
                }
            }
        }
    }

    private fun getMessagesBlocking(
        conversationId: String,
        maxMessages: Int = Int.MAX_VALUE,
        maxUtf8Bytes: Long = Long.MAX_VALUE,
    ): List<StoredConversationMessage> =
        readableDatabase.query(
            "messages",
            arrayOf("id", "conversation_id", "role", "content_cipher", "created_at"),
            "conversation_id = ?",
            arrayOf(conversationId),
            null,
            null,
            "created_at ASC, rowid ASC",
        ).use { cursor ->
            buildList {
                var textBytes = 0L
                while (cursor.moveToNext()) {
                    require(size < maxMessages) { "Conversation export contains too many messages." }
                    val id = cursor.getString(0)
                    val content = decrypt("message", id, "content", cursor.getString(3))
                    textBytes += content.toByteArray(Charsets.UTF_8).size
                    require(textBytes <= maxUtf8Bytes) { "Conversation export exceeds the supported size limit." }
                    add(
                        StoredConversationMessage(
                            id = id,
                            conversationId = cursor.getString(1),
                            role = cursor.getString(2),
                            content = content,
                            createdAtMillis = cursor.getLong(4),
                        ),
                    )
                }
            }
        }

    private fun encrypt(table: String, id: String, field: String, value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD("$table:$id:$field".toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + encrypted
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    private fun decrypt(table: String, id: String, field: String, packedValue: String): String {
        val packed = Base64.decode(packedValue, Base64.NO_WRAP)
        require(packed.size > GCM_IV_BYTES) { "Stored conversation content is invalid." }
        val iv = packed.copyOfRange(0, GCM_IV_BYTES)
        val ciphertext = packed.copyOfRange(GCM_IV_BYTES, packed.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD("$table:$id:$field".toByteArray(Charsets.UTF_8))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    companion object {
        const val DEFAULT_TITLE = "New conversation"
        const val MAX_TITLE_LENGTH = 160
        const val MAX_MESSAGE_LENGTH = 1_000_000
        private const val DATABASE_VERSION = 1
        private const val MAX_EXPORT_CONVERSATIONS = 1_000
        private const val MAX_EXPORT_MESSAGES = 20_000
        private const val MAX_EXPORT_TEXT_BYTES = 15L * 1024 * 1024
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "zalmoxis.conversation-history.aes-gcm.v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private val ALLOWED_ROLES = setOf("user", "assistant", "system", "tool")
    }
}

internal data class StoredConversation(
    val id: String,
    val title: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val archived: Boolean,
    val pinned: Boolean,
)

internal data class StoredConversationMessage(
    val id: String,
    val conversationId: String,
    val role: String,
    val content: String,
    val createdAtMillis: Long,
)

internal data class ConversationExport(
    val conversation: StoredConversation,
    val messages: List<StoredConversationMessage>,
)


internal fun conversationTitleFromFirstMessage(content: String): String {
    val firstSentence = content.trim().lineSequence().firstOrNull().orEmpty()
        .substringBefore(". ")
        .substringBefore("? ")
        .substringBefore("! ")
        .trim()
    return firstSentence.take(60).ifBlank { ConversationStore.DEFAULT_TITLE }
}
