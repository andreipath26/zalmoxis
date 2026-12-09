package com.zalmoxis.app

import android.content.Context
import kotlinx.coroutines.CancellationException

/** Only explicit user utterances can invoke these existing scoped capabilities. */
internal object VoiceTools {
    suspend fun execute(context: Context, utterance: String): String? {
        val text = utterance.trim()
        return try {
            val stopActive = LocalMemoryCore(context).use {
                runCatching { it.getAutonomySettings().emergencyStopActive }.getOrDefault(false)
            }
            if (stopActive) {
                return "Emergency Stop is active. Voice tool actions are paused until you reset safety controls."
            }
            if (text.startsWith("remember that ", ignoreCase = true)) {
                val fact = text.substring(14).trim()
                LocalMemoryCore(context).use { it.saveUserFact(MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT, fact) }
                "I saved that to your local memory."
            } else if (text.equals("what do you remember about me", true) || text.equals("what do you remember about me?", true)) {
                val facts = LocalMemoryCore(context).use { it.listFacts(MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT, 10) }
                if (facts.isEmpty()) "There are no saved facts yet." else facts.joinToString(". ") { it.text }
            } else if (text.startsWith("find github repositories for ", true)) {
                ReachPolicy.requirePublic(context)
                val hits = NativeResearch.searchRepositories(text.substringAfter(" for ").trim())
                if (hits.isEmpty()) "I found no matching repositories." else hits.take(3).joinToString(". ") { it.title + ": " + it.description }
            } else if (ReachPolicy.topic(context,text) != null) {
                GeneralWebResearch.brief(requireNotNull(ReachPolicy.topic(context,text)), context = context)
            } else if (text.equals("check my agent bridge",true)) {
                val connection=AgentBridgeClient.load(context)
                if(connection==null) "No agent bridge is paired." else if(AgentBridgeClient.status(connection)) "Your agent bridge is connected." else "Your agent bridge is unavailable."
            } else if(text.startsWith("send to my agent bridge ",true)) {
                val connection=AgentBridgeClient.load(context)
                if(connection==null) "No agent bridge is paired." else {
                    AgentBridgeClient.send(connection,text.substring(24).trim()); "I sent your request to the paired agent bridge."
                }
            } else if (text.equals("read my agent inbox",true)) {
                val connection=AgentBridgeClient.load(context)
                if(connection==null) "No agent bridge is paired." else {
                    val messages=AgentBridgeClient.inbox(connection).take(3)
                    if(messages.isEmpty()) "Your agent inbox is empty." else messages.joinToString(". ") { it.body.take(500) }
                }
            } else if(text.equals("read my agent replies",true)) {
                val connection=AgentBridgeClient.load(context)
                if(connection==null) "No agent bridge is paired." else {
                    val replies=AgentBridgeClient.outbox(connection).take(3)
                    if(replies.isEmpty()) "There are no replies." else replies.joinToString(". ") { it.reply?.take(500) ?: it.status }
                }
            } else if (
                text.equals("what is on my today brief", true) ||
                text.equals("what do i have today", true) ||
                text.equals("read my today brief", true) ||
                text.equals("list my commitments", true)
            ) {
                val open = LocalMemoryCore(context).use {
                    it.listCommitments(MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT, includeClosed = false)
                }
                val ranked = CommitmentEngine.rankForToday(open).take(4)
                if (ranked.isEmpty()) {
                    "Your Today brief is clear. You have no open commitments."
                } else {
                    ranked.joinToString(". ") { item ->
                        val due = item.record.dueLabel?.let { " due $it" } ?: ""
                        "${item.record.title}$due"
                    }
                }
            } else if (
                text.startsWith("search knowledge for ", true) ||
                text.startsWith("search my knowledge ", true) ||
                text.startsWith("what is my ", true) ||
                text.startsWith("recall ", true)
            ) {
                val facts = LocalMemoryCore(context).use {
                    it.listFacts(MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT, 100)
                }
                when (val air = com.zalmoxis.app.air.AirRuntimeOrchestrator.trySolveFromConfirmedMemory(text, facts)) {
                    is com.zalmoxis.app.air.AirSolveOutcome.Solved -> air.answerText
                    is com.zalmoxis.app.air.AirSolveOutcome.Abstained -> {
                        val query = text.substringAfter(" for ", "").ifBlank { text.substringAfter("knowledge ", "").ifBlank { text } }
                        val matches = LocalKnowledgeVault.search(context, query).take(2)
                        if (matches.isEmpty()) null
                        else matches.joinToString(". ") { "${it.source.name}: ${it.excerpt.take(180)}" }
                    }
                }
            } else {
                val instant = com.zalmoxis.app.execution.InstantSkills.tryExecute(text)
                if (instant != null) {
                    instant.resultText
                } else {
                    val proposal = CommitmentEngine.parseFromChat(text)?.copy(
                        sourceType = CommitmentSourceType.VOICE_NOTE,
                        sourceRef = "Voice",
                    )
                    if (proposal != null) {
                        LocalMemoryCore(context).use { store ->
                            val existing = store.listCommitments(
                                MemoryScopePolicy.PERSONAL_USER,
                                MemoryScopePolicy.PERSONAL_CLIENT,
                                includeClosed = false,
                            )
                            val conflict = CommitmentEngine.detectDuplicateOrConflict(proposal, existing)
                            val saved = store.saveCommitment(
                                MemoryScopePolicy.PERSONAL_USER,
                                MemoryScopePolicy.PERSONAL_CLIENT,
                                proposal = if (conflict != null) proposal.copy(uncertaintyNote = conflict.reason) else proposal,
                                conflictWithId = conflict?.existingId,
                            )
                            val due = saved.dueLabel?.let { " for $it" } ?: ""
                            if (conflict != null) {
                                "I queued ${saved.title}$due in Today for review because it may conflict with an existing item."
                            } else {
                                "Saved to Today: ${saved.title}$due."
                            }
                        }
                    } else null
                }
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { "I couldn't complete that request." }
    }
}
