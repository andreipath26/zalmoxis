package com.zalmoxis.app.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Phase 2: Accessibility-based UI automation policy and service.
 *
 * Disabled by default in AndroidManifest.xml (android:enabled="false").
 * Password/credential nodes are strictly redacted and interactive UI actions
 * always require explicit user confirmation.
 */
object AccessibilityAutomationPolicy {
    fun redactNodeText(text: String?, isPassword: Boolean): String? {
        if (isPassword) return "[REDACTED_PASSWORD]"
        val trimmed = text?.trim().orEmpty()
        return trimmed.takeIf { it.isNotEmpty() }
    }

    fun requiresApprovalForUiAction(actionType: String): Boolean {
        return actionType.uppercase() in setOf("CLICK", "SET_TEXT", "SCROLL", "GLOBAL_ACTION")
    }
}

class ZalmoxisAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Passive observation only; interactive UI actions require explicit user approval.
    }

    override fun onInterrupt() {
        // No-op
    }

    fun captureVisibleTextSummary(maxNodes: Int = 40): List<String> {
        val root = rootInActiveWindow ?: return emptyList()
        val lines = mutableListOf<String>()
        collectText(root, lines, maxNodes)
        return lines
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: MutableList<String>, maxNodes: Int) {
        if (node == null || out.size >= maxNodes) return
        val label = AccessibilityAutomationPolicy.redactNodeText(
            node.text?.toString() ?: node.contentDescription?.toString(),
            node.isPassword,
        )
        if (label != null) {
            out.add(label)
        }
        for (i in 0 until node.childCount) {
            if (out.size >= maxNodes) break
            collectText(node.getChild(i), out, maxNodes)
        }
    }
}
