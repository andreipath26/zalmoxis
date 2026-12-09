package com.zalmoxis.app

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
import com.zalmoxis.app.expansion.EncryptedVaultBackup
import com.zalmoxis.app.proactive.ProactivePreferences
import com.zalmoxis.app.proactive.ProactiveSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * Portable, encrypted preference bundle. It intentionally excludes databases,
 * memory/Knowledge facts, conversations, model files, provider credentials and grants.
 */
internal data class SettingsBackupDocument(
    val createdAtEpochMs: Long,
    val persona: String,
    val themeMode: String,
    val voiceMode: String,
    val voicePack: String?,
    val preferKokoro: Boolean,
    val kokoroVoiceId: String?,
    val dictationLanguage: String,
    val publicResearch: Boolean,
    val automaticResearch: Boolean,
    val backgroundResearch: Boolean,
    val multilingualResearch: Boolean,
    val notificationsEnabled: Boolean,
    val quietHoursEnabled: Boolean,
    val quietStartHour: Int,
    val quietEndHour: Int,
    val maxNotificationsPerDay: Int,
)

internal object SettingsBackupCodec {
    private val magic = "ZALMOXIS_SETTINGS_V1\n".toByteArray(StandardCharsets.US_ASCII)
    private const val MAX_ARCHIVE_BYTES = 1024 * 1024
    private const val MIN_PASSPHRASE_LENGTH = 12
    private val json = Json { prettyPrint = false }
    private val fieldNames = setOf(
        "schema_version", "created_at_epoch_ms", "persona", "theme_mode", "voice_mode",
        "voice_pack", "prefer_kokoro", "kokoro_voice_id", "dictation_language",
        "public_research", "automatic_research", "background_research", "multilingual_research",
        "notifications_enabled", "quiet_hours_enabled", "quiet_start_hour", "quiet_end_hour",
        "max_notifications_per_day",
    )

