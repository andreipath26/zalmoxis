package com.zalmoxis.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResearchWorkspacePolicyTest {
    @Test
    fun publicSearchRequiresPermissionAndAnIdleValidQuery() {
        assertTrue(canStartPublicResearch(true, "local-first assistants", loading = false, saving = false))
        assertFalse(canStartPublicResearch(false, "local-first assistants", loading = false, saving = false))
        assertFalse(canStartPublicResearch(true, "  ", loading = false, saving = false))
        assertFalse(canStartPublicResearch(true, "AI", loading = false, saving = false))
        assertFalse(canStartPublicResearch(true, "local-first assistants", loading = true, saving = false))
        assertFalse(canStartPublicResearch(true, "local-first assistants", loading = false, saving = true))
    }
}
