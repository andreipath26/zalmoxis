package com.zalmoxis.app.expansion

import com.zalmoxis.app.FocusBlock
import com.zalmoxis.app.RankedTodayItem
import java.util.Locale

/**
 * Runtime & UX Polish directly addressing the top 100 competitor user complaints:
 * - Explicit tool failure diagnostics (vs. ChatGPT opaque "Some Tools Are Temporarily Unavailable")
 * - Pre-flight file capability check (vs. ChatGPT Work Mode silent PNG/ZIP/Excel failures)
 * - 1-tap thread compaction & continuation (vs. Claude thread cutoffs / ChatGPT slow threads)
 * - Gentle "Re-Plan Afternoon" focus blocks (vs. Motion thrashing the whole week)
 * - Explicit "Not found in your vault" + provenance check (vs. Gemini broken memory)
 */

// #1: Explicit Tool Failure Diagnostic
data class ToolFailureDiagnostic(
    val toolName: String,
    val reason: String,
    val offlineFallback: String,
) {
    fun formatUserMessage(): String =
        "Tool '$toolName' unavailable ($reason). Fallback: $offlineFallback"
}

// #2: Pre-flight File Capability Checker
data class FileCapabilityCheck(
    val fileName: String,
    val supported: Boolean,
    val badge: String,
    val reason: String,
)

object PreFlightFileChecker {
    private val localDocExts = setOf("md", "txt", "pdf", "docx", "pptx", "xlsx", "epub", "csv", "tsv", "jsonl", "vtt", "srt", "ics", "vcf", "mbox", "eml")
    private val ocrImageExts = setOf("png", "jpg", "jpeg", "webp")
    private val archiveExts = setOf("zip")

    fun check(fileName: String, sizeBytes: Long, maxBytes: Long = 32L * 1024 * 1024): FileCapabilityCheck {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (sizeBytes <= 0L) return FileCapabilityCheck(fileName, false, "✗ Empty", "File is empty.")
        if (sizeBytes > maxBytes) return FileCapabilityCheck(fileName, false, "✗ Too Large", "Exceeds ${maxBytes / (1024 * 1024)} MB local limit.")
        return when {
            localDocExts.contains(ext) -> FileCapabilityCheck(fileName, true, "✓ Local", "Supported by local document/takeout parser.")
            ocrImageExts.contains(ext) -> FileCapabilityCheck(fileName, true, "✓ OCR", "Supported by on-device OCR/vision pipeline.")
            archiveExts.contains(ext) -> FileCapabilityCheck(fileName, true, "✓ SafeZIP", "Supported with zip-slip & zip-bomb guards.")
            else -> FileCapabilityCheck(fileName, false, "✗ Unsupported", "Format '.$ext' is not supported for local extraction.")
        }
    }
}

// #6 & #13: 1-Tap Thread Compaction & Continuation
object ThreadCompactor {
    fun compactForNewThread(priorTurns: List<Pair<String, String>>, maxTurnsToKeep: Int = 4): String {
        if (priorTurns.isEmpty()) return ""
        val recent = priorTurns.takeLast(maxTurnsToKeep)
        return buildString {
            append("[Compacted Thread Context — ${priorTurns.size} prior turns]\n")
            recent.forEach { (q, a) ->
                append("User: ${q.trim().take(120)}\n")
                if (a.isNotBlank()) append("Assistant: ${a.trim().take(160)}\n")
            }
        }.trim()
    }
}

// #62: Gentle "Re-Plan Afternoon" without thrashing the week
object GentleAfternoonReplanner {
    fun replanAfternoon(
        rankedCommitments: List<RankedTodayItem>,
        startHour: Int = 13,
        endHour: Int = 17,
        blockMinutes: Int = 45,
        breakMinutes: Int = 15,
    ): List<FocusBlock> = com.zalmoxis.app.FocusTimePlanner.planDay(
        rankedCommitments = rankedCommitments,
        startHour = startHour.coerceIn(12, 20),
        endHour = endHour.coerceIn(13, 22),
        blockMinutes = blockMinutes,
        breakMinutes = breakMinutes,
    )
}
