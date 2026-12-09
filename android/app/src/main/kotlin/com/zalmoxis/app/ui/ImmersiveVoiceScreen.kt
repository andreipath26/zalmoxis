package com.zalmoxis.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

internal enum class VoiceSessionState(val label: String) {
    IDLE("Ready when you are"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    MUTED("Microphone muted"),
    INTERRUPTED("Speech interrupted"),
    WAITING_FOR_PERMISSION("Microphone permission needed"),
    FAILED("Voice session needs attention"),
}

@Composable
internal fun ImmersiveVoiceScreen(
    state: VoiceSessionState,
    transcript: String,
    assistantReply: String,
    captionsVisible: Boolean,
    outputRouteLabel: String?,
    errorMessage: String?,
    onStart: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onInterrupt: () -> Unit,
    onToggleCaptions: () -> Unit,
    onChooseAudioOutput: (() -> Unit)? = null,
    onReturnToChat: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val inSession = state != VoiceSessionState.IDLE &&
        state != VoiceSessionState.FAILED &&
        state != VoiceSessionState.WAITING_FOR_PERMISSION

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onReturnToChat) { Text("Back to Chat") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onOpenVoiceSettings) { Text("Voice settings") }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            VoiceStateOrb(state = state)
            Text(state.label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            if (outputRouteLabel != null) {
                Text(
                    "Audio output · $outputRouteLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        errorMessage,
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            if (captionsVisible) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            transcript.ifBlank {
                                if (state == VoiceSessionState.LISTENING) "Your words will appear here."
                                else "Transcript appears here when available."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        if (assistantReply.isNotBlank()) {
                            Text(
                                assistantReply,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                Text(
                    "Transcript hidden",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (inSession) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = onToggleMute, modifier = Modifier.weight(1f)) {
                        Text(if (state == VoiceSessionState.MUTED) "Unmute" else "Mute")
                    }
                    if (state == VoiceSessionState.SPEAKING) {
                        OutlinedButton(onClick = onInterrupt, modifier = Modifier.weight(1f)) {
                            Text("Interrupt")
                        }
                    }
                    OutlinedButton(onClick = onToggleCaptions, modifier = Modifier.weight(1f)) {
                        Text(if (captionsVisible) "Hide text" else "Show text")
                    }
                }
                Button(onClick = onEnd, modifier = Modifier.fillMaxWidth()) { Text("End conversation") }
            } else {
                Button(
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (state == VoiceSessionState.WAITING_FOR_PERMISSION) "Allow microphone to continue" else "Start conversation")
                }
                if (state == VoiceSessionState.WAITING_FOR_PERMISSION) {
                    Text(
                        "Zalmoxis needs microphone access to start a voice conversation.",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                onChooseAudioOutput?.let { chooseOutput ->
                    OutlinedButton(onClick = chooseOutput, modifier = Modifier.fillMaxWidth()) {
                        Text("Audio output")
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceStateOrb(state: VoiceSessionState) {
    val color = when (state) {
        VoiceSessionState.FAILED, VoiceSessionState.WAITING_FOR_PERMISSION -> MaterialTheme.colorScheme.error
        VoiceSessionState.LISTENING, VoiceSessionState.SPEAKING -> MaterialTheme.colorScheme.primary
        VoiceSessionState.THINKING, VoiceSessionState.INTERRUPTED -> MaterialTheme.colorScheme.tertiary
        VoiceSessionState.MUTED -> MaterialTheme.colorScheme.secondary
        VoiceSessionState.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = Modifier
            .size(208.dp)
            .semantics { contentDescription = "Voice visualizer: ${state.label}" },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Canvas(Modifier.padding(20.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.3f
            drawCircle(color = color.copy(alpha = 0.22f), radius = radius * 1.5f, center = center)
            drawCircle(color = color.copy(alpha = 0.65f), radius = radius, center = center, style = Stroke(width = 3.dp.toPx()))
            drawCircle(color = color, radius = radius * 0.48f, center = center)
        }
    }
}


internal fun voiceSessionStateFromRuntime(
    active: Boolean,
    phase: String,
    muted: Boolean,
    permissionRequired: Boolean = false,
    hasError: Boolean = false,
): VoiceSessionState {
    if (permissionRequired) return VoiceSessionState.WAITING_FOR_PERMISSION
    if (hasError) return VoiceSessionState.FAILED
    if (!active) return VoiceSessionState.IDLE
    if (muted || phase.equals("Microphone muted", ignoreCase = true)) return VoiceSessionState.MUTED
    return when {
        phase.contains("speak", ignoreCase = true) -> VoiceSessionState.SPEAKING
        phase.contains("interrupt", ignoreCase = true) ||
            phase.contains("paused", ignoreCase = true) -> VoiceSessionState.INTERRUPTED
        phase.contains("think", ignoreCase = true) ||
            phase.contains("prepar", ignoreCase = true) -> VoiceSessionState.THINKING
        phase.contains("listen", ignoreCase = true) -> VoiceSessionState.LISTENING
        else -> VoiceSessionState.LISTENING
    }
}
