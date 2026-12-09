package com.zalmoxis.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.zalmoxis.app.expansion.EncryptedVaultBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.nio.charset.StandardCharsets

/** Encrypted export of local conversation history only; excludes facts, preferences, credentials and model files. */
internal data class ConversationHistoryArchive(val createdAtEpochMs: Long, val conversations: List<ConversationHistoryRecord>)
internal data class ConversationHistoryRecord(
    val id: String, val title: String, val createdAtMillis: Long, val updatedAtMillis: Long,
    val archived: Boolean, val pinned: Boolean, val messages: List<ConversationHistoryMessage>,
)
internal data class ConversationHistoryMessage(
    val id: String, val conversationId: String, val role: String, val content: String, val createdAtMillis: Long,
)

internal object ConversationHistoryBackupCodec {
    private val magic = "ZALMOXIS_CONVERSATIONS_V1\n".toByteArray(StandardCharsets.US_ASCII)
    private const val MIN_PASSPHRASE_LENGTH = 12
    private const val MAX_ARCHIVE_BYTES = 16 * 1024 * 1024
    private const val MAX_PLAINTEXT_BYTES = 15 * 1024 * 1024
    private const val MAX_CONVERSATIONS = 1000
    private const val MAX_MESSAGES = 20000
    private val json = Json { prettyPrint = false }
    private val rootFields = setOf("schema_version", "created_at_epoch_ms", "conversations")
    private val conversationFields = setOf("id", "title", "created_at_epoch_ms", "updated_at_epoch_ms", "archived", "pinned", "messages")
    private val messageFields = setOf("id", "conversation_id", "role", "content", "created_at_epoch_ms")
    private val allowedRoles = setOf("user", "assistant", "system", "tool")

