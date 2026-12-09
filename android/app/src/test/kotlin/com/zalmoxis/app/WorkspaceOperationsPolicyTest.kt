package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceOperationsPolicyTest {
    @Test
    fun projectNeedsNameAndEnforcesFieldBounds() {
        assertFalse(isValidWorkspaceProject("  ", "", ""))
        assertTrue(isValidWorkspaceProject("Project A", "Short description", "Use the local project context."))
        assertFalse(isValidWorkspaceProject("x".repeat(101), "", ""))
        assertFalse(isValidWorkspaceProject("Project A", "x".repeat(1001), ""))
        assertFalse(isValidWorkspaceProject("Project A", "", "x".repeat(2001)))
    }

    @Test
    fun reminderDelayAcceptsOnlyWholeMinutesWithinOneYear() {
        assertEquals(60_000L, reminderDelayMillis("1"))
        assertEquals(525_600L * 60_000L, reminderDelayMillis("525600"))
        assertNull(reminderDelayMillis("0"))
        assertNull(reminderDelayMillis("-1"))
        assertNull(reminderDelayMillis("1.5"))
        assertNull(reminderDelayMillis("525601"))
        assertNull(reminderDelayMillis(""))
    }

    @Test
    fun reminderRequiresFutureTimeAndNonemptyFields() {
        val now = 10_000L
        assertTrue(isValidReminder("Call back", "Ask about the delivery", 10_001L, now))
        assertFalse(isValidReminder("Call back", "Ask about the delivery", now, now))
        assertFalse(isValidReminder("", "Message", now + 60_000L, now))
        assertFalse(isValidReminder("Title", "  ", now + 60_000L, now))
        assertFalse(isValidReminder("x".repeat(101), "Message", now + 60_000L, now))
    }
}
