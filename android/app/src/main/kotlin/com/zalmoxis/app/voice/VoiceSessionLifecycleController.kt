package com.zalmoxis.app.voice

import android.content.Context
import com.zalmoxis.app.ExtraVoicePacks
import com.zalmoxis.app.KokoroPack
import com.zalmoxis.app.KokoroVoices
import com.zalmoxis.app.VoiceDevicePolicy
import com.zalmoxis.app.VoiceMode
import com.zalmoxis.app.VoicePack
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

enum class VoiceSessionPhase {
    IDLE,
    PREPARING,
    LISTENING,
    THINKING,
    SPEAKING,
    PAUSED_INTERRUPTED,
}

internal data class FunctionalVoiceOptions(
    val supportedModes: List<VoiceMode>,
    val downloadablePacks: List<VoicePack>,
    val supportsKokoro: Boolean,
    val statusNote: String,
)

/**
 * Coordinates atomic teardown across microphone capture, TTS audio playback,
 * running LLM inference, Bluetooth/AudioFocus routing, and LiveVoiceService FGS.
 */
internal class VoiceSessionLifecycleController {
    private val lock = Any()
    private val epochCounter = AtomicLong(0L)
    private val activeAudioFocusCount = AtomicInteger(0)

    @Volatile
    var phase: VoiceSessionPhase = VoiceSessionPhase.IDLE
        private set

    private var cancelCaptureHook: (() -> Unit)? = null
    private var stopPlaybackHook: (() -> Unit)? = null
    private var cancelInferenceHook: (() -> Unit)? = null
    private var closeRouteHook: (() -> Unit)? = null
    private var stopServiceHook: (() -> Unit)? = null

    fun beginSession(
        onCancelCapture: () -> Unit,
        onStopPlayback: () -> Unit,
        onCancelInference: () -> Unit,
        onCloseAudioRoute: () -> Unit,
        onStopForegroundService: () -> Unit,
    ): Long = synchronized(lock) {
        stopLocked()
        val epoch = epochCounter.incrementAndGet()
        cancelCaptureHook = onCancelCapture
        stopPlaybackHook = onStopPlayback
        cancelInferenceHook = onCancelInference
        closeRouteHook = onCloseAudioRoute
        stopServiceHook = onStopForegroundService
        activeAudioFocusCount.set(1)
        phase = VoiceSessionPhase.PREPARING
        epoch
    }

    fun updatePhase(expectedEpoch: Long, nextPhase: VoiceSessionPhase): Boolean = synchronized(lock) {
        if (epochCounter.get() != expectedEpoch || phase == VoiceSessionPhase.IDLE && nextPhase != VoiceSessionPhase.PREPARING) {
            return false
        }
        phase = nextPhase
        true
    }

    fun currentEpoch(): Long = epochCounter.get()

    fun isAudioFocusActive(): Boolean = activeAudioFocusCount.get() > 0

    fun stopAll(): Boolean = synchronized(lock) {
        stopLocked()
    }

    private fun stopLocked(): Boolean {
        val wasActive = phase != VoiceSessionPhase.IDLE ||
            cancelCaptureHook != null ||
            stopPlaybackHook != null ||
            cancelInferenceHook != null ||
            closeRouteHook != null ||
            stopServiceHook != null
        epochCounter.incrementAndGet()
        phase = VoiceSessionPhase.IDLE
        activeAudioFocusCount.set(0)
        val cap = cancelCaptureHook
        val play = stopPlaybackHook
        val inf = cancelInferenceHook
        val route = closeRouteHook
        val svc = stopServiceHook
        cancelCaptureHook = null
        stopPlaybackHook = null
        cancelInferenceHook = null
        closeRouteHook = null
        stopServiceHook = null
        runCatching { cap?.invoke() }
        runCatching { inf?.invoke() }
        runCatching { play?.invoke() }
        runCatching { route?.invoke() }
        runCatching { svc?.invoke() }
        return wasActive
    }
}

/**
 * Ensures Settings UI never advertises nonfunctional or unsupported voice engines/packs
 * (e.g., neural voice packs on low-RAM devices or locales without verified voices).
 */
internal object FunctionalVoiceCapabilityPolicy {
    fun evaluateOptions(
        locale: Locale,
        lowMemoryDevice: Boolean,
        kokoroAlreadyInstalled: Boolean,
        installedPackIds: Set<String> = emptySet(),
    ): FunctionalVoiceOptions {
        val packsForLocale = ExtraVoicePacks.available(locale)
        val kokoroVoicesForLocale = KokoroVoices.forLocale(locale)
        if (lowMemoryDevice) {
            return FunctionalVoiceOptions(
                supportedModes = listOf(VoiceMode.AUTO, VoiceMode.FAST, VoiceMode.SAVER),
                downloadablePacks = emptyList(),
                supportsKokoro = false,
                statusNote = "Low-memory mode active: heavyweight neural voice packs hidden; Android offline speech and lightweight modes remain active.",
            )
        }
        val usablePacks = packsForLocale.filter {
            // Only surface packs that actually have curated SHA-256 verification metadata or are already installed
            it.sha.matches(Regex("^[a-f0-9]{64}$")) || it.id in installedPackIds
        }
        return FunctionalVoiceOptions(
            supportedModes = VoiceMode.entries.toList(),
            downloadablePacks = usablePacks,
            supportsKokoro = kokoroVoicesForLocale.isNotEmpty() || kokoroAlreadyInstalled,
            statusNote = if (usablePacks.isEmpty()) {
                "Android installed offline speech & Google on-device neural voices available for ${locale.toLanguageTag()}."
            } else {
                "Verified optional neural voice packs available for ${locale.toLanguageTag()}."
            },
        )
    }

    fun evaluateOptions(context: Context, locale: Locale): FunctionalVoiceOptions {
        val lowMem = VoiceDevicePolicy.lowMemory(context)
        val kokoroInstalled = KokoroPack.installed(context)
        val installedIds = ExtraVoicePacks.available(locale)
            .filter { ExtraVoicePacks.installed(context, it) }
            .map { it.id }
            .toSet()
        return evaluateOptions(locale, lowMem, kokoroInstalled, installedIds)
    }
}
