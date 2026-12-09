package com.zalmoxis.app

import android.content.Context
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
    private val json = Json { prettyPrint = false; explicitNulls = true }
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
        require(archive.size in (magic.size + 28)..MAX_ARCHIVE_BYTES) { "Invalid or oversized settings backup." }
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
            createdAtEpochMs = element("created_at_epoch_ms").jsonPrimitive.content.toLongOrNull()
                ?: throw IllegalArgumentException("Invalid settings backup timestamp."),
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
        require(com.zalmoxis.app.skills.SkillPersona.values().any { it.name == document.persona }) { "Unsupported assistant persona." }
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
