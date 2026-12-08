package com.zalmoxis.app

import com.zalmoxis.app.service.AccessibilityAutomationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityPolicyTest {

    @Test
    fun `password nodes are always redacted and interactive ui actions require approval`() {
        assertEquals("[REDACTED_PASSWORD]", AccessibilityAutomationPolicy.redactNodeText("my-secret-123", isPassword = true))
        assertEquals("Submit Order", AccessibilityAutomationPolicy.redactNodeText("  Submit Order  ", isPassword = false))
        assertNull(AccessibilityAutomationPolicy.redactNodeText("   ", isPassword = false))

        assertTrue(AccessibilityAutomationPolicy.requiresApprovalForUiAction("CLICK"))
        assertTrue(AccessibilityAutomationPolicy.requiresApprovalForUiAction("SET_TEXT"))
        assertFalse(AccessibilityAutomationPolicy.requiresApprovalForUiAction("READ_SUMMARY"))
    }
}
