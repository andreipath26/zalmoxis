package com.zalmoxis.app

/** Maps internal screens to one of the five user-facing primary destinations. */
internal object AppNavigationPolicy {
    fun primarySelection(route: String): String? =
        when (route.trim().uppercase()) {
            "TODAY" -> "TODAY"
            "CHAT" -> "CHAT"
            "VOICE" -> "VOICE"
            "KNOWLEDGE" -> "KNOWLEDGE"
            "WORKSPACE", "DOWNLOADS", "RESEARCH", "AGENT_BRIDGE" -> "WORKSPACE"
            // Settings is globally available from the header and has no bottom-tab highlight.
            "SETTINGS" -> null
            else -> null
        }
}
