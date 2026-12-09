package com.zalmoxis.app

import com.zalmoxis.app.execution.DeterministicWorkflowRunner
import com.zalmoxis.app.execution.StepExecutionResult
import com.zalmoxis.app.execution.WorkflowCheckpointStore
import com.zalmoxis.app.execution.WorkflowDefinition
import com.zalmoxis.app.execution.WorkflowStep
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class Wave2MemoryIngestionAndWorkflowTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        LocalModelCatalog.clearVerificationCache()
        tempDir = Files.createTempDirectory("zalmoxis_w2_test").toFile()
    }

    @After
    fun tearDown() {
        LocalModelCatalog.clearVerificationCache()
        tempDir.deleteRecursively()
    }

    @Test
    fun localModelCatalogCachesVerifiedDigestAndInvalidatesOnFileMutation() {
        val modelFile = File(tempDir, "test-model.litertlm")
        val initialBytes = "valid-litert-model-payload-v1".toByteArray()
        modelFile.writeBytes(initialBytes)

        val expectedSha = MessageDigest.getInstance("SHA-256")
            .digest(initialBytes)
            .joinToString("") { "%02x".format(it) }

        val firstDigest = LocalModelCatalog.verifyFile(modelFile)
        assertEquals(expectedSha, firstDigest)
        assertEquals(1, LocalModelCatalog.verificationCacheSize())

        // Cached hit on second verification without file mutation
        val cachedDigest = LocalModelCatalog.verifyFile(modelFile)
        assertEquals(expectedSha, cachedDigest)

        // Mutating the file invalidates cache even when keeping original provenance receipt
        val tamperedBytes = "corrupted-payload-changed-bytes!!".toByteArray()
        modelFile.writeBytes(tamperedBytes)
        modelFile.setLastModified(System.currentTimeMillis() + 5_000L)

        var rejected = false
        try {
            LocalModelCatalog.verifyFile(modelFile)
        } catch (_: IllegalArgumentException) {
            rejected = true
        } catch (_: IllegalStateException) {
            rejected = true
        }
        assertTrue("Modified model file must invalidate cache and fail provenance check", rejected)
    }

    @Test
    fun modelProvisioningRecommendedEntrySelectsAppropriateModelOrNull() {
        val highEnd = DeviceSnapshot(
            totalRamGb = 12.0,
            availableRamMb = 6000L,
            lowMemory = false,
            batteryPercent = 90,
            isCharging = true,
            powerSaveMode = false,
            thermalTier = ThermalTier.NOMINAL,
        )
        val recHigh = ModelProvisioningManager.recommendedEntryFor(highEnd)
        assertEquals("gemma-4-e2b-it", recHigh?.id)

        val midRange = highEnd.copy(totalRamGb = 6.0, availableRamMb = 3000L)
        val recMid = ModelProvisioningManager.recommendedEntryFor(midRange)
        assertEquals("qwen2.5-1.5b-instruct", recMid?.id)

        val underMinimum = highEnd.copy(totalRamGb = 4.0, availableRamMb = 1800L)
        assertNull(ModelProvisioningManager.recommendedEntryFor(underMinimum))

        val tooWeak = highEnd.copy(totalRamGb = 1.0, availableRamMb = 250L)
        assertNull(ModelProvisioningManager.recommendedEntryFor(tooWeak))
    }

    @Test
    fun structuredKnowledgeIngestionExtractsOfficeFeedsCalendarsArchivesAndBlocksZipSlip() {
        // 1. iCalendar (.ics)
        val ics = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            SUMMARY:Quarter Planning Sync
            DTSTART:20261215T100000Z
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val parsedIcs = LocalKnowledgeVault.extractStructuredText("calendar.ics", ics.toByteArray())
        assertNotNull(parsedIcs)
        assertTrue(parsedIcs!!.contains("Quarter Planning Sync"))

        // 2. vCard (.vcf)
        val vcf = "BEGIN:VCARD\nFN:Alex Ionescu\nEMAIL:alex@example.org\nORG:Zalmoxis Labs\nEND:VCARD"
        val parsedVcf = LocalKnowledgeVault.extractStructuredText("contacts.vcf", vcf.toByteArray())
        assertTrue(parsedVcf!!.contains("Alex Ionescu"))

        // 3. EML & OPML
        val eml = "From: team@zalmoxis.local\nSubject: Release Audit\nDate: Mon, 9 Dec 2026\n\nAll checks complete."
        assertTrue(LocalKnowledgeVault.extractStructuredText("mail.eml", eml.toByteArray())!!.contains("Release Audit"))
        val opml = """<opml><body><outline text="Local AI Feed" xmlUrl="https://example.org/rss.xml"/></body></opml>"""
        assertTrue(LocalKnowledgeVault.extractStructuredText("subs.opml", opml.toByteArray())!!.contains("Local AI Feed"))

        // 4. Safe ZIP extraction
        val safeZipBaos = ByteArrayOutputStream()
        ZipOutputStream(safeZipBaos).use { zos ->
            zos.putNextEntry(ZipEntry("notes/summary.md"))
            zos.write("Local offline archive note".toByteArray())
            zos.closeEntry()
        }
        val zipExtracted = LocalKnowledgeVault.extractStructuredText("bundle.zip", safeZipBaos.toByteArray())
        assertTrue(zipExtracted!!.contains("Local offline archive note"))

        // 5. Zip-Slip traversal blocked
        val evilZipBaos = ByteArrayOutputStream()
        ZipOutputStream(evilZipBaos).use { zos ->
            zos.putNextEntry(ZipEntry("../../etc/passwd"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }
        var zipSlipBlocked = false
        try {
            LocalKnowledgeVault.extractStructuredText("evil.zip", evilZipBaos.toByteArray())
        } catch (_: IllegalArgumentException) {
            zipSlipBlocked = true
        }
        assertTrue("Zip-slip archive path must be rejected", zipSlipBlocked)

        // 6. Encrypted PDF rejected
        val fakeEncryptedPdf = "%PDF-1.7\n1 0 obj << /Encrypt 2 0 R >> endobj".toByteArray()
        var encryptedPdfBlocked = false
        try {
            LocalKnowledgeVault.extractStructuredText("secret.pdf", fakeEncryptedPdf)
        } catch (_: IllegalArgumentException) {
            encryptedPdfBlocked = true
        }
        assertTrue("Encrypted PDF must be rejected", encryptedPdfBlocked)
    }

    @Test
    fun commitmentsSupportWaitingBlockedReopenRecurrenceAndRankingWithMetadata() {
        assertTrue(CommitmentEngine.validateTransition(CommitmentStatus.ACTIVE, CommitmentStatus.WAITING))
        assertTrue(CommitmentEngine.validateTransition(CommitmentStatus.WAITING, CommitmentStatus.BLOCKED))
        assertTrue(CommitmentEngine.validateTransition(CommitmentStatus.BLOCKED, CommitmentStatus.COMPLETED))
        assertTrue(CommitmentEngine.validateTransition(CommitmentStatus.COMPLETED, CommitmentStatus.ACTIVE))

        val baseMillis = 1796800000000L
        val daily = CommitmentEngine.nextRecurrenceMillis(baseMillis, "DAILY", timeZone = TimeZone.getTimeZone("UTC"))
        val weekly = CommitmentEngine.nextRecurrenceMillis(baseMillis, "WEEKLY", timeZone = TimeZone.getTimeZone("UTC"))
        val monthly = CommitmentEngine.nextRecurrenceMillis(baseMillis, "MONTHLY", timeZone = TimeZone.getTimeZone("UTC"))
        assertEquals(baseMillis + 86_400_000L, daily)
        assertEquals(baseMillis + 7L * 86_400_000L, weekly)
        assertNotNull(monthly)
        assertTrue(monthly!! > weekly!!)

        val record = CommitmentRecord(
            id = "rec-1",
            scopeUser = "personal_user",
            scopeClient = "personal_client",
            title = "Submit quarterly filings",
            notes = null,
            status = CommitmentStatus.WAITING,
            priority = CommitmentPriority.HIGH,
            dueAtMillis = baseMillis,
            dueLabel = "Today",
            snoozedUntilMillis = null,
            sourceType = CommitmentSourceType.MANUAL_TODAY,
            sourceRef = "Today",
            sourceExcerpt = "Submit quarterly filings",
            provenanceSha256 = "0".repeat(64),
            uncertaintyNote = null,
            conflictWithId = null,
            userConfirmed = true,
            createdAt = baseMillis,
            updatedAt = baseMillis,
            completedAt = null,
            revision = 1,
            counterparty = "Accounting Desk",
            responsiblePerson = "Alex",
            recurrenceRule = "WEEKLY",
        )
        val ranked = CommitmentEngine.rankForToday(listOf(record), nowMillis = baseMillis, timeZone = TimeZone.getTimeZone("UTC"))
        assertEquals(1, ranked.size)
        assertEquals("Accounting Desk", ranked.first().record.counterparty)
        assertEquals("WEEKLY", ranked.first().record.recurrenceRule)
    }

    @Test
    fun workflowRunnerResumesFromCheckpointAndDeduplicatesIdempotencyKeys() {
        val store = WorkflowCheckpointStore(File(tempDir, "wf-checkpoints"))
        val runner = DeterministicWorkflowRunner()
        val workflow = WorkflowDefinition(
            id = "wf-sync-1",
            name = "Multi-step ingest",
            description = "Test process-death resume and idempotency",
            version = 1,
            steps = listOf(
                WorkflowStep("s1", "STORE_MEMORY", mapOf("k" to "v1"), idempotencyKey = "idem-a"),
                WorkflowStep("s2", "NOTIFY", mapOf("k" to "v2"), idempotencyKey = "idem-a"), // duplicate key
                WorkflowStep("s3", "EXTRACT_DOCUMENT", mapOf("k" to "v3"), idempotencyKey = "idem-b"),
            ),
        )

        var executionsRun1 = 0
        val firstRun = runner.execute(workflow, checkpointStore = store) { step ->
            executionsRun1++
            if (step.stepId == "s3") StepExecutionResult.Failure("s3", "Simulated crash")
            else StepExecutionResult.Success(step.stepId, "out-${step.stepId}")
        }
        assertEquals("FAILED", firstRun.status)
        // s1 executed, s2 skipped via idempotencyKey, s3 attempted & failed => 2 invocations
        assertEquals(2, executionsRun1)

        var executionsRun2 = 0
        val resumed = runner.execute(workflow, checkpointStore = store) { step ->
            executionsRun2++
            StepExecutionResult.Success(step.stepId, "recovered-${step.stepId}")
        }
        assertEquals("COMPLETED", resumed.status)
        // s1 and s2 come directly from checkpoint without re-running side effects; only s3 executes
        assertEquals(1, executionsRun2)
        assertFalse(resumed.auditHash.isBlank())
    }
}
