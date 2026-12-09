package com.zalmoxis.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class CommitmentEngineTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    /** Fixed anchor: Tuesday, 2026-12-08 10:00:00 UTC */
    private val fixedNowMillis: Long = Calendar.getInstance(utc).apply {
        set(2026, Calendar.DECEMBER, 8, 10, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun parseFromChatCapturesExplicitCommitmentsWithDates() {
        val tomorrow = CommitmentEngine.parseFromChat("Remind me to call Alex tomorrow", fixedNowMillis, utc)
        assertNotNull(tomorrow)
        assertEquals("Call Alex", tomorrow!!.title)
        assertTrue(tomorrow.explicitCapture)
        assertEquals("Tomorrow (2026-12-09)", tomorrow.dueLabel)
        assertNotNull(tomorrow.dueAtMillis)
        assertEquals(CommitmentSourceType.EXPLICIT_CHAT, tomorrow.sourceType)

        val friday = CommitmentEngine.parseFromChat("I need to send the Q4 proposal by Friday", fixedNowMillis, utc)
        assertNotNull(friday)
        assertEquals("Send the Q4 proposal", friday!!.title)
        assertEquals("Friday (2026-12-11)", friday.dueLabel)

        val iso = CommitmentEngine.parseFromChat("Todo: submit tax filing by 2026-12-20", fixedNowMillis, utc)
        assertNotNull(iso)
        assertEquals("Submit tax filing", iso!!.title)
        assertEquals("2026-12-20", iso.dueLabel)
        assertEquals(CommitmentPriority.HIGH, iso.priority)

        val inDays = CommitmentEngine.parseFromChat("Follow up with vendor in 3 days", fixedNowMillis, utc)
        assertNotNull(inDays)
        assertTrue(inDays!!.title.startsWith("Follow up with vendor"))
        assertEquals("2026-12-11", inDays.dueLabel)
    }

    @Test
    fun parseFromChatDoesNotHijackMathConversionsOrGeneralChat() {
        assertNull(CommitmentEngine.parseFromChat("25 + 17", fixedNowMillis, utc))
        assertNull(CommitmentEngine.parseFromChat("5 km to miles", fixedNowMillis, utc))
        assertNull(CommitmentEngine.parseFromChat("What do I need to know about SQLite?", fixedNowMillis, utc))
        assertNull(CommitmentEngine.parseFromChat("Write a short poem about mountains", fixedNowMillis, utc))
        assertNull(CommitmentEngine.parseFromChat("hi", fixedNowMillis, utc))
    }

    @Test
    fun parseFromChatFlagsAmbiguousTimingConservatively() {
        val vague = CommitmentEngine.parseFromChat("Remind me to review insurance policy soon", fixedNowMillis, utc)
        assertNotNull(vague)
        assertNull(vague!!.dueAtMillis)
        assertNotNull(vague.uncertaintyNote)
        assertTrue(vague.uncertaintyNote!!.contains("vague", ignoreCase = true))
    }

    @Test
    fun extractFromDocumentProducesUnconfirmedProvenanceBackedProposals() {
        val invoiceText = """
            TAX INVOICE #INV-2026-88
            Vendor: Alpine Cloud Systems
            Total Due: $1,250.00
            Client must pay the balance due by 2026-12-15 to avoid late fees.
        """.trimIndent()
        val ingestion = DocumentIngestionPolicy.parsePlainTextOrMarkdown(invoiceText, "alpine-invoice.txt")
        val proposals = CommitmentEngine.extractFromDocument(ingestion, sourceRef = "alpine-invoice.txt", nowMillis = fixedNowMillis, timeZone = utc)

        assertTrue("Expected at least one extracted obligation", proposals.isNotEmpty())
        val first = proposals.first()
        assertFalse("Document extractions must never self-confirm", first.explicitCapture)
        assertEquals(CommitmentSourceType.KNOWLEDGE_IMPORT, first.sourceType)
        assertEquals("alpine-invoice.txt", first.sourceRef)
        assertEquals("2026-12-15", first.dueLabel)
        assertEquals(CommitmentPriority.HIGH, first.priority)
        assertNotNull(first.sourceExcerpt)
        assertNotNull(first.uncertaintyNote)
    }

    @Test
    fun extractFromSharedTextAlwaysRequiresUserConfirmation() {
        val shared = "Hey, please send the signed NDA by 2026-12-14 before noon."
        val proposals = CommitmentEngine.extractFromSharedText(shared, fixedNowMillis, utc)
        assertTrue(proposals.isNotEmpty())
        proposals.forEach { proposal ->
            assertFalse(proposal.explicitCapture)
            assertEquals(CommitmentSourceType.ANDROID_SHARE_IN, proposal.sourceType)
            assertEquals("Android share sheet", proposal.sourceRef)
            assertNotNull(proposal.uncertaintyNote)
        }
    }

    @Test
    fun detectDuplicateOrConflictFlagsDateConflictsAndDuplicatesWithoutSilentOverwrite() {
        val existing = listOf(
            sampleRecord(
                id = "c-existing",
                title = "Pay Alpine Cloud invoice",
                dueLabel = "2026-12-15",
                status = CommitmentStatus.ACTIVE,
            )
        )

        val conflictingDate = CommitmentCaptureProposal(
            title = "Pay Alpine Cloud invoice",
            dueLabel = "2026-12-20",
            sourceType = CommitmentSourceType.KNOWLEDGE_IMPORT,
        )
        val conflict = CommitmentEngine.detectDuplicateOrConflict(conflictingDate, existing)
        assertNotNull(conflict)
        assertEquals("c-existing", conflict!!.existingId)
        assertFalse(conflict.isDuplicate)
        assertTrue(conflict.reason.contains("Conflicts"))

        val duplicate = CommitmentCaptureProposal(
            title = "Pay Alpine Cloud invoice",
            dueLabel = "2026-12-15",
            sourceType = CommitmentSourceType.EXPLICIT_CHAT,
        )
        val dupMatch = CommitmentEngine.detectDuplicateOrConflict(duplicate, existing)
        assertNotNull(dupMatch)
        assertTrue(dupMatch!!.isDuplicate)

        val unrelated = CommitmentCaptureProposal(
            title = "Book dentist appointment",
            dueLabel = "2026-12-15",
            sourceType = CommitmentSourceType.EXPLICIT_CHAT,
        )
        assertNull(CommitmentEngine.detectDuplicateOrConflict(unrelated, existing))
    }

    @Test
    fun rankForTodayPrioritizesOverdueAndDueTodayAndRespectsSnooze() {
        val dayMs = 24L * 60L * 60L * 1000L
        val overdue = sampleRecord("c-overdue", "Pay overdue rent", dueAtMillis = fixedNowMillis - 2 * dayMs, dueLabel = "2026-12-06")
        val dueToday = sampleRecord("c-today", "Send client update", dueAtMillis = fixedNowMillis + 3600_000L, dueLabel = "2026-12-08")
        val proposed = sampleRecord("c-proposed", "Review vendor contract", status = CommitmentStatus.PROPOSED, userConfirmed = false)
        val snoozedFuture = sampleRecord("c-snoozed-future", "Clean downloads", status = CommitmentStatus.SNOOZED, snoozedUntilMillis = fixedNowMillis + dayMs)
        val snoozedExpired = sampleRecord("c-snoozed-wake", "Call bank", status = CommitmentStatus.SNOOZED, snoozedUntilMillis = fixedNowMillis - 1000L)
        val done = sampleRecord("c-done", "Finished task", status = CommitmentStatus.COMPLETED)

        val ranked = CommitmentEngine.rankForToday(
            listOf(done, snoozedFuture, proposed, dueToday, overdue, snoozedExpired),
            nowMillis = fixedNowMillis,
            timeZone = utc,
        )

        val ids = ranked.map { it.record.id }
        assertFalse("Completed tasks must be excluded", "c-done" in ids)
        assertFalse("Future snoozed tasks must be hidden", "c-snoozed-future" in ids)
        assertTrue("Expired snoozed tasks must wake up", "c-snoozed-wake" in ids)
        assertEquals("c-overdue", ids[0])
        assertEquals("c-today", ids[1])
        assertTrue(ranked[0].isOverdue)
        assertTrue(ranked[0].whySurfaced.contains("Overdue"))
        assertTrue(ranked[1].isDueToday)
    }

    @Test
    fun validateLifecycleTransitionsEnforcesCanonicalRules() {
        assertTrue(CommitmentEngine.validateTransition(CommitmentStatus.PROPOSED, CommitmentStatus.ACTIVE))
        assertTrue(CommitmentEngine.validateTransition(CommitmentStatus.PROPOSED, CommitmentStatus.CANCELLED))
        assertTrue(CommitmentEngine.validateTransition(CommitmentStatus.ACTIVE, CommitmentStatus.SNOOZED))
        assertTrue(CommitmentEngine.validateTransition(CommitmentStatus.ACTIVE, CommitmentStatus.COMPLETED))
        assertTrue(CommitmentEngine.validateTransition(CommitmentStatus.COMPLETED, CommitmentStatus.ACTIVE))
        assertFalse(CommitmentEngine.validateTransition(CommitmentStatus.ACTIVE, CommitmentStatus.PROPOSED))
        assertFalse(CommitmentEngine.validateTransition(CommitmentStatus.COMPLETED, CommitmentStatus.SNOOZED))
    }

    @Test
    fun kilnLlamaCppRuntimeFailsClosedInsteadOfEmittingFakeOutput() {
        val runtime = KilnLlamaCppRuntime()
        var emitted = 0
        try {
            val streamError = assertThrows(IllegalStateException::class.java) {
                runBlocking { runtime.stream("hello").collect { emitted++ } }
            }
            assertTrue(streamError.message.orEmpty().contains("Load a GGUF model first"))
            assertEquals(0, emitted)
            val benchmarkError = assertThrows(IllegalStateException::class.java) {
                runBlocking { runtime.runWarmBenchmark("hello", 3) }
            }
            assertTrue(benchmarkError.message.orEmpty().contains("Load a GGUF model first"))
            runtime.close()
            assertThrows(IllegalStateException::class.java) {
                runBlocking { runtime.stream("hello").collect { emitted++ } }
            }
            assertEquals(0, emitted)
        } finally {
            runtime.close()
        }
    }

    private fun sampleRecord(
        id: String,
        title: String,
        status: CommitmentStatus = CommitmentStatus.ACTIVE,
        priority: CommitmentPriority = CommitmentPriority.NORMAL,
        dueAtMillis: Long? = null,
        dueLabel: String? = null,
        snoozedUntilMillis: Long? = null,
        userConfirmed: Boolean = true,
    ) = CommitmentRecord(
        id = id,
        scopeUser = MemoryScopePolicy.PERSONAL_USER,
        scopeClient = MemoryScopePolicy.PERSONAL_CLIENT,
        title = title,
        notes = null,
        status = status,
        priority = priority,
        dueAtMillis = dueAtMillis,
        dueLabel = dueLabel,
        snoozedUntilMillis = snoozedUntilMillis,
        sourceType = CommitmentSourceType.EXPLICIT_CHAT,
        sourceRef = "chat",
        sourceExcerpt = title,
        provenanceSha256 = MemoryScopePolicy.sha256(title),
        uncertaintyNote = null,
        conflictWithId = null,
        userConfirmed = userConfirmed,
        createdAt = fixedNowMillis,
        updatedAt = fixedNowMillis,
        completedAt = null,
        revision = 1,
    )
}
