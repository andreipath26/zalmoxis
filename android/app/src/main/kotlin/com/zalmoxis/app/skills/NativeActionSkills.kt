package com.zalmoxis.app.skills

import java.io.File
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

/**
 * Phase 2 & 2.5: Native Device Action Skills & Scoped Execution
 */

data class ActionResult(
    val success: Boolean,
    val message: String,
    val auditHash: String,
    val payload: Map<String, Any?> = emptyMap(),
)

data class CalendarEvent(
    val id: String,
    val title: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val description: String?,
)

data class EmailDraft(
    val id: String,
    val recipient: String,
    val subject: String,
    val body: String,
    val isApproved: Boolean = false,
)

object CalendarSkill {
    private val localEvents = mutableListOf<CalendarEvent>()

    fun createEvent(title: String, startTimeMillis: Long, endTimeMillis: Long, description: String? = null): ActionResult {
        require(title.isNotBlank()) { "Event title cannot be blank" }
        require(endTimeMillis >= startTimeMillis) { "End time must be after start time" }

        val id = "cal-${System.currentTimeMillis()}-${localEvents.size}"
        val event = CalendarEvent(id, title.trim(), startTimeMillis, endTimeMillis, description)
        localEvents.add(event)

        val hash = sha256("CREATE_EVENT:$id:${event.title}")
        return ActionResult(true, "Calendar event '${event.title}' scheduled locally.", hash, mapOf("eventId" to id))
    }

    fun listEvents(startTimeMillis: Long, endTimeMillis: Long): List<CalendarEvent> {
        return localEvents.filter { it.startTimeMillis in startTimeMillis..endTimeMillis }
    }

    fun clearEventsForTesting() {
        localEvents.clear()
    }
}

object AlarmReminderSkill {
    private val activeAlarms = mutableListOf<Pair<Int, Int>>() // hour, minute
    private val activeReminders = mutableListOf<Pair<String, Long>>() // title, timestamp

    fun setAlarm(hour: Int, minute: Int, message: String): ActionResult {
        require(hour in 0..23) { "Hour must be between 0 and 23" }
        require(minute in 0..59) { "Minute must be between 0 and 59" }

        activeAlarms.add(hour to minute)
        val hash = sha256("SET_ALARM:$hour:$minute:$message")
        return ActionResult(true, "Alarm set for %02d:%02d: %s".format(hour, minute, message), hash)
    }

    fun setReminder(title: String, triggerTimeMillis: Long): ActionResult {
        require(title.isNotBlank()) { "Reminder title cannot be blank" }
        activeReminders.add(title to triggerTimeMillis)
        val hash = sha256("SET_REMINDER:$title:$triggerTimeMillis")
        return ActionResult(true, "Reminder scheduled for '$title'.", hash)
    }

    fun listAlarms(): List<Pair<Int, Int>> = activeAlarms.toList()
    fun listReminders(): List<Pair<String, Long>> = activeReminders.toList()
}

object FileManagementSkill {
    fun listApprovedFiles(baseDir: File): List<String> {
        if (!baseDir.exists() || !baseDir.isDirectory) return emptyList()
        return baseDir.walkTopDown().filter { it.isFile }.map { it.name }.toList()
    }

    fun readApprovedFile(baseDir: File, fileName: String): String {
        val basePath = baseDir.canonicalFile.toPath().normalize()
        val targetPath = basePath.resolve(fileName).normalize()
        require(targetPath.startsWith(basePath) && targetPath != basePath) { "Path traversal attempt blocked" }
        val target = targetPath.toFile()
        require(target.exists() && target.isFile) { "File not found: $fileName" }
        return target.readText(Charsets.UTF_8)
    }

    fun writeApprovedFile(baseDir: File, fileName: String, content: String): ActionResult {
        val basePath = baseDir.canonicalFile.toPath().normalize()
        val targetPath = basePath.resolve(fileName).normalize()
        require(targetPath.startsWith(basePath) && targetPath != basePath) { "Path traversal attempt blocked" }
        val target = targetPath.toFile()
        target.parentFile?.mkdirs()
        target.writeText(content, Charsets.UTF_8)
        val hash = sha256("WRITE_FILE:${target.name}:${content.length}")
        return ActionResult(true, "File '${target.name}' written successfully.", hash)
    }
}

