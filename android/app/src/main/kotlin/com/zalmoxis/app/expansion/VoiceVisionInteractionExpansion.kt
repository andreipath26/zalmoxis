package com.zalmoxis.app.expansion

import java.util.Locale

/**
 * 60-Point Mega Expansion — Section 4 (#37–#46): Voice, Vision & Live Device Interaction.
 */

// #37: Live Camera Viewfinder Q&A payload
data class CameraQaRequest(val frameDescriptionOrOcr: String, val question: String)

// #38: Android Auto / Car-Mode Hands-Free Brief
object CarModeBriefFormatter {
    fun formatSpokenBrief(topThree: List<String>): String =
        if (topThree.isEmpty()) "No urgent items for Today."
        else "Top priorities: " + topThree.take(3).mapIndexed { i, t -> "${i + 1}: $t" }.joinToString(". ")
}

// #39: Floating Quick-Capture Bubble policy
object FloatingBubblePolicy {
    fun canShowOverlay(overlayPermissionGranted: Boolean, userOptIn: Boolean): Boolean =
        overlayPermissionGranted && userOptIn
}

// #40: Lock-Screen Quick Capture shortcut state
data class LockScreenGlanceState(val openCount: Int, val quickCaptureEnabled: Boolean)

// #41: Post-Call Commitment Prompt
object PostCallPromptPolicy {
    fun buildPrompt(contactName: String?): String =
        "Log any commitments from your call${contactName?.let { " with $it" }.orEmpty()}?"
}

// #42: Custom Wake-Word Enrollment
data class WakeWordProfile(val phrase: String, val sampleCount: Int) {
    val isEnrolled: Boolean get() = phrase.isNotBlank() && sampleCount >= 3
}

// #43: Prosody / Urgency Detection
object ProsodyUrgencyDetector {
    fun isUrgentVoiceCue(transcript: String, speechRateWpm: Int): Boolean =
        speechRateWpm >= 175 || listOf("urgent", "asap", "right now", "emergency").any { transcript.contains(it, ignoreCase = true) }
}

// #44: Silent-Mode Haptic Confirmation Patterns
enum class HapticCuePattern(val durationsMs: LongArray) {
    COMMITMENT_SAVED(longArrayOf(0, 40)),
    FOCUS_ENDING(longArrayOf(0, 60, 50, 60)),
    ACTION_BLOCKED(longArrayOf(0, 120, 40, 120)),
}

// #45: Multi-Page Camera Document Scanner bundle
data class ScannedPdfPage(val pageNumber: Int, val ocrText: String)

// #46: Spatial Whiteboard Stitcher
object WhiteboardStitcher {
    fun mergeOverlappingOcr(panelTexts: List<String>): String =
        panelTexts.flatMap { it.lines() }.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")
}
