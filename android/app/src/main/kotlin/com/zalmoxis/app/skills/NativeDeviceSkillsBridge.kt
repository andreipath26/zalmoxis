package com.zalmoxis.app.skills

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import com.zalmoxis.app.security.ActionPreviewRequest
import com.zalmoxis.app.security.ConsequentialActionType
import java.io.File
import java.util.Locale

enum class NativeSkillRoute {
    CALENDAR,
    ALARM,
    EMAIL_DRAFT,
    FILE_LIST,
    FILE_READ,
    FILE_WRITE,
}

data class SkillActionProposal(
    val route: NativeSkillRoute,
    val requiredCapability: String,
    val title: String,
    val params: Map<String, String>,
    val previewRequest: ActionPreviewRequest?,
)

object NativeDeviceSkillsBridge {

    fun parseSkillIntent(query: String, persona: SkillPersona = SkillPersona.FRIDAY): SkillActionProposal? {
        val trimmed = query.trim()
        val lower = trimmed.lowercase(Locale.US)

        // 1. File Management (scoped private workspace_files dir)
        if (lower == "list files" || lower == "show files") {
            return SkillActionProposal(
                route = NativeSkillRoute.FILE_LIST,
                requiredCapability = "notes",
                title = "List scoped workspace files",
                params = emptyMap(),
                previewRequest = null,
            )
        }
        val readFileMatch = Regex("""^read\s+file\s+([A-Za-z0-9._-]+)$""", RegexOption.IGNORE_CASE).matchEntire(trimmed)
        if (readFileMatch != null) {
            return SkillActionProposal(
                route = NativeSkillRoute.FILE_READ,
                requiredCapability = "notes",
                title = "Read workspace file ${readFileMatch.groupValues[1]}",
                params = mapOf("fileName" to readFileMatch.groupValues[1]),
                previewRequest = null,
            )
        }
        val writeFileMatch = Regex("""^(?:save|write)\s+file\s+([A-Za-z0-9._-]+)\s*:\s*(.+)$""", RegexOption.IGNORE_CASE)
            .matchEntire(trimmed)
        if (writeFileMatch != null) {
            val fileName = writeFileMatch.groupValues[1]
            val content = writeFileMatch.groupValues[2].trim()
            return SkillActionProposal(
                route = NativeSkillRoute.FILE_WRITE,
                requiredCapability = "notes",
                title = "Write workspace file $fileName",
                params = mapOf("fileName" to fileName, "content" to content),
                previewRequest = ActionPreviewRequest(
                    actionType = ConsequentialActionType.EXPORT_PORTABLE_DATA,
                    title = "Save scoped workspace file: $fileName",
                    destination = "Private workspace_files/$fileName",
                    payloadSummary = content.take(120),
                    scopeDescription = "Persona: ${persona.name} · Scoped local file write",
                    expectedEffect = "Writes $fileName inside private app storage.",
                    undoOrCompensatingAction = "Delete or overwrite $fileName in workspace_files",
                ),
            )
        }

        // 2. Alarm Skill
        val alarmMatch = Regex("""^set\s+(?:an\s+)?alarm\s+(?:for\s+)?(\d{1,2}):(\d{2})(?:\s+(?:for|about|label)\s+(.+))?$""", RegexOption.IGNORE_CASE)
            .matchEntire(trimmed)
        if (alarmMatch != null) {
            val hour = alarmMatch.groupValues[1].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
            val minute = alarmMatch.groupValues[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
            val label = alarmMatch.groupValues[3].trim().ifBlank { "Zalmoxis Alarm" }
            val timeStr = "%02d:%02d".format(Locale.US, hour, minute)
            return SkillActionProposal(
                route = NativeSkillRoute.ALARM,
                requiredCapability = "alarms",
                title = "Set alarm for $timeStr",
                params = mapOf("hour" to hour.toString(), "minute" to minute.toString(), "label" to label),
                previewRequest = ActionPreviewRequest(
                    actionType = ConsequentialActionType.SET_REMINDER,
                    title = "Set Alarm for $timeStr",
                    destination = "Android Clock",
                    payloadSummary = label,
                    scopeDescription = "Persona: ${persona.name} · Native Alarm Skill",
                    expectedEffect = "Sets local alarm at $timeStr via AlarmClock.",
                    undoOrCompensatingAction = "Disable or delete alarm in Android Clock",
                ),
            )
        }

        // 3. Calendar Skill
        val calMatch = Regex("""^(?:schedule|add)\s+(?:calendar\s+event|meeting)\s+(.+)$""", RegexOption.IGNORE_CASE)
            .matchEntire(trimmed)
        if (calMatch != null) {
            val title = calMatch.groupValues[1].trim()
            return SkillActionProposal(
                route = NativeSkillRoute.CALENDAR,
                requiredCapability = "calendar",
                title = "Schedule calendar event: $title",
                params = mapOf("title" to title),
                previewRequest = ActionPreviewRequest(
                    actionType = ConsequentialActionType.SCHEDULE_CALENDAR,
                    title = "Schedule Calendar Event",
                    destination = "Local Calendar",
                    payloadSummary = title,
                    scopeDescription = "Persona: ${persona.name} · Native Calendar Skill",
                    expectedEffect = "Creates local calendar entry and opens Android Calendar.",
                    undoOrCompensatingAction = "Delete event from Calendar",
                ),
            )
        }

        // 4. Email Drafting Skill (never auto-sends)
        val emailMatch = Regex(
            """^draft\s+email\s+to\s+([^\s]+@[^\s]+)(?:\s+subject\s+([^:]+?))?(?:\s*:\s*(.+))?$""",
            RegexOption.IGNORE_CASE,
        ).matchEntire(trimmed)
        if (emailMatch != null) {
            val to = emailMatch.groupValues[1].trim()
            val subject = emailMatch.groupValues[2].trim().ifBlank { "Follow-up" }
            val body = emailMatch.groupValues[3].trim().ifBlank { "" }
            return SkillActionProposal(
                route = NativeSkillRoute.EMAIL_DRAFT,
                requiredCapability = "email_draft",
                title = "Draft email to $to",
                params = mapOf("to" to to, "subject" to subject, "body" to body),
                previewRequest = ActionPreviewRequest(
                    actionType = ConsequentialActionType.CREATE_EMAIL_DRAFT,
                    title = "Create Email Draft (No Auto-Send)",
                    destination = to,
                    payloadSummary = "Subject: $subject" + if (body.isNotBlank()) " · $body" else "",
                    scopeDescription = "Persona: ${persona.name} · Email Drafting Skill",
                    expectedEffect = "Saves local draft and opens email client compose window.",
                    undoOrCompensatingAction = "Discard draft in email client",
                ),
            )
        }

        return null
    }

    fun isPersonaAllowed(persona: SkillPersona, capability: String): Boolean {
        if (persona.name == SkillPersona.KAREN.name) {
            return capability in persona.allowedCapabilities
        }
        return capability in persona.allowedCapabilities
    }

    fun composePlan(compoundQuery: String, persona: SkillPersona = SkillPersona.FRIDAY): List<SkillActionProposal> {
        val parts = compoundQuery.split(Regex("""\s+(?:and\s+then|then)\s+|;\s*""", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        return parts.mapNotNull { parseSkillIntent(it, persona) }
    }

    fun workspaceFilesDir(context: Context): File =
        File(context.filesDir, "workspace_files").apply { mkdirs() }

    fun executeApproved(context: Context, proposal: SkillActionProposal): ActionResult {
        return when (proposal.route) {
            NativeSkillRoute.FILE_LIST -> {
                val files = FileManagementSkill.listApprovedFiles(workspaceFilesDir(context))
                val msg = if (files.isEmpty()) "No files in workspace_files yet." else "Workspace files:\n" + files.joinToString("\n") { "• $it" }
                ActionResult(true, msg, "local-read")
            }
            NativeSkillRoute.FILE_READ -> {
                val fileName = proposal.params["fileName"].orEmpty()
                val text = FileManagementSkill.readApprovedFile(workspaceFilesDir(context), fileName)
                ActionResult(true, "File '$fileName':\n$text", "local-read")
            }
            NativeSkillRoute.FILE_WRITE -> {
                val fileName = proposal.params["fileName"].orEmpty()
                val content = proposal.params["content"].orEmpty()
                FileManagementSkill.writeApprovedFile(workspaceFilesDir(context), fileName, content)
            }
            NativeSkillRoute.ALARM -> {
                val hour = proposal.params["hour"]?.toIntOrNull() ?: 8
                val minute = proposal.params["minute"]?.toIntOrNull() ?: 0
                val label = proposal.params["label"].orEmpty()
                val res = AlarmReminderSkill.setAlarm(hour, minute, label)
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, minute)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }.fold(
                    onSuccess = { res.copy(message = "Opened Android confirmation; completion has not been verified.") },
                    onFailure = { ActionResult(false, "No available app could open the requested action.", res.auditHash) },
                )
            }
            NativeSkillRoute.CALENDAR -> {
                val title = proposal.params["title"].orEmpty()
                val now = System.currentTimeMillis()
                val res = CalendarSkill.createEvent(title, now + 3_600_000L, now + 7_200_000L)
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    data = CalendarContract.Events.CONTENT_URI
                    putExtra(CalendarContract.Events.TITLE, title)
                    putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, now + 3_600_000L)
                    putExtra(CalendarContract.EXTRA_EVENT_END_TIME, now + 7_200_000L)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }.fold(
                    onSuccess = { res.copy(message = "Opened Android confirmation; completion has not been verified.") },
                    onFailure = { ActionResult(false, "No available app could open the requested action.", res.auditHash) },
                )
            }
            NativeSkillRoute.EMAIL_DRAFT -> {
                val to = proposal.params["to"].orEmpty()
                val subject = proposal.params["subject"].orEmpty()
                val body = proposal.params["body"].orEmpty()
                val draft = EmailDraftingSkill.createDraft(to, subject, body)
                val intent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:${Uri.encode(to)}")
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, body)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val opened = runCatching { context.startActivity(intent) }
                ActionResult(
                    success = opened.isSuccess,
                    message = if (opened.isFailure) "Could not open an email client." else "Email draft '${draft.id}' created for $to (Subject: $subject). Not auto-sent.",
                    auditHash = draft.id,
                )
            }
        }
    }
}