    fun encode(document: SettingsBackupDocument, passphrase: String): ByteArray {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) { "Use a passphrase with at least 12 characters." }
        validate(document)
        val plaintext = encodeDocument(document).toByteArray(StandardCharsets.UTF_8)
        val encrypted = EncryptedVaultBackup.encryptArchive(plaintext, passphrase)
        val result = magic + encrypted
        require(result.size <= MAX_ARCHIVE_BYTES) { "Settings backup is too large." }
        return result
    }

    fun decode(archive: ByteArray, passphrase: String): SettingsBackupDocument {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) { "Use a passphrase with at least 12 characters." }
        require(archive.size in (magic.size + 44)..MAX_ARCHIVE_BYTES) { "Invalid or oversized settings backup." }
        require(archive.copyOfRange(0, magic.size).contentEquals(magic)) { "This is not a supported Zalmoxis settings backup." }
        val plaintext = EncryptedVaultBackup.decryptArchive(archive.copyOfRange(magic.size, archive.size), passphrase)
        require(plaintext.size <= MAX_ARCHIVE_BYTES) { "Settings backup payload is too large." }
        val result = decodeDocument(String(plaintext, StandardCharsets.UTF_8))
        validate(result)
        return result
    }

    internal fun encodeDocument(document: SettingsBackupDocument): String {
        validate(document)
        val root = buildJsonObject {
            put("schema_version", JsonPrimitive(1))
            put("created_at_epoch_ms", JsonPrimitive(document.createdAtEpochMs))
            put("persona", JsonPrimitive(document.persona))
            put("theme_mode", JsonPrimitive(document.themeMode))
            put("voice_mode", JsonPrimitive(document.voiceMode))
            put("voice_pack", document.voicePack?.let(::JsonPrimitive) ?: JsonNull)
            put("prefer_kokoro", JsonPrimitive(document.preferKokoro))
            put("kokoro_voice_id", document.kokoroVoiceId?.let(::JsonPrimitive) ?: JsonNull)
            put("dictation_language", JsonPrimitive(document.dictationLanguage))
            put("public_research", JsonPrimitive(document.publicResearch))
            put("automatic_research", JsonPrimitive(document.automaticResearch))
            put("background_research", JsonPrimitive(document.backgroundResearch))
            put("multilingual_research", JsonPrimitive(document.multilingualResearch))
            put("notifications_enabled", JsonPrimitive(document.notificationsEnabled))
            put("quiet_hours_enabled", JsonPrimitive(document.quietHoursEnabled))
            put("quiet_start_hour", JsonPrimitive(document.quietStartHour))
            put("quiet_end_hour", JsonPrimitive(document.quietEndHour))
            put("max_notifications_per_day", JsonPrimitive(document.maxNotificationsPerDay))
        }
        return json.encodeToString(JsonElement.serializer(), root)
    }

    internal fun decodeDocument(serialized: String): SettingsBackupDocument {
        val root = json.parseToJsonElement(serialized) as? JsonObject
            ?: throw IllegalArgumentException("Invalid settings backup schema.")
        require(root.keys == fieldNames) { "Settings backup fields do not match the supported schema." }
        fun element(key: String) = requireNotNull(root[key]) { "Missing settings backup field: $key" }
        fun string(key: String): String {
            val value = element(key)
            require(value !is JsonNull && value.jsonPrimitive.isString) { "Invalid settings backup field: $key" }
            return value.jsonPrimitive.contentOrNull ?: throw IllegalArgumentException("Invalid settings backup field: $key")
        }
        fun nullableString(key: String): String? {
            val value = element(key)
            if (value is JsonNull) return null
            require(value.jsonPrimitive.isString) { "Invalid settings backup field: $key" }
            return value.jsonPrimitive.contentOrNull ?: throw IllegalArgumentException("Invalid settings backup field: $key")
        }
        fun boolean(key: String) =
            element(key).jsonPrimitive.booleanOrNull ?: throw IllegalArgumentException("Invalid settings backup field: $key")
        fun int(key: String) =
            element(key).jsonPrimitive.intOrNull ?: throw IllegalArgumentException("Invalid settings backup field: $key")

        require(int("schema_version") == 1) { "Unsupported settings backup version." }
        val document = SettingsBackupDocument(
            createdAtEpochMs = element("created_at_epoch_ms").jsonPrimitive.let { primitive ->
                require(!primitive.isString) { "Invalid settings backup timestamp." }
                primitive.content.toLongOrNull() ?: throw IllegalArgumentException("Invalid settings backup timestamp.")
            },
            persona = string("persona"),
            themeMode = string("theme_mode"),
            voiceMode = string("voice_mode"),
            voicePack = nullableString("voice_pack"),
            preferKokoro = boolean("prefer_kokoro"),
            kokoroVoiceId = nullableString("kokoro_voice_id"),
            dictationLanguage = string("dictation_language"),
            publicResearch = boolean("public_research"),
            automaticResearch = boolean("automatic_research"),
            backgroundResearch = boolean("background_research"),
            multilingualResearch = boolean("multilingual_research"),
            notificationsEnabled = boolean("notifications_enabled"),
            quietHoursEnabled = boolean("quiet_hours_enabled"),
            quietStartHour = int("quiet_start_hour"),
            quietEndHour = int("quiet_end_hour"),
            maxNotificationsPerDay = int("max_notifications_per_day"),
        )
        validate(document)
        return document
    }

    internal fun validate(document: SettingsBackupDocument) {
        require(document.createdAtEpochMs > 0) { "Invalid settings backup timestamp." }
        require(document.persona in setOf(com.zalmoxis.app.skills.SkillPersona.FRIDAY.name, com.zalmoxis.app.skills.SkillPersona.DUME.name, com.zalmoxis.app.skills.SkillPersona.KAREN.name)) { "Unsupported assistant persona." }
        require(document.themeMode in setOf("SYSTEM", "LIGHT", "DARK")) { "Unsupported theme setting." }
        require(VoiceMode.values().any { it.name == document.voiceMode }) { "Unsupported voice mode." }
        require(document.voicePack == null || isSafePreferenceLabel(document.voicePack)) { "Invalid voice pack setting." }
        require(document.kokoroVoiceId == null || isSafePreferenceLabel(document.kokoroVoiceId)) { "Invalid voice selection." }
        require(document.dictationLanguage == "system" || document.dictationLanguage.matches(Regex("[a-z]{2,3}(-[A-Z]{2,4})?"))) {
            "Invalid dictation language setting."
        }
        require(document.automaticResearch.not() || document.publicResearch) {
            "Automatic research cannot be enabled while public research is disabled."
        }
        require(document.backgroundResearch.not() || document.publicResearch) {
            "Background research cannot be enabled while public research is disabled."
        }
        require(document.quietStartHour in 0..23 && document.quietEndHour in 0..23) { "Invalid quiet-hours setting." }
        require(document.maxNotificationsPerDay in 1..10) { "Invalid daily notification limit." }
    }

    private fun isSafePreferenceLabel(value: String): Boolean =
        value.isNotBlank() && value.length <= 160 && value.none { it.isISOControl() || it == '/' || it == '\\' }
}

