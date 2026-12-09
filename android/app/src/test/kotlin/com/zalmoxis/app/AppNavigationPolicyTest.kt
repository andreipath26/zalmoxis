package com.zalmoxis.app

import org.junit.Assert.assertEquals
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
        assertEquals(null, AppNavigationPolicy.primarySelection("SETTINGS"))
        assertEquals(null, AppNavigationPolicy.primarySelection("unknown"))
    }

    @Test
    fun routeLookupIsCaseInsensitiveAndWhitespaceTolerant() {
        assertEquals("VOICE", AppNavigationPolicy.primarySelection(" voice "))
    }
}
