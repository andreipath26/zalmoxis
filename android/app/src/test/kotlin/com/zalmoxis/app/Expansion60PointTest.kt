package com.zalmoxis.app

import com.zalmoxis.app.expansion.*
import com.zalmoxis.app.knowledge.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Expansion60PointTest {

    @Test
    fun section1_deepIngestionFormats() {
        val bibs = AcademicFormatParser.parseBibTex("@article{zalmoxis2026,\n  title={Local AI},\n  author={Doe},\n  year={2026}\n}")
        assertEquals("Local AI", bibs.first().title)
        assertEquals("Hello", AcademicFormatParser.stripLatexCommands("\\textbf{Hello}"))

        val txns = FinancialStatementImporter.parseQif("D12/08/2026\nT-15.00\nMCoffee\n^")
        assertEquals("-15.00", txns.first().amount)

        val fhir = HealthFhirImporter.parseObservationJson("""{"resourceType":"Observation","code":{"text":"Vitamin D"},"valueQuantity":{"value":45,"unit":"ng/mL"}}""")
        assertEquals("45 ng/mL", fhir?.valueText)

        assertTrue(ScreenshotAutoWatcher.isScreenshotFile("Screenshot_20261208.png"))
        assertEquals("9780134685991", IsbnBarcodeParser.normalizeIsbn("978-0-13-468599-1"))
        assertEquals("abc123", GitHistoryMiner.parseOnelineOrLog("abc123|Alice|Fix bug").first().hash)
        assertEquals("ZAL-1", WorkIssueExportImporter.parseIssueList("""[{"key":"ZAL-1","title":"Ship","status":"done"}]""").first().key)
        assertEquals(2, BrowserHistoryGrouper.groupUrlsByHost(listOf("https://a.com/1", "https://b.com/2")).size)
        assertEquals(listOf("Note"), InkSvgTextExtractor.extractTextElements("<svg><text>Note</text></svg>"))
        assertEquals("Intro", PodcastChapterParser.parseChapters("00:00 Intro").first().title)
        assertEquals("auto_renewal", LegalClauseDetector.detectClauses("This contract will auto-renew annually.").first().clauseType)
    }

    @Test
    fun section2_graphReasoningUpgrades() {
        assertTrue(SafeReadOnlySqlGuard.isSafeSelectOnly("SELECT title FROM memory_facts LIMIT 5"))
        assertFalse(SafeReadOnlySqlGuard.isSafeSelectOnly("DROP TABLE memory_facts"))

        assertEquals("Alice", EntityCentralityScorer.rankEntities(listOf("Alice" to "Acme", "Alice" to "Project")).first().first)
        assertEquals(listOf("New"), TemporalGraphDiffEngine.diff(setOf("Old"), setOf("Old", "New")).addedFacts)
        assertEquals("Artificial Intelligence", WorkspaceAcronymBuilder.extractGlossary("AI (Artificial Intelligence)")["AI"])
        assertEquals("ro", CrossLingualQueryHelper.detectScriptHint("Bună ziua"))
        assertTrue(TemporalDecayScorer.weight(1.0, 30.0, 30.0) < 0.55)
        assertNotNull(ActiveLearningClarifier.needsClarification(0.4, "Which Friday?"))
        assertTrue(CitationConfidenceHeatmap.scoreSentences("Zalmoxis runs locally.", "Zalmoxis runs locally on Android.").first().grounded)
        assertEquals(listOf("Alice", "Meet1", "Dec1"), GraphPathExplainer.findTwoHopPath("Alice", "Dec1", listOf("Alice" to "Meet1", "Meet1" to "Dec1")))
        assertEquals(1, BookmarkDeduplicator.deduplicateUrls(listOf("https://a.com/", "https://a.com")).size)
        assertEquals(1, SyntheticQuizGenerator.fromFacts(listOf("SQLite" to "Local DB")).size)
    }

    @Test
    fun section3_lifeOsProactiveFeatures() {
        assertEquals("ABC123", TravelItineraryParser.parse("Flight Confirmation: ABC123").first().referenceCode)
        assertEquals(1, SubscriptionRenewalRadar.dueSoon(listOf(SubscriptionRenewal("DNS", "$12", 5))).size)
        assertEquals(1, RelationshipCrmNudger.needsCheckIn(listOf(ContactTouchpoint("Bob", 75))).size)
        assertEquals(510, CommuteBufferPlanner.withTransitBuffer(540, 600, 30).startMinute)
        assertEquals(listOf("Deep code"), EnergyAwareScheduler.matchTasksForEnergy(listOf("Deep code" to EnergyLevel.HIGH_FOCUS), EnergyLevel.HIGH_FOCUS))
        assertEquals(50, OkrProgress("Launch", 1, 2).percentComplete)
        assertTrue(HandoffPacketBuilder.buildMarkdown("Alex", listOf("Buy milk")).contains("- [ ] Buy milk"))
        assertEquals(1, SpecialDateTracker.upcoming(listOf(SpecialDateEntry("Mom", 3))).size)
        assertEquals(2025, TaxDocumentTagger.classifyTaxYear("W-2 Tax Year 2025"))
        assertEquals(1, HabitStreakState("Read", 1, false).recordToday(false).streakDays) // grace day
    }

    @Test
    fun section4_voiceVisionInteraction() {
        assertTrue(CarModeBriefFormatter.formatSpokenBrief(listOf("Call Bob")).contains("1: Call Bob"))
        assertTrue(FloatingBubblePolicy.canShowOverlay(true, true))
        assertTrue(PostCallPromptPolicy.buildPrompt("Alice").contains("Alice"))
        assertTrue(WakeWordProfile("Hey Zalmoxis", 3).isEnrolled)
        assertTrue(ProsodyUrgencyDetector.isUrgentVoiceCue("normal", 180))
        assertEquals(2, HapticCuePattern.COMMITMENT_SAVED.durationsMs.size)
        assertEquals("Line A\nLine B", WhiteboardStitcher.mergeOverlappingOcr(listOf("Line A", "Line A\nLine B")))
    }

    @Test
    fun section5And6_powerUserAndTrust() {
        assertEquals("http://100.64.0.2:11434/v1", LanInferenceEndpoint("ollama", "100.64.0.2", 11434, "qwen").baseUrl)
        assertTrue(InAppSqlConsole.validateQuery("SELECT count(*) FROM memory_facts"))
        assertEquals("Hello World", PromptTemplateLibrary.render(PromptTemplate("/hi", "Hello {{name}}"), mapOf("name" to "World")))

        assertEquals(VaultUnlockMode.DECOY, DuressVaultPolicy.evaluatePin("decoy", "prim", "decoy"))
        assertTrue(ExpiringNoteRule("n1", 0L, 7).isExpired(8L * 86_400_000L))
        assertTrue(CiphertextBlobProof("a".repeat(64), false).verifiedZeroKnowledge)
        assertEquals(150L, DifferentialPrivacyDiagnostics.bucketLatencyMs(142L, 50L))
        assertTrue(MdmManagedPolicy(enforceLocalOnly = true, disableCloudProviders = true, requireBiometricLock = true).enforceLocalOnly)
    }
}
