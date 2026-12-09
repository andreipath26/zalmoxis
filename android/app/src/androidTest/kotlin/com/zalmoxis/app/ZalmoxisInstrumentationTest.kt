package com.zalmoxis.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ZalmoxisInstrumentationTest {

    @Test
    fun appContextMemoryCommitmentsAndMcpCredentialLifecycle() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.zalmoxis.app", context.packageName)

        val core = LocalMemoryCore(context)
        try {
            val saved = core.saveNode(
                layer = MemoryLayer.SEMANTIC_FACT,
                userId = "personal_user",
                clientId = "personal_client",
                content = "Instrumentation verified SQLite FTS5 persistence",
                sourceType = "explicit_user",
                sourceUri = "instrumentation_test",
            )
            val hits = core.searchFts(
                userId = "personal_user",
                clientId = "personal_client",
                query = "Instrumentation",
                limit = 10,
            )
            assertTrue(hits.any { it.id == saved.id })

            val cert = core.hardDeleteNodeWithCertificate(saved.id, "personal_user", "personal_client")
            assertNotNull(cert)
            val hitsAfter = core.searchFts(
                userId = "personal_user",
                clientId = "personal_client",
                query = "Instrumentation",
                limit = 10,
            )
            assertFalse(hitsAfter.any { it.id == saved.id })

            val parsed = CommitmentEngine.parseFromChat("Remind me to verify instrumentation backup tomorrow")!!
            val proposal = parsed.copy(recurrenceRule = "WEEKLY")
            val record = core.saveCommitment("personal_user", "personal_client", proposal)
            assertEquals("WEEKLY", record.recurrenceRule)

            val next = core.completeAndScheduleRecurrence("personal_user", "personal_client", record)
            assertNotNull(next)
            assertTrue(next!!.id != record.id)

            val cred = LocalMcpState.credential(context)
            assertTrue(Regex("^[a-f0-9]{64}$").matches(cred))
        } finally {
            core.close()
        }
    }
}