    fun encode(document: ConversationHistoryArchive, passphrase: String): ByteArray {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) { "Use a passphrase with at least 12 characters." }
        validate(document)
        val plaintext = encodeDocument(document).toByteArray(StandardCharsets.UTF_8)
        require(plaintext.size <= MAX_PLAINTEXT_BYTES) { "Conversation export exceeds the supported size limit." }
        val result = magic + EncryptedVaultBackup.encryptArchive(plaintext, passphrase)
        require(result.size <= MAX_ARCHIVE_BYTES) { "Conversation export exceeds the supported archive size." }
        return result
    }

    /** Validation reader used by codec tests; no conversation restore flow is exposed by the app. */
    fun decode(archive: ByteArray, passphrase: String): ConversationHistoryArchive {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) { "Use a passphrase with at least 12 characters." }
        require(archive.size in (magic.size + 44)..MAX_ARCHIVE_BYTES) { "Invalid or oversized conversation export." }
        require(archive.copyOfRange(0, magic.size).contentEquals(magic)) { "This is not a supported Zalmoxis conversation export." }
        val plaintext = EncryptedVaultBackup.decryptArchive(archive.copyOfRange(magic.size, archive.size), passphrase)
        require(plaintext.size <= MAX_PLAINTEXT_BYTES) { "Conversation export payload is too large." }
        return decodeDocument(String(plaintext, StandardCharsets.UTF_8))
    }

    internal fun encodeDocument(document: ConversationHistoryArchive): String {
        validate(document)
        val root = buildJsonObject {
            put("schema_version", JsonPrimitive(1))
            put("created_at_epoch_ms", JsonPrimitive(document.createdAtEpochMs))
            put("conversations", JsonArray(document.conversations.map { c ->
                buildJsonObject {
                    put("id", JsonPrimitive(c.id))
                    put("title", JsonPrimitive(c.title))
                    put("created_at_epoch_ms", JsonPrimitive(c.createdAtMillis))
                    put("updated_at_epoch_ms", JsonPrimitive(c.updatedAtMillis))
                    put("archived", JsonPrimitive(c.archived))
                    put("pinned", JsonPrimitive(c.pinned))
                    put("messages", JsonArray(c.messages.map { m ->
                        buildJsonObject {
                            put("id", JsonPrimitive(m.id))
                            put("conversation_id", JsonPrimitive(m.conversationId))
                            put("role", JsonPrimitive(m.role))
                            put("content", JsonPrimitive(m.content))
                            put("created_at_epoch_ms", JsonPrimitive(m.createdAtMillis))
                        }
                    }))
                }
            }))
        }
        return json.encodeToString(JsonElement.serializer(), root)
    }

    internal fun decodeDocument(serialized: String): ConversationHistoryArchive {
        val root = json.parseToJsonElement(serialized) as? JsonObject ?: error("Invalid conversation export schema.")
        require(root.keys == rootFields) { "Conversation export fields do not match the supported schema." }
        require(root.longField("schema_version") == 1L) { "Unsupported conversation export version." }
        val conversations = (root["conversations"] as? JsonArray ?: error("Invalid conversation export list.")).map { item ->
            val c = item as? JsonObject ?: error("Invalid conversation entry.")
            require(c.keys == conversationFields) { "Conversation entry fields do not match the supported schema." }
            val messages = (c["messages"] as? JsonArray ?: error("Invalid conversation messages.")).map { element ->
                val m = element as? JsonObject ?: error("Invalid conversation message.")
                require(m.keys == messageFields) { "Conversation message fields do not match the supported schema." }
                ConversationHistoryMessage(
                    id = m.stringField("id"), conversationId = m.stringField("conversation_id"),
                    role = m.stringField("role"), content = m.stringField("content"),
                    createdAtMillis = m.longField("created_at_epoch_ms"),
                )
            }
            ConversationHistoryRecord(
                id = c.stringField("id"), title = c.stringField("title"),
                createdAtMillis = c.longField("created_at_epoch_ms"),
                updatedAtMillis = c.longField("updated_at_epoch_ms"),
                archived = c.booleanField("archived"), pinned = c.booleanField("pinned"), messages = messages,
            )
        }
        return ConversationHistoryArchive(root.longField("created_at_epoch_ms"), conversations).also(::validate)
    }

    internal fun validate(document: ConversationHistoryArchive) {
        require(document.createdAtEpochMs > 0) { "Invalid export timestamp." }
        require(document.conversations.size <= MAX_CONVERSATIONS) { "Too many conversations in export." }
        require(document.conversations.map { it.id }.toSet().size == document.conversations.size) { "Conversation identifiers must be unique." }
        val messageIds = HashSet<String>()
        var count = 0
        var bytes = 0L
        document.conversations.forEach { c ->
            require(safeId(c.id)) { "Invalid conversation identifier." }
            require(c.title.length <= ConversationStore.MAX_TITLE_LENGTH) { "Conversation title is too long." }
            require(c.createdAtMillis > 0 && c.updatedAtMillis >= c.createdAtMillis) { "Invalid conversation timestamps." }
            bytes += c.title.toByteArray(StandardCharsets.UTF_8).size
            c.messages.forEach { m ->
                count++
                require(count <= MAX_MESSAGES) { "Too many messages in export." }
                require(safeId(m.id) && messageIds.add(m.id)) { "Invalid or duplicate message identifier." }
                require(m.conversationId == c.id) { "Message belongs to a different conversation." }
                require(m.role in allowedRoles) { "Unsupported conversation message role." }
                require(m.content.isNotBlank() && m.content.length <= ConversationStore.MAX_MESSAGE_LENGTH) { "Invalid conversation message content." }
                require(m.createdAtMillis > 0) { "Invalid message timestamp." }
                bytes += m.content.toByteArray(StandardCharsets.UTF_8).size
                require(bytes <= MAX_PLAINTEXT_BYTES) { "Conversation export exceeds the supported size limit." }
            }
        }
    }

    private fun safeId(value: String) = value.isNotBlank() && value.length <= 128 && value.none { it.isISOControl() }
    private fun JsonObject.stringField(key: String): String {
        val v = this[key] as? JsonPrimitive ?: error("Invalid conversation export field: " + key)
        require(v.isString) { "Invalid conversation export field: " + key }
        return v.content
    }
    private fun JsonObject.longField(key: String): Long {
        val v = this[key] as? JsonPrimitive ?: error("Invalid conversation export field: " + key)
        require(!v.isString) { "Invalid conversation export field: " + key }
        return v.content.toLongOrNull() ?: error("Invalid conversation export field: " + key)
    }
    private fun JsonObject.booleanField(key: String) =
        (this[key] as? JsonPrimitive)?.booleanOrNull ?: error("Invalid conversation export field: " + key)
}

internal object ConversationHistoryExportStore {
    suspend fun capture(context: Context, nowEpochMs: Long = System.currentTimeMillis()): ConversationHistoryArchive {
        val store = ConversationStore(context.applicationContext)
        try {
            val records = store.exportAllConversations().map { item ->
                ConversationHistoryRecord(
                    id = item.conversation.id, title = item.conversation.title,
                    createdAtMillis = item.conversation.createdAtMillis, updatedAtMillis = item.conversation.updatedAtMillis,
                    archived = item.conversation.archived, pinned = item.conversation.pinned,
                    messages = item.messages.map { m ->
                        ConversationHistoryMessage(m.id, m.conversationId, m.role, m.content, m.createdAtMillis)
                    },
                )
            }
            return ConversationHistoryArchive(nowEpochMs, records).also(ConversationHistoryBackupCodec::validate)
        } finally { store.close() }
    }
}