object EmailDraftingSkill {
    private val drafts = mutableListOf<EmailDraft>()

    fun createDraft(recipient: String, subject: String, body: String): EmailDraft {
        require(recipient.contains("@")) { "Invalid email recipient" }
        require(subject.isNotBlank()) { "Subject cannot be blank" }

        val id = "draft-${System.currentTimeMillis()}-${drafts.size}"
        val draft = EmailDraft(id, recipient.trim(), subject.trim(), body.trim(), isApproved = false)
        drafts.add(draft)
        return draft
    }

    fun approveAndSendDraft(draftId: String): ActionResult {
        val idx = drafts.indexOfFirst { it.id == draftId }
        require(idx >= 0) { "Draft $draftId not found" }
        val draft = drafts[idx].copy(isApproved = true)
        drafts[idx] = draft

        val hash = sha256("SEND_EMAIL:${draft.id}:${draft.recipient}")
        return ActionResult(true, "Email to '${draft.recipient}' sent upon user approval.", hash)
    }

    fun listDrafts(): List<EmailDraft> = drafts.toList()
}

/**
 * Skill persona encapsulation (Karen / FRIDAY / DUME)
 */
data class SkillPersona(
    val name: String,
    val roleDescription: String,
    val allowedCapabilities: Set<String>,
    val systemPromptConstraint: String,
) {
    companion object {
        val KAREN = SkillPersona(
            name = "Karen",
            roleDescription = "Rigorous personal security and compliance officer",
            allowedCapabilities = setOf("read_audit", "check_permissions", "revoke_grants"),
            systemPromptConstraint = "Never authorize external network calls or approve high-impact grants without explicit confirmation.",
        )
        val DUME = SkillPersona(
            name = "D.U.M.-E",
            roleDescription = "Deterministic Instant Skills Runner",
            allowedCapabilities = setOf("math_calc", "unit_convert", "date_time"),
            systemPromptConstraint = "Execute sub-100ms deterministic calculations without calling external tools or cloud models.",
        )
        val FRIDAY = SkillPersona(
            name = "F.R.I.D.A.Y.",
            roleDescription = "On-Device Tactical Executive Assistant",
            allowedCapabilities = setOf("calendar", "alarms", "notes", "email_draft"),
            systemPromptConstraint = "Local-first assistant prioritizing user privacy and immediate device responsiveness.",
        )
    }
}

/**
 * Skill Routing & Composition Engine
 */
object SkillRoutingEngine {
    fun routeQuery(query: String): String {
        val lower = query.trim().lowercase()
        return when {
            lower.startsWith("calc") || lower.matches(Regex("^[0-9\\s+\\-*/().^]+$")) -> "TIER_1_INSTANT_SKILLS"
            lower.contains("alarm") || lower.contains("remind") -> "NATIVE_ALARM_SKILL"
            lower.contains("calendar") || lower.contains("schedule") || lower.contains("meeting") -> "NATIVE_CALENDAR_SKILL"
            lower.contains("draft email") || lower.contains("send email") -> "NATIVE_EMAIL_SKILL"
            lower.contains("read file") || lower.contains("save file") -> "NATIVE_FILE_SKILL"
            else -> "TIER_3_AGENT_REASONING"
        }
    }
}

/**
 * Exportable Tamper-Evident Audit Log Exporter
 */
object AuditLogExporter {
    fun exportTamperEvidentJson(entries: List<Map<String, Any>>): String {
        val records = StringBuilder("[")
        var runningHash = "GENESIS_AUDIT_HASH"

        for ((idx, entry) in entries.withIndex()) {
            val pairs = entry.entries.joinToString(",") { (k, v) ->
                "\"$k\":\"$v\""
            }
            runningHash = sha256("$runningHash:{$pairs}")
            if (idx > 0) records.append(",")
            records.append("{$pairs,\"audit_merkle_hash\":\"$runningHash\"}")
        }
        records.append("]")

        val now = System.currentTimeMillis()
        return "{\"format_version\":\"1.0\",\"exported_at_ms\":$now,\"final_merkle_root\":\"$runningHash\",\"records\":$records}"
    }
}

private fun sha256(input: String): String {
    val md = MessageDigest.getInstance("SHA-256")
    val bytes = md.digest(input.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
}
