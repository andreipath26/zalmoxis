package com.zalmoxis.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceDevicePolicyTest {
    @Test
    fun requiresHeadroomBeforeLoadingLargeVoiceModel() {
        val required = 768L * 1024 * 1024

        assertFalse(VoiceDevicePolicy.hasLargeVoiceModelHeadroom(required - 1, false))
        assertTrue(VoiceDevicePolicy.hasLargeVoiceModelHeadroom(required, false))
        assertFalse(VoiceDevicePolicy.hasLargeVoiceModelHeadroom(required * 2, true))
    }
}