@Composable
internal fun ConversationHistoryDataControls() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var passphrase by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var pendingPassphrase by remember { mutableStateOf("") }
    var exportDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    var resetDialog by remember { mutableStateOf(false) }
    var conversationCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(context) {
        conversationCount = withContext(Dispatchers.IO) {
            val store = ConversationStore(context.applicationContext)
            try { store.listConversations(includeArchived = true).size } finally { store.close() }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val secret = pendingPassphrase
        pendingPassphrase = ""
        if (uri != null && secret.isNotEmpty()) scope.launch {
            busy = true
            try {
                val archive = withContext(Dispatchers.IO) {
                    ConversationHistoryBackupCodec.encode(ConversationHistoryExportStore.capture(context), secret)
                }
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Could not open the selected export location.")
                    out.use { it.write(archive) }
                }
                status = "Encrypted conversation export saved."
            } catch (e: Exception) { status = e.message ?: "Conversation export failed." }
            finally { secret.toCharArray().fill('\u0000'); busy = false }
        }
    }

    Text("Conversation history", style = MaterialTheme.typography.titleMedium)
    Text("Export creates an encrypted archive of all local conversations, including archived conversations and messages. It excludes memory facts (available in Knowledge), settings (available in Settings backup), model files, provider credentials, Android permissions, and server-side data.")
    OutlinedButton(enabled = !busy, onClick = { exportDialog = true }) { Text("Export encrypted conversation history") }
    OutlinedButton(enabled = !busy && conversationCount > 0, onClick = { deleteDialog = true }) {
        Text("Delete all conversation history (" + conversationCount + ")")
    }
    OutlinedButton(enabled = !busy, onClick = { resetDialog = true }) { Text("Factory reset this device") }
    if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)

    if (exportDialog) AlertDialog(
        onDismissRequest = { exportDialog = false; passphrase = ""; confirmation = "" },
        title = { Text("Encrypt conversation export") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose a passphrase with at least 12 characters. The archive is encrypted before it is written to the file you choose. This passphrase is not stored.")
                OutlinedTextField(passphrase, { passphrase = it.take(256) }, label = { Text("Passphrase") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                OutlinedTextField(confirmation, { confirmation = it.take(256) }, label = { Text("Confirm passphrase") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && passphrase.length >= 12 && passphrase == confirmation, onClick = {
                pendingPassphrase = passphrase
                passphrase = ""
                confirmation = ""
                exportDialog = false
                picker.launch("zalmoxis-conversations.zconv")
            }) { Text("Choose export location") }
        },
        dismissButton = { TextButton(onClick = { exportDialog = false; passphrase = ""; confirmation = "" }) { Text("Cancel") } },
    )

    if (deleteDialog) AlertDialog(
        onDismissRequest = { deleteDialog = false },
        title = { Text("Delete all conversation history?") },
        text = { Text("This permanently deletes " + conversationCount + " local conversations and their encrypted message records, including archived conversations. It does not delete memory facts, settings, models, provider credentials, permissions, server-side data, or any export file you already saved.") },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                deleteDialog = false
                busy = true
                scope.launch {
                    try {
                        val deleted = withContext(Dispatchers.IO) {
                            val store = ConversationStore(context.applicationContext)
                            try { store.deleteAllConversations() } finally { store.close() }
                        }
                        conversationCount = 0
                        status = "Deleted " + deleted + " local conversation(s) and their messages."
                    } catch (e: Exception) { status = e.message ?: "Conversation deletion failed." }
                    finally { busy = false }
                }
            }) { Text("Delete history") }
        },
        dismissButton = { TextButton(onClick = { deleteDialog = false }) { Text("Cancel") } },
    )

    if (resetDialog) AlertDialog(
        onDismissRequest = { resetDialog = false },
        title = { Text("Factory reset this device?") },
        text = { Text("This opens Android’s app-data settings. To complete the reset, choose Storage & cache, then Clear storage and confirm with Android. That system action removes this app’s local databases, preferences, files, downloads, caches, conversations, memory data, and stored credentials. It does not delete server-side data or files exported elsewhere. Android controls whether permission grants or app-scoped keys need to be created again; this app will not revoke permissions or delete keys itself.") },
        confirmButton = {
            TextButton(onClick = {
                resetDialog = false
                runCatching {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
                    if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }.onFailure { status = it.message ?: "Could not open Android app-data settings." }
            }) { Text("Open Android data settings") }
        },
        dismissButton = { TextButton(onClick = { resetDialog = false }) { Text("Cancel") } },
    )
}
