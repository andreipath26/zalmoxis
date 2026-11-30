package com.zalmoxis.app.security

import android.content.Context
import android.os.Build

/**
 * Phase 2.5: Biometric Authorization Manager
 * Provides machine-enforced biometric gates for DELEGATE actions and high-impact operations.
 */
object BiometricAuthManager {

    data class AuthResult(
        val success: Boolean,
        val errorCode: Int? = null,
        val errorMessage: String? = null,
    )

    fun isDeviceSecure(context: Context): Boolean {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        return keyguard?.isDeviceSecure ?: false
    }

    /**
     * Checks if biometric / secure screen lock credentials are required for the given action tier.
     */
    fun requiresBiometricGate(isConsequential: Boolean, requestedAmount: Double? = null): Boolean {
        if (isConsequential) return true
        if (requestedAmount != null && requestedAmount > 50.0) return true
        return false
    }
}
