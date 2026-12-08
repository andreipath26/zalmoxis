package com.zalmoxis.app

import com.zalmoxis.app.expansion.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class Expansion100PointTest {

    @Test
    fun batch6_researchSynthesisAndVoice() {
        val plan = DeepResearchPlanner.plan("local LLM latency")
        assertTrue(plan.subQueries.size >= 2)
        assertEquals(1, DeepResearchPlanner.deduplicateClaims(listOf("Claim A.", "claim a")).size)

        val labeled = HybridLocalWebSynthesizer.formatLabeledContext(listOf(HybridSourceChunk("Local", "Notes", "Body")))
        assertTrue(labeled.contains("[1][Local]"))

        val canvas = InteractiveCanvasSession("v1")
        assertEquals(2, canvas.update("v2").version)

        val chunks = MapReduceDocumentSynthesizer.chunkText("a".repeat(25_000), 12_000)
        assertEquals(3, chunks.size)

        val fw = ProjectContextFirewall("work")
        assertEquals(listOf("W1"), fw.filterScopedItems(listOf("work" to "W1", "personal" to "P1")))

        val resolved = InstructionPrecedenceLock.resolve(
            listOf(
                ScopedInstruction(InstructionTier.LEARNED_PREFERENCES, "style", "verbose"),
                ScopedInstruction(InstructionTier.EXPLICIT_USER_TURN, "style", "concise"),
            )
        )
        assertEquals("concise", resolved["style"])

        val barge = VoiceBargeInController()
        barge.startSpeaking()
        assertTrue(barge.onUserSpeechDetected())
        assertFalse(barge.isSpeaking)

        val table = ChatTableAndChartFormatter.parseCsvTable("Name,Score\nZalmoxis,100")
        assertEquals(listOf("Name", "Score"), table.headers)
        assertEquals(1, table.rows.size)

        val diff = DocumentSemanticDiffEngine.diff("Line 1", "Line 1\nLine 2")
        assertEquals(listOf("Line 2"), diff.addedLines)
    }

    @Test
    fun batch7_executiveProactiveLoop() {
        val audit = PreSendCommitmentAuditor.audit("Please see attached.", hasAttachment = false)
        assertFalse(audit.safeToExport)

        assertEquals(1, SentMessageOpenLoopDetector.detect("Thanks! I'll send the deck tomorrow.").size)
        assertEquals("UTC", TimezoneNormalizer.toUserZonedDateTime(0L, ZoneId.of("UTC")).zone.id)

        val filtered = NoiseFreeEmailDigest.filterPriorityHumans(
            listOf(
                EmailSummaryItem("1", "noreply@shop.com", "Receipt", false),
                EmailSummaryItem("2", "alice@acme.com", "Contract review", false),
            )
        )
        assertEquals(listOf("2"), filtered.map { it.id })

        assertTrue(CapacityOverloadMonitor.evaluate(10, 2.0, 8.0).overloaded)

        val ordered = TaskDependencyScheduler.orderExecutable(
            listOf(DependentTask("b", "Deploy", blockedById = "a"), DependentTask("a", "Build")),
            completedIds = emptySet(),
        )
        assertEquals("a", ordered.first().id)

        val brief = BotFreeMeetingBriefBuilder.build(listOf("Discussed Q4.", "Action: Alice sends deck."))
        assertEquals(1, brief.actionItems.size)
        assertTrue(ThreadReplySuggester.suggest("Q4", "Thu 2pm").defer.contains("Thu 2pm"))
        assertEquals(1, DelegationCadenceTracker.dueForFollowUp(listOf(DelegatedItem("1", "Bob", "Sign", 0L, 3)), 4L * 86_400_000L).size)
    }

    @Test
    fun batch8_autonomousWorkflowsAndOs() {
        assertTrue(SkillSandboxPolicy.isCapabilityAllowed(setOf("read_notes"), "read_notes"))
        assertFalse(SkillSandboxPolicy.isCapabilityAllowed(setOf("read_notes"), "network_egress"))
        assertTrue(ZeroCliTemplateMarketplace.builtInTemplates().size >= 4)

        val (next, dry) = BranchingWorkflowExecutor.evaluateBranch(BranchingNode("n1", "urgent", "escalate", "queue"), "Urgent invoice", dryRun = true)
        assertEquals("escalate", next)
        assertTrue(dry)

        assertEquals("zalmoxis_commitments", AndroidAppSearchIndexer.mapCommitment("1", "Ship APK").namespace)

        val secret = "test-secret".toByteArray()
        val sig = ChannelInteractiveApproval.signCallback("act1", "approve", secret)
        assertTrue(ChannelInteractiveApproval.verifyCallback("act1", "approve", sig, secret))

        assertFalse(AutonomousBudgetGuard.canContinue(AutonomousRunBudget(5, 1000, 5000L), 5, 100, 100L))
        assertEquals("local_1b_3b_free", StepModelRouter.selectModelTier("classify", localModelReady = true))
        assertTrue(LocalFileWatcherTrigger.shouldTriggerIngestion("meeting.vtt"))
        assertTrue(LoopbackWebhookReceiver.isAuthorizedLoopbackOrTailscale("100.64.0.5"))
    }

    @Test
    fun batch9_pkmCaptureAndMemoryEvolution() {
        val entries = listOf(NamespacedMemoryEntry("work", "1", "W"), NamespacedMemoryEntry("personal", "2", "P"))
        assertEquals(1, NamespaceMemoryIsolation.query(entries, "work").size)

        assertFalse(BatteryBudgetCapturePolicy.shouldRecordAmbientAudio(false, false, 50))
        assertTrue(BatteryBudgetCapturePolicy.isExpiredRawAudio(0L, 25L * 3600_000L, 24))

        val triaged = VoiceBrainDumpTriager.triage("Need to send invoice. Meeting at 3pm. Waiting on Bob. Great idea for v2.")
        assertEquals(1, triaged.tasks.size)
        assertEquals(1, triaged.events.size)
        assertEquals(1, triaged.waitingOn.size)
        assertEquals(1, triaged.notes.size)

        assertTrue(TransparentAutoTagger.suggestTags("Invoice for \$200").any { it.tag == "#finance" })
        assertTrue(KhojObsidianBridgeExporter.toJsonlLine("1", "Title", "Body").contains("\"id\":\"1\""))
        assertFalse(QuietHoursCheckInScheduler.shouldPing(23, 22, 7, true))

        val nextCard = SpacedRepetitionEngine.scheduleNext(ReviewCard("1", "Q", "A", 1, 0L), true, 1000L)
        assertEquals(2, nextCard.intervalDays)

        assertTrue(DuplicateNoteDetector.jaccardSimilarity("ship apk today", "ship apk today") > 0.9)
        assertNotNull(TimeTravelQueryParser.parse("what did we decide yesterday?"))
        assertTrue(CryptographicForgetEngine.buildCascadePlan().secureDeletePragmaApplied)
    }

    @Test
    fun batch10_trustCostAndPortability() {
        val meter = SessionCostMeter()
        meter.recordLocal(2000)
        meter.recordCloud(1000)
        val snap = meter.snapshot()
        assertEquals(2000, snap.localTokens)
        assertTrue(snap.estimatedLocalSavingsUsd > 0.0)

        assertTrue(AirplaneModeVerifier.verify(localOnlyMode = true, activeOutboundSockets = 0).verifiedOffline)
        assertTrue(ZeroAccountTrialPolicy.isUnlockedWithoutAccount())
        assertTrue(OpenPortabilityExporter.defaultManifest().formats.contains("markdown"))

        val dbg = PromptReplayDebugger()
        dbg.record(PromptReplayTrace("t1", "Prompt", listOf("m1"), listOf("search")))
        assertNotNull(dbg.find("t1"))

        val guard = ConfidentialContactGuard()
        guard.protectContact("ceo@acme.com")
        assertFalse(guard.allowCloudRouting(emptySet(), "ceo@acme.com"))
        assertFalse(guard.allowCloudRouting(setOf("Confidential"), null))

        assertEquals("new", OfflineConflictDiffResolver.suggestWinner(SyncConflictItem("1", "old", "new", 10L, 20L)))
        assertEquals(100, PrivacyScorecard(true, true, true, true).scorePercent)
    }
}
