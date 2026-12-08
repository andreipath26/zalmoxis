package com.zalmoxis.app

import java.util.Locale

data class TranscriptSegment(
    val speakerLabel: String,
    val text: String,
    val timestampMs: Long = 0L,
)

data class MeetingCaptureSummary(
    val title: String,
    val markdownTranscript: String,
    val extractedCommitments: List<CommitmentCaptureProposal>,
    val speakerCount: Int,
)

/**
 * Competitive Parity: Offline Meeting Capture & Audio Scribe Engine.
 * Zero subscription/word-quota traps; explicit user-controlled capture with
 * speaker turn attribution and automatic Today commitment extraction.
 */
object MeetingCaptureEngine {
    private val TIMESTAMP_REGEX = Regex("""^\d{2}:\d{2}(?::\d{2})?(?:[.,]\d{3})?\s*-->\s*\d{2}:\d{2}.*$""")
    private val SPEAKER_REGEX = Regex("""^([A-Za-z][A-Za-z0-9 _.-]{1,28}):\s+(.+)$""")

    fun parseTranscript(rawText: String): List<TranscriptSegment> {
        val segments = mutableListOf<TranscriptSegment>()
        var currentSpeaker = "Speaker 1"
        for (rawLine in rawText.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() ||
                line.equals("WEBVTT", ignoreCase = true) ||
                line.all { it.isDigit() } ||
                TIMESTAMP_REGEX.matches(line)
            ) {
                continue
            }
            val cleaned = line.replace(Regex("<[^>]+>"), "").trim()
            if (cleaned.isEmpty()) continue
            val speakerMatch = SPEAKER_REGEX.matchEntire(cleaned)
            if (speakerMatch != null) {
                currentSpeaker = speakerMatch.groupValues[1].trim()
                val utterance = speakerMatch.groupValues[2].trim()
                if (utterance.isNotEmpty()) {
                    segments.add(TranscriptSegment(currentSpeaker, utterance))
                }
            } else {
                segments.add(TranscriptSegment(currentSpeaker, cleaned))
            }
        }
        return segments
    }

    fun summarizeAndExtract(
        rawText: String,
        meetingTitle: String = "Meeting Capture",
    ): MeetingCaptureSummary {
        val segments = parseTranscript(rawText)
        val speakers = segments.map { it.speakerLabel }.distinct()
        val md = buildString {
            appendLine("# $meetingTitle")
            appendLine("Speakers: ${speakers.joinToString(", ").ifBlank { "None" }}")
            appendLine()
            for (seg in segments) {
                appendLine("- **${seg.speakerLabel}:** ${seg.text}")
            }
        }.trim()

        val combinedText = segments.joinToString("\n") { it.text }
        val obligations = DocumentIngestionPolicy.extractObligations(combinedText)
        val proposals = mutableListOf<CommitmentCaptureProposal>()
        for (ob in obligations) {
            proposals.add(
                CommitmentCaptureProposal(
                    title = ob.obligationText.take(140),
                    dueLabel = ob.deadlineText,
                    sourceType = CommitmentSourceType.VOICE_NOTE,
                    sourceRef = meetingTitle,
                    sourceExcerpt = ob.obligationText,
                    explicitCapture = false,
                )
            )
        }
        for (seg in segments) {
            val chatProposal = CommitmentEngine.parseFromChat(seg.text)
            if (chatProposal != null && proposals.none { it.title.equals(chatProposal.title, ignoreCase = true) }) {
                proposals.add(
                    chatProposal.copy(
                        sourceType = CommitmentSourceType.VOICE_NOTE,
                        sourceRef = "$meetingTitle (${seg.speakerLabel})",
                    )
                )
            }
        }

        return MeetingCaptureSummary(
            title = meetingTitle,
            markdownTranscript = md,
            extractedCommitments = proposals,
            speakerCount = speakers.size,
        )
    }
}
