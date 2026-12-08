package com.zalmoxis.app.fusion

import com.zalmoxis.app.DeviceSnapshot
import com.zalmoxis.app.ThermalTier
import com.zalmoxis.app.expansion.AuditLogEntry
import com.zalmoxis.app.expansion.OfflineAuditLog
import com.zalmoxis.app.expansion.ThermalBatteryGovernor
import com.zalmoxis.app.security.ActionPreviewRequest
import com.zalmoxis.app.security.ConsequentialActionType
import java.security.MessageDigest
import kotlin.math.sqrt

/**
 * Track 1: Real-Time Multimodal Sensor Fusion & Proactive Context Engine.
 *
 * Strictly opt-in and disabled by default. Raw sensor frames stay in volatile memory only,
 * are zeroed immediately after inference, and never leave the device.
 */
data class SensorFusionConfig(
    val enabled: Boolean = false,
    val audioEnabled: Boolean = false,
    val cameraEnabled: Boolean = false,
    val micPermissionGranted: Boolean = false,
    val cameraPermissionGranted: Boolean = false,
    val foregroundServiceActive: Boolean = false,
    val vadRmsThreshold: Double = 0.04,
    val baseFrameIntervalMs: Long = 5_000L,
)

data class FusionScheduleDecision(
    val allowed: Boolean,
    val effectiveFrameIntervalMs: Long,
    val reason: String,
)

data class SensorSignalInput(
    val timestampMs: Long,
    val audioPcmSamples: ShortArray? = null,
    val cameraFrameBytes: ByteArray? = null,
    val calendarContext: String? = null,
    val commuteContext: String? = null,
    val activeAppPackage: String? = null,
)

data class EphemeralFusionContext(
    val timestampMs: Long,
    val vadTriggered: Boolean,
    val visualChangeDetected: Boolean,
    val multimodalSummary: String,
    val suggestedAction: ActionPreviewRequest?,
)

