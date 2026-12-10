package com.zalmoxis.app

import com.zalmoxis.app.voice.FunctionalVoiceCapabilityPolicy
import com.zalmoxis.app.voice.VoiceSessionLifecycleController
import com.zalmoxis.app.voice.VoiceSessionPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class VoiceLifecycleHardeningTest {

    @Test
    fun stopAllTerminatesCapturePlaybackInferenceAudioRouteAndForegroundServiceAtomically() {
        val controller = VoiceSessionLifecycleController()
        var captureCancelled = 0
        var playbackStopped = 0
        var inferenceCancelled = 0
        var routeClosed = 0
        var serviceStopped = 0

        val epoch1 = controller.beginSession(
            onCancelCapture = { captureCancelled++ },
            onStopPlayback = { playbackStopped++ },
            onCancelInference = { inferenceCancelled++ },
            onCloseAudioRoute = { routeClosed++ },
            onStopForegroundService = { serviceStopped++ },
        )
        assertTrue(epoch1 > 0)
        assertEquals(VoiceSessionPhase.PREPARING, controller.phase)
        assertTrue(controller.isAudioFocusActive())
        assertTrue(controller.updatePhase(epoch1, VoiceSessionPhase.SPEAKING))
        assertEquals(VoiceSessionPhase.SPEAKING, controller.phase)

        // Pressing Stop must immediately cancel capture + playback + inference + route + FGS
        assertTrue(controller.stopAll())
        assertEquals(VoiceSessionPhase.IDLE, controller.phase)
        assertFalse(controller.isAudioFocusActive())
        assertEquals(1, captureCancelled)
        assertEquals(1, playbackStopped)
        assertEquals(1, inferenceCancelled)
        assertEquals(1, routeClosed)
        assertEquals(1, serviceStopped)

        // Stale phase transition from pre-stop epoch is ignored
        assertFalse(controller.updatePhase(epoch1, VoiceSessionPhase.LISTENING))
        assertEquals(VoiceSessionPhase.IDLE, controller.phase)

        // Idempotent second stopAll() does not re-fire torn-down hooks
        assertFalse(controller.stopAll())
        assertEquals(1, captureCancelled)
    }

    @Test
    fun beginningNewSessionTeardownOldSessionAndIncrementsEpoch() {
        val controller = VoiceSessionLifecycleController()
        var tornDown = 0
        val e1 = controller.beginSession(
            onCancelCapture = { tornDown++ },
            onStopPlayback = {},
            onCancelInference = {},
            onCloseAudioRoute = {},
            onStopForegroundService = {},
        )
        val e2 = controller.beginSession(
            onCancelCapture = {},
            onStopPlayback = {},
            onCancelInference = {},
            onCloseAudioRoute = {},
            onStopForegroundService = {},
        )
        assertNotEquals(e1, e2)
        assertEquals(1, tornDown)
        assertEquals(VoiceSessionPhase.PREPARING, controller.phase)
    }

    @Test
    fun functionalVoiceCapabilityPolicyHidesUnsupportedPacksAndLowMemoryStubs() {
        val lowRam = FunctionalVoiceCapabilityPolicy.evaluateOptions(
            locale = Locale.US,
            lowMemoryDevice = true,
            kokoroAlreadyInstalled = false,
        )
        assertTrue(lowRam.downloadablePacks.isEmpty())
        assertFalse(lowRam.supportsKokoro)
        assertFalse(lowRam.supportedModes.contains(VoiceMode.QUALITY))

        val frenchNormal = FunctionalVoiceCapabilityPolicy.evaluateOptions(
            locale = Locale.FRANCE,
            lowMemoryDevice = false,
            kokoroAlreadyInstalled = false,
        )
        // ExtraVoicePacks only provides English neural packs; French hides English-only packs
        assertTrue(frenchNormal.downloadablePacks.isEmpty())
        assertEquals(VoiceMode.entries.toList(), frenchNormal.supportedModes)

        val englishNormal = FunctionalVoiceCapabilityPolicy.evaluateOptions(
            locale = Locale.US,
            lowMemoryDevice = false,
            kokoroAlreadyInstalled = false,
        )
        assertEquals(2, englishNormal.downloadablePacks.size)
        assertTrue(englishNormal.supportsKokoro)
    }

    @Test
    fun localeNormalizerMapsUnsupportedEnglishRegionalTagsAndFallbacksCleanly() {
        assertEquals("en-US", SpeechLocaleNormalizer.normalize("en-DE"))
        assertEquals("en-GB", SpeechLocaleNormalizer.normalize("en_GB"))
        assertEquals("fr-FR", SpeechLocaleNormalizer.normalize("fr"))
        assertEquals("ro-RO", SpeechLocaleNormalizer.normalize("ro"))
        assertEquals("en-US", SpeechLocaleNormalizer.normalize("und"))
    }
}
