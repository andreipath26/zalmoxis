package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Test

class OnDeviceSpeechLocaleTest {

    @Test
    fun normalizesUnsupportedRegionalEnglishTagsToEnUs() {
        assertEquals("en-US", SpeechLocaleNormalizer.normalize("en-DE"))
        assertEquals("en-US", SpeechLocaleNormalizer.normalize("en-RO"))
        assertEquals("en-US", SpeechLocaleNormalizer.normalize("en"))
        assertEquals("en-GB", SpeechLocaleNormalizer.normalize("en-GB"))
        assertEquals("de-DE", SpeechLocaleNormalizer.normalize("de"))
    }
}