class MultimodalContextFusionEngine(
    private val auditLog: OfflineAuditLog = OfflineAuditLog(),
    private val maxEphemeralWindow: Int = 10,
) {
    private val ephemeralWindow = ArrayDeque<EphemeralFusionContext>()
    private var lastFrameDigest: String? = null
    private var lastInferenceMs: Long = 0L

    fun evaluateSchedule(
        config: SensorFusionConfig,
        snapshot: DeviceSnapshot,
    ): FusionScheduleDecision {
        if (!config.enabled) {
            return FusionScheduleDecision(false, 0L, "Fail-closed: multimodal sensor fusion is disabled by default.")
        }
        if (!config.foregroundServiceActive) {
            return FusionScheduleDecision(false, 0L, "Fail-closed: visible foreground service indicator is required.")
        }
        if (config.audioEnabled && !config.micPermissionGranted) {
            return FusionScheduleDecision(false, 0L, "Fail-closed: RECORD_AUDIO permission not granted.")
        }
        if (config.cameraEnabled && !config.cameraPermissionGranted) {
            return FusionScheduleDecision(false, 0L, "Fail-closed: CAMERA permission not granted.")
        }

        val thermalInt = when (snapshot.thermalTier) {
            ThermalTier.NOMINAL -> 0
            ThermalTier.WARM -> 2
            ThermalTier.THROTTLED, ThermalTier.CRITICAL -> 4
        }
        val gov = ThermalBatteryGovernor.evaluate(
            batteryPercent = snapshot.batteryPercent ?: 100,
            isCharging = snapshot.isCharging,
            thermalLevel = thermalInt,
        )
        if (gov.preferSmallOrCloudModel) {
            return FusionScheduleDecision(false, 0L, "Paused by ThermalBatteryGovernor: ${gov.reason}")
        }
        val interval = if (thermalInt >= 2) config.baseFrameIntervalMs * 3 else config.baseFrameIntervalMs
        return FusionScheduleDecision(true, interval, "Active (${gov.reason})")
    }

    fun processSignal(
        config: SensorFusionConfig,
        snapshot: DeviceSnapshot,
        signal: SensorSignalInput,
        multimodalInfer: (audioCue: String?, visualCue: String?, deviceCue: String) -> String,
    ): EphemeralFusionContext? {
        val schedule = evaluateSchedule(config, snapshot)
        if (!schedule.allowed) {
            auditLog.record(
                AuditLogEntry(
                    timestampMs = signal.timestampMs,
                    category = "sensor_fusion",
                    target = "fusion_gate",
                    allowed = false,
                    detail = schedule.reason,
                )
            )
            // Zero volatile buffers immediately even when gated
            signal.cameraFrameBytes?.fill(0)
            signal.audioPcmSamples?.fill(0)
            return null
        }

        return try {
            val vadTriggered = config.audioEnabled && signal.audioPcmSamples != null &&
                computeRms(signal.audioPcmSamples) >= config.vadRmsThreshold

            val frameDigest = if (config.cameraEnabled && signal.cameraFrameBytes != null &&
                (signal.timestampMs - lastInferenceMs >= schedule.effectiveFrameIntervalMs || lastInferenceMs == 0L)
            ) {
                sha256Hex(signal.cameraFrameBytes)
            } else {
                null
            }
            val visualChanged = frameDigest != null && frameDigest != lastFrameDigest
            if (frameDigest != null) {
                lastFrameDigest = frameDigest
                lastInferenceMs = signal.timestampMs
            }

            if (!vadTriggered && !visualChanged) {
                return null
            }

            val audioCue = if (vadTriggered) "Speech activity detected" else null
            val visualCue = if (visualChanged) "Visual frame delta (${frameDigest?.take(8)})" else null
            val deviceCue = listOfNotNull(
                signal.calendarContext?.let { "cal:$it" },
                signal.commuteContext?.let { "commute:$it" },
                signal.activeAppPackage?.let { "app:$it" },
            ).joinToString(" | ")

            val summary = multimodalInfer(audioCue, visualCue, deviceCue)
            val suggested = if (summary.contains("remind", ignoreCase = true) ||
                summary.contains("follow up", ignoreCase = true) ||
                summary.contains("schedule", ignoreCase = true)
            ) {
                ActionPreviewRequest(
                    actionType = ConsequentialActionType.SET_REMINDER,
                    title = "Proactive Fusion Suggestion",
                    destination = "Local Today Queue (Preview Required)",
                    payloadSummary = summary.take(140),
                    scopeDescription = "Suggested by on-device multimodal fusion; requires user confirmation.",
                    expectedEffect = "Adds reminder to Today only after explicit approval.",
                    undoOrCompensatingAction = "Dismiss or delete from Today.",
                    sourceRef = "fusion://ephemeral/${signal.timestampMs}",
                )
            } else {
                null
            }

            val ctx = EphemeralFusionContext(
                timestampMs = signal.timestampMs,
                vadTriggered = vadTriggered,
                visualChangeDetected = visualChanged,
                multimodalSummary = summary,
                suggestedAction = suggested,
            )
            if (ephemeralWindow.size >= maxEphemeralWindow) ephemeralWindow.removeFirst()
            ephemeralWindow.addLast(ctx)

            auditLog.record(
                AuditLogEntry(
                    timestampMs = signal.timestampMs,
                    category = "sensor_fusion",
                    target = if (suggested != null) "action_preview_proposed" else "context_update",
                    allowed = true,
                    detail = "vad=$vadTriggered visual=$visualChanged summary=${summary.take(64)}",
                )
            )
            ctx
        } finally {
            // Release/wipe volatile sensor buffers immediately after inference
            signal.cameraFrameBytes?.fill(0)
            signal.audioPcmSamples?.fill(0)
        }
    }

    fun recentContextWindow(): List<EphemeralFusionContext> = ephemeralWindow.toList()

    private fun computeRms(samples: ShortArray): Double {
        if (samples.isEmpty()) return 0.0
        var sumSq = 0.0
        for (s in samples) {
            val norm = s.toDouble() / Short.MAX_VALUE
            sumSq += norm * norm
        }
        return sqrt(sumSq / samples.size)
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
