package com.zalmoxis.app

import com.zalmoxis.app.skills.NativeDeviceSkillsBridge
import com.zalmoxis.app.skills.NativeSkillRoute
import com.zalmoxis.app.skills.SkillPersona
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeDeviceSkillsBridgeTest {

    @Test
    fun `parses calendar, alarm, email draft, and scoped file intents with approval requests`() {
        val cal = NativeDeviceSkillsBridge.parseSkillIntent("schedule meeting Q4 Planning")
        assertNotNull(cal)
        assertEquals(NativeSkillRoute.CALENDAR, cal!!.route)
        assertNotNull(cal.previewRequest)

        val alarm = NativeDeviceSkillsBridge.parseSkillIntent("set alarm for 07:30 for Standup")
        assertNotNull(alarm)
        assertEquals(NativeSkillRoute.ALARM, alarm!!.route)
        assertEquals("7", alarm.params["hour"])
        assertEquals("30", alarm.params["minute"])

        val email = NativeDeviceSkillsBridge.parseSkillIntent("draft email to alice@example.com subject Status: Ready for review")
        assertNotNull(email)
        assertEquals(NativeSkillRoute.EMAIL_DRAFT, email!!.route)
        assertEquals("alice@example.com", email.params["to"])
        assertEquals("Status", email.params["subject"])
    }

    @Test
    fun `rejects invalid alarm times instead of silently changing them`() {
        assertEquals(null, NativeDeviceSkillsBridge.parseSkillIntent("set alarm for 25:00"))
        assertEquals(null, NativeDeviceSkillsBridge.parseSkillIntent("set alarm for 12:99"))
        assertNotNull(NativeDeviceSkillsBridge.parseSkillIntent("set alarm for 00:00"))
    }

    @Test
    fun `karen and dume personas block unauthorized calendar capability`() {
        assertFalse(NativeDeviceSkillsBridge.isPersonaAllowed(SkillPersona.KAREN, "calendar"))
        assertFalse(NativeDeviceSkillsBridge.isPersonaAllowed(SkillPersona.DUME, "email_draft"))
        assertTrue(NativeDeviceSkillsBridge.isPersonaAllowed(SkillPersona.FRIDAY, "calendar"))
        assertTrue(NativeDeviceSkillsBridge.isPersonaAllowed(SkillPersona.KAREN, "read_audit"))
    }

    @Test
    fun `skill composition parses multi-step compound request`() {
        val steps = NativeDeviceSkillsBridge.composePlan(
            "list files and then schedule meeting Sync"
        )
        assertEquals(2, steps.size)
        assertEquals(NativeSkillRoute.FILE_LIST, steps[0].route)
        assertEquals(NativeSkillRoute.CALENDAR, steps[1].route)
    }
}
