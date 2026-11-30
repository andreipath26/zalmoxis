package com.zalmoxis.app

import com.zalmoxis.app.security.BiometricAuthManager
import com.zalmoxis.app.service.ZalmoxisNotificationListenerService
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceAutomationTest {

    @Test
    fun testOtpAndSensitiveCodeDetection() {
        val otp1 = "Your verification code is 492198. Do not share this with anyone."
        assertTrue(ZalmoxisNotificationListenerService.containsOtpOrSensitiveCode(otp1))

        val otp2 = "Bank Security: One-Time passcode 882101 for transaction of $50."
        assertTrue(ZalmoxisNotificationListenerService.containsOtpOrSensitiveCode(otp2))

        val normal1 = "Meeting starts in 10 minutes in Room B."
        assertFalse(ZalmoxisNotificationListenerService.containsOtpOrSensitiveCode(normal1))

        val normal2 = "Your package has been delivered to your front door."
        assertFalse(ZalmoxisNotificationListenerService.containsOtpOrSensitiveCode(normal2))
    }

    @Test
    fun testBiometricGatePolicy() {
        // Consequential action -> requires biometric gate
        assertTrue(BiometricAuthManager.requiresBiometricGate(isConsequential = true))

        // High spending amount -> requires biometric gate
        assertTrue(BiometricAuthManager.requiresBiometricGate(isConsequential = false, requestedAmount = 150.0))

        // Low spending amount and non-consequential -> no biometric gate required
        assertFalse(BiometricAuthManager.requiresBiometricGate(isConsequential = false, requestedAmount = 15.0))
    }
}