internal object SettingsBackupStore {
    fun capture(context: Context, nowEpochMs: Long = System.currentTimeMillis()): SettingsBackupDocument {
        val app = context.applicationContext
        val appearance = ZalmoxisAppearancePreferences.get(app)
        val security = app.getSharedPreferences("zalmoxis_security", Context.MODE_PRIVATE)
        val speech = app.getSharedPreferences("zalmoxis_speech", Context.MODE_PRIVATE)
        val proactive = ProactivePreferences.load(app)
        return SettingsBackupDocument(
            createdAtEpochMs = nowEpochMs,
            persona = security.getString("active_persona", "FRIDAY") ?: "FRIDAY",
            themeMode = appearance.themeMode.value.name,
            voiceMode = VoiceMode.read(speech.getString("voice_mode", null)).name,
            voicePack = speech.getString("voice_pack", null),
            preferKokoro = speech.getBoolean("prefer_kokoro", false),
            kokoroVoiceId = speech.getString("kokoro_voice_id", null),
            dictationLanguage = speech.getString("dictation_language", "system") ?: "system",
            publicResearch = ReachPolicy.publicEnabled(app),
            automaticResearch = ReachPolicy.automaticEnabled(app),
            backgroundResearch = ReachPolicy.backgroundEnabled(app),
            multilingualResearch = ReachPolicy.multilingualEnabled(app),
            notificationsEnabled = proactive.notificationsEnabled,
            quietHoursEnabled = proactive.quietHoursEnabled,
            quietStartHour = proactive.quietStartHour,
            quietEndHour = proactive.quietEndHour,
            maxNotificationsPerDay = proactive.maxNotificationsPerDay,
        ).also(SettingsBackupCodec::validate)
    }

    fun restore(context: Context, backup: SettingsBackupDocument) {
        val app = context.applicationContext
        SettingsBackupCodec.validate(backup)
        ZalmoxisAppearancePreferences.get(app).setThemeMode(ZalmoxisThemeMode.valueOf(backup.themeMode))
        app.getSharedPreferences("zalmoxis_security", Context.MODE_PRIVATE).edit()
            .putString("active_persona", backup.persona)
            .apply()
        app.getSharedPreferences("zalmoxis_speech", Context.MODE_PRIVATE).edit()
            .putString("voice_mode", backup.voiceMode)
            .putString("voice_pack", backup.voicePack)
            .putBoolean("prefer_kokoro", backup.preferKokoro)
            .putString("kokoro_voice_id", backup.kokoroVoiceId)
            .putString("dictation_language", backup.dictationLanguage)
            .apply()
        ReachPolicy.setPublic(app, backup.publicResearch)
        ReachPolicy.setAutomatic(app, backup.automaticResearch)
        ReachPolicy.setBackground(app, backup.backgroundResearch)
        ReachPolicy.setMultilingual(app, backup.multilingualResearch)
        val current = ProactivePreferences.load(app)
        ProactivePreferences.save(
            app,
            current.copy(
                notificationsEnabled = backup.notificationsEnabled,
                quietHoursEnabled = backup.quietHoursEnabled,
                quietStartHour = backup.quietStartHour,
                quietEndHour = backup.quietEndHour,
                maxNotificationsPerDay = backup.maxNotificationsPerDay,
            ),
        )
    }
}

