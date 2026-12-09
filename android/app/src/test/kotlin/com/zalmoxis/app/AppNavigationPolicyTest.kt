package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppNavigationPolicyTest {
    @Test
    fun mapsPrimaryScreensToTheirOwnDestinations() {
        assertEquals("TODAY", AppNavigationPolicy.primarySelection("TODAY"))
        assertEquals("CHAT", AppNavigationPolicy.primarySelection("CHAT"))
        assertEquals("VOICE", AppNavigationPolicy.primarySelection("VOICE"))
        assertEquals("KNOWLEDGE", AppNavigationPolicy.primarySelection("KNOWLEDGE"))
        assertEquals("WORKSPACE", AppNavigationPolicy.primarySelection("WORKSPACE"))
    }

    @Test
    fun mapsSecondaryScreensToTheirParentDestination() {
        listOf("DOWNLOADS", "RESEARCH", "AGENT_BRIDGE").forEach { route ->
            assertEquals("WORKSPACE", AppNavigationPolicy.primarySelection(route))
        }
    }

    @Test
    fun settingsAndUnknownRoutesDoNotMisleadWithASelectedTab() {
        assertNull(AppNavigationPolicy.primarySelection("SETTINGS"))
        assertNull(AppNavigationPolicy.primarySelection("unknown"))
    }

    @Test
    fun backNavigationUsesSecondaryParentAndSettingsHistory() {
        assertEquals("WORKSPACE", AppNavigationPolicy.backDestination("DOWNLOADS", "CHAT"))
        assertEquals("WORKSPACE", AppNavigationPolicy.backDestination("RESEARCH", "CHAT"))
        assertEquals("CHAT", AppNavigationPolicy.backDestination("SETTINGS", "CHAT"))
        assertEquals("TODAY", AppNavigationPolicy.backDestination("SETTINGS", "SETTINGS"))
        assertEquals("CHAT", AppNavigationPolicy.backDestination("VOICE", "TODAY"))
    }

    @Test
    fun routeLookupIsCaseInsensitiveAndWhitespaceTolerant() {
        assertEquals("VOICE", AppNavigationPolicy.primarySelection(" voice "))
    }
}