internal fun readSettingsBackupBounded(input: InputStream, maxBytes: Int = 1024 * 1024): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        total += read
        require(total <= maxBytes) { "Settings backup file is too large." }
        output.write(buffer, 0, read)
    }
    return output.toByteArray()
}


@Composable
internal fun SettingsBackupControls() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf("") }
    var exportConfirmation by remember { mutableStateOf("") }
    var pendingExportPassphrase by remember { mutableStateOf("") }
    var showRestorePassphrase by remember { mutableStateOf(false) }
    var restorePassphrase by remember { mutableStateOf("") }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var restorePreview by remember { mutableStateOf<SettingsBackupDocument?>(null) }

    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val passphrase = pendingExportPassphrase
        pendingExportPassphrase = ""
        if (uri == null) {
            status = "Settings backup export cancelled."
        } else {
            busy = true
            scope.launch {
                try {
                    val archive = withContext(Dispatchers.IO) {
                        SettingsBackupCodec.encode(SettingsBackupStore.capture(context), passphrase)
                    }
                    withContext(Dispatchers.IO) {
                        val output = requireNotNull(context.contentResolver.openOutputStream(uri, "wt")) {
                            "Could not open the selected file for writing."
                        }
                        output.use { it.write(archive) }
                    }
                    status = "Encrypted settings backup saved. Store its passphrase separately; it cannot be recovered."
                } catch (_: Exception) {
                    status = "Could not create the backup. Choose another destination and try again."
                } finally {
                    busy = false
                    exportPassphrase = ""
                    exportConfirmation = ""
                }
            }
        }
    }

    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        pendingRestoreUri = uri
        restorePassphrase = ""
        restorePreview = null
        if (uri == null) status = "Settings restore cancelled."
        else showRestorePassphrase = true
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Encrypted settings backup", style = MaterialTheme.typography.titleMedium)
        Text(
            "Exports only selected preferences: assistant style, appearance, voice, research policy, and proactive notification limits. " +
                "It excludes Knowledge and memory facts, conversations, databases, models, provider credentials, and scoped authorizations.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RowButtons(
            busy = busy,
            onExport = { showExportDialog = true },
            onImport = { importPicker.launch(arrayOf("application/octet-stream", "application/*", "*/*")) },
            exportLabel = if (busy) "Working…" else "Export settings",
            importLabel = "Restore settings",
        )
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
    }

    if (showExportDialog) AlertDialog(
        onDismissRequest = {
            showExportDialog = false
            exportPassphrase = ""
            exportConfirmation = ""
        },
        title = { Text("Create encrypted settings backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose a passphrase of at least 12 characters. The backup is encrypted before it is written to the file you choose.")
                OutlinedTextField(
                    value = exportPassphrase,
                    onValueChange = { exportPassphrase = it.take(256) },
                    label = { Text("Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    enabled = !busy,
                )
                OutlinedTextField(
                    value = exportConfirmation,
                    onValueChange = { exportConfirmation = it.take(256) },
                    label = { Text("Confirm passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    enabled = !busy,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && exportPassphrase.length >= 12 && exportPassphrase == exportConfirmation,
                onClick = {
                    pendingExportPassphrase = exportPassphrase
                    exportPassphrase = ""
                    exportConfirmation = ""
                    showExportDialog = false
                    val name = "zalmoxis-settings-${System.currentTimeMillis()}.zset"
                    exportPicker.launch(name)
                },
            ) { Text("Choose file") }
        },
        dismissButton = {
            TextButton(onClick = {
                showExportDialog = false
                exportPassphrase = ""
                exportConfirmation = ""
            }) { Text("Cancel") }
        },
    )

    if (showRestorePassphrase) AlertDialog(
        onDismissRequest = {
            showRestorePassphrase = false
            pendingRestoreUri = null
            restorePassphrase = ""
        },
        title = { Text("Unlock settings backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("The file is validated and decrypted locally. Nothing changes until you review and confirm the restore.")
                OutlinedTextField(
                    value = restorePassphrase,
                    onValueChange = { restorePassphrase = it.take(256) },
                    label = { Text("Backup passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    enabled = !busy,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && restorePassphrase.length >= 12 && pendingRestoreUri != null,
                onClick = {
                    val passphrase = restorePassphrase
                    val uri = requireNotNull(pendingRestoreUri)
                    showRestorePassphrase = false
                    busy = true
                    scope.launch {
                        try {
                            val parsed = withContext(Dispatchers.IO) {
                                val input = requireNotNull(context.contentResolver.openInputStream(uri)) {
                                    "Could not read the selected file."
                                }
                                input.use { SettingsBackupCodec.decode(readSettingsBackupBounded(it), passphrase) }
                            }
                            restorePreview = parsed
                        } catch (_: Exception) {
                            status = "Could not unlock or validate this backup. Check the passphrase and selected file."
                            pendingRestoreUri = null
                        } finally {
                            busy = false
                            restorePassphrase = ""
                        }
                    }
                },
            ) { Text("Unlock and review") }
        },
        dismissButton = {
            TextButton(onClick = {
                showRestorePassphrase = false
                pendingRestoreUri = null
                restorePassphrase = ""
            }) { Text("Cancel") }
        },
    )

    restorePreview?.let { backup ->
        AlertDialog(
            onDismissRequest = {
                restorePreview = null
                pendingRestoreUri = null
            },
            title = { Text("Replace selected settings?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This changes only the settings listed below. Existing Knowledge, conversations, databases, model files, provider credentials, and scoped authorizations stay on this device and are not imported.")
                    Text(settingsBackupSummary(backup), style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Public research: ${if (backup.publicResearch) "allowed" else "off"} · automatic: ${if (backup.automaticResearch) "on" else "off"} · background: ${if (backup.backgroundResearch) "on" else "off"}. " +
                            "Restored choices may allow network research or resume an already configured watch after the app reloads.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text("Voice, theme, persona, research, and notification settings will be overwritten by this file. Some open screens may need to be reopened to show restored values.")
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            try {
                                SettingsBackupStore.restore(context, backup)
                                status = "Selected settings restored. Knowledge, conversations, models, credentials, permissions, and scoped grants were unchanged."
                            } catch (_: Exception) {
                                status = "Restore failed before all settings could be applied. Reopen Settings and review the current values."
                            } finally {
                                busy = false
                                restorePreview = null
                                pendingRestoreUri = null
                            }
                        }
                    },
                ) { Text("Replace these settings") }
            },
            dismissButton = {
                TextButton(onClick = {
                    restorePreview = null
                    pendingRestoreUri = null
                }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun RowButtons(
    busy: Boolean,
    onExport: () -> Unit,
    onImport: () -> Unit,
    exportLabel: String,
    importLabel: String,
) {
    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(enabled = !busy, onClick = onExport) { Text(exportLabel) }
        OutlinedButton(enabled = !busy, onClick = onImport) { Text(importLabel) }
    }
}

private fun settingsBackupSummary(backup: SettingsBackupDocument): String = buildString {
    append("Assistant style: ${backup.persona.lowercase().replaceFirstChar { it.uppercase() }}\n")
    append("Theme: ${backup.themeMode.lowercase()} · voice mode: ${backup.voiceMode.lowercase()} · dictation: ${backup.dictationLanguage}\n")
    append("Research: public ${if (backup.publicResearch) "on" else "off"}, multilingual ${if (backup.multilingualResearch) "on" else "off"}\n")
    append("Notifications: ${if (backup.notificationsEnabled) "on" else "paused"}; quiet hours ${if (backup.quietHoursEnabled) "on" else "off"}, ${backup.quietStartHour}:00–${backup.quietEndHour}:00; max ${backup.maxNotificationsPerDay}/day")
}
