package com.zalmoxis.app.runtime

import android.content.Context
import com.zalmoxis.app.LocalMemoryCore
import com.zalmoxis.app.MemoryFact
import com.zalmoxis.app.MemoryScopePolicy
import com.zalmoxis.app.OnDeviceInferenceRuntime
import com.zalmoxis.app.air.AirRuntimeOrchestrator
import com.zalmoxis.app.air.AirSolveOutcome
import com.zalmoxis.app.air.AirTelemetryStore
import com.zalmoxis.app.bridge.BridgeRoutingLog
import com.zalmoxis.app.bridge.MercuryFallbackChain
import com.zalmoxis.app.bridge.PreUnderstandingModule
import com.zalmoxis.app.bridge.ProviderEndpoint
import com.zalmoxis.app.bridge.ProviderRouter
import com.zalmoxis.app.bridge.ProviderTier
import com.zalmoxis.app.bridge.RoutingLogEntry
import com.zalmoxis.app.cloud.CloudLlmProviderClient
import com.zalmoxis.app.cloud.CloudProviderSettings
import com.zalmoxis.app.cloud.CloudProviderSettingsStore
import com.zalmoxis.app.execution.InstantSkills
import com.zalmoxis.app.expansion.AuditLogEntry
import com.zalmoxis.app.expansion.ConfidentialContactGuard
import com.zalmoxis.app.expansion.OfflineAuditLog
import com.zalmoxis.app.security.EgressGuardPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Unified 7-tier inference and provider routing orchestrator.
 *
 * Strictly enforces routing precedence:
 * 1. Deterministic local skills (InstantSkills / calculators / date-time)
 * 2. AIR symbolic, temporal, causal, contradiction, and HDC reasoning
 * 3. Confirmed local knowledge retrieval (FTS5 + confirmed memory citations)
 * 4. Compatible on-device runtime (LiteRT-LM / llama.cpp GGUF)
 * 5. Authorized self-hosted LAN / desktop inference
 * 6. Official account-authorized / MCP-relay bridge handoff
 * 7. Optional opt-in BYOK cloud provider (never enabled unless user opts in)
 */
enum class InferenceRouteTier(val rank: Int, val label: String) {
    LOCAL_SKILL(1, "Tier 1 · Deterministic Local Skill"),
    AIR_SYMBOLIC(2, "Tier 2 · AIR Symbolic & HDC"),
    LOCAL_KNOWLEDGE(3, "Tier 3 · Confirmed Local Knowledge"),
    LOCAL_MODEL(4, "Tier 4 · On-Device Model"),
    SELF_HOSTED(5, "Tier 5 · Self-Hosted Desktop/LAN"),
    MCP_RELAY(6, "Tier 6 · Official MCP Relay"),
    CLOUD_BYOK(7, "Tier 7 · Opt-In Cloud BYOK"),
    ABSTAINED(0, "Abstained · Safe Boundary"),
}

data class InferenceRoutePlan(
    val selectedTier: InferenceRouteTier,
    val endpointId: String,
    val fallbackReason: String? = null,
    val blockedReason: String? = null,
    val privacyTags: Set<String> = emptySet(),
)

data class OrchestratedInferenceResult(
    val tier: InferenceRouteTier,
    val responseText: String,
    val metricsLabel: String,
    val statusLabel: String,
    val providerLabel: String? = null,
    val latencyMs: Long = 0L,
    val fallbackReason: String? = null,
)

/**
 * Per-provider circuit breaker + exponential backoff policy so transient provider
 * outages fail over cleanly instead of wedging UI turns.
 */
object ProviderHealthRegistry {
    private data class ProviderHealth(
        val consecutiveFailures: Int,
        val openUntilMs: Long,
        val lastError: String?,
    )

    private val states = ConcurrentHashMap<String, ProviderHealth>()
    private const val MAX_FAILURES = 3
    private const val OPEN_WINDOW_MS = 60_000L

    fun isHealthy(providerId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val current = states[providerId] ?: return true
        if (current.consecutiveFailures < MAX_FAILURES) return true
        if (nowMs >= current.openUntilMs) {
            states.remove(providerId)
            return true
        }
        return false
    }

    fun recordSuccess(providerId: String) {
        states.remove(providerId)
    }

    fun recordFailure(providerId: String, reason: String?, nowMs: Long = System.currentTimeMillis()) {
        states.compute(providerId) { _, prev ->
            val nextCount = (prev?.consecutiveFailures ?: 0) + 1
            ProviderHealth(
                consecutiveFailures = nextCount,
                openUntilMs = nowMs + OPEN_WINDOW_MS,
                lastError = reason?.take(120),
            )
        }
    }

    fun lastError(providerId: String): String? = states[providerId]?.lastError

    fun resetForTesting() {
        states.clear()
    }
}

object UnifiedInferenceOrchestrator {
    private val confidentialContactGuard = ConfidentialContactGuard()

    fun detectPrivacyTags(prompt: String): Set<String> = buildSet {
        if (prompt.contains("Confidential", ignoreCase = true) ||
            prompt.contains("Private", ignoreCase = true) ||
            prompt.contains("Secret", ignoreCase = true)
        ) {
            add("Confidential")
        }
    }

    /**
     * Resolves an explicit routing plan across Tiers 4..7 using ProviderRouter & MercuryFallbackChain,
     * applying privacy guards, health circuit breakers, and network constraints consistently.
     */
    fun planModelOrRemoteRoute(
        prompt: String,
        hasLocalModel: Boolean,
        localSupportsImages: Boolean,
        requiresImage: Boolean,
        isNetworkAvailable: Boolean,
        selfHostedEnabled: Boolean,
        selfHostedEndpointUrl: String? = null,
        mcpRelayConnected: Boolean,
        cloudSettings: CloudProviderSettings,
        requestedProviderId: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): InferenceRoutePlan {
        val tags = detectPrivacyTags(prompt)
        val isSensitive = !confidentialContactGuard.allowCloudRouting(tags, contactIdentifier = null)

        val localEndpoint = ProviderEndpoint(
            id = "on-device-runtime",
            displayName = "On-Device Inference Runtime",
            tier = ProviderTier.ON_DEVICE,
            isAvailable = hasLocalModel,
            supportsImages = localSupportsImages,
            privacyLevel = "AIR_GAPPED",
        )
        val selfHostedOk = selfHostedEnabled &&
            !selfHostedEndpointUrl.isNullOrBlank() &&
            ProviderHealthRegistry.isHealthy("self-hosted-lan", nowMs)
        val selfHostedEndpoint = ProviderEndpoint(
            id = "self-hosted-lan",
            displayName = "Authorized Self-Hosted Inference",
            tier = ProviderTier.LOCAL_DESKTOP_KILN,
            isAvailable = selfHostedOk,
            supportsImages = false,
            privacyLevel = "LOCAL_ENCRYPTED",
        )
        val mcpOk = mcpRelayConnected && !isSensitive && isNetworkAvailable &&
            ProviderHealthRegistry.isHealthy("mcp-relay", nowMs)
        val mcpEndpoint = ProviderEndpoint(
            id = "mcp-relay",
            displayName = "Authorized MCP Relay",
            tier = ProviderTier.HOSTED_MCP_BRIDGE,
            isAvailable = mcpOk,
            supportsImages = false,
            privacyLevel = "HOSTED_ISOLATED",
        )

        val endpoints = listOf(localEndpoint, selfHostedEndpoint, mcpEndpoint)

        if (hasLocalModel && (!requiresImage || localSupportsImages) &&
            (isSensitive || !isNetworkAvailable || requestedProviderId == null || requestedProviderId == "on-device-runtime")
        ) {
            val res = ProviderRouter.resolveRoute(
                requestedProviderId = "on-device-runtime",
                isNetworkAvailable = isNetworkAvailable,
                requiresImage = requiresImage,
                isSensitiveMemoryQuery = isSensitive,
                configuredEndpoints = endpoints,
            )
            if (res.canExecute) {
                return InferenceRoutePlan(
                    selectedTier = InferenceRouteTier.LOCAL_MODEL,
                    endpointId = res.selectedEndpoint.id,
                    fallbackReason = res.fallbackReason,
                    privacyTags = tags,
                )
            }
        }

        if (isSensitive) {
            return InferenceRoutePlan(
                selectedTier = InferenceRouteTier.ABSTAINED,
                endpointId = "confidential-guard",
                blockedReason = "Blocked by ConfidentialContactGuard: prompts marked Confidential/Private stay local-only.",
                privacyTags = tags,
            )
        }

        if (!isNetworkAvailable) {
            return InferenceRoutePlan(
                selectedTier = InferenceRouteTier.ABSTAINED,
                endpointId = "offline-guard",
                blockedReason = "Device is offline and no compatible local model is loaded.",
                privacyTags = tags,
            )
        }

        // Priority 5 -> 6 via MercuryFallbackChain & ProviderRouter
        val chainPrefs = listOfNotNull(
            requestedProviderId?.takeIf { it != "cloud-byok" },
            "self-hosted-lan",
            "mcp-relay",
        )
        val route = MercuryFallbackChain.resolveWithFailover(
            preferredIds = chainPrefs,
            isNetworkAvailable = isNetworkAvailable,
            requiresImage = requiresImage,
            isSensitiveQuery = false,
            endpoints = endpoints,
        )
        if (route.canExecute && route.selectedEndpoint.tier == ProviderTier.LOCAL_DESKTOP_KILN) {
            return InferenceRoutePlan(
                selectedTier = InferenceRouteTier.SELF_HOSTED,
                endpointId = route.selectedEndpoint.id,
                fallbackReason = route.fallbackReason,
                privacyTags = tags,
            )
        }
        if (route.canExecute && route.selectedEndpoint.tier == ProviderTier.HOSTED_MCP_BRIDGE) {
            return InferenceRoutePlan(
                selectedTier = InferenceRouteTier.MCP_RELAY,
                endpointId = route.selectedEndpoint.id,
                fallbackReason = route.fallbackReason,
                privacyTags = tags,
            )
        }

        // Priority 7: Opt-in BYOK cloud provider
        if (cloudSettings.enabled) {
            val providerId = "cloud-${cloudSettings.provider.name.lowercase()}"
            if (!ProviderHealthRegistry.isHealthy(providerId, nowMs)) {
                return InferenceRoutePlan(
                    selectedTier = InferenceRouteTier.ABSTAINED,
                    endpointId = providerId,
                    blockedReason = "${cloudSettings.provider.displayName} circuit breaker open after repeated errors (${ProviderHealthRegistry.lastError(providerId) ?: "unavailable"}).",
                    privacyTags = tags,
                )
            }
            val (egressOk, egressReason) = EgressGuardPolicy.validateOutboundUrl(cloudSettings.resolvedEndpointUrl())
            if (!egressOk) {
                return InferenceRoutePlan(
                    selectedTier = InferenceRouteTier.ABSTAINED,
                    endpointId = providerId,
                    blockedReason = "Blocked by EgressGuardPolicy: $egressReason",
                    privacyTags = tags,
                )
            }
            return InferenceRoutePlan(
                selectedTier = InferenceRouteTier.CLOUD_BYOK,
                endpointId = providerId,
                privacyTags = tags,
            )
        }

        return InferenceRoutePlan(
            selectedTier = InferenceRouteTier.ABSTAINED,
            endpointId = "none",
            blockedReason = "This request requires a local model (or enabling an opt-in Cloud/Self-Hosted provider in Workspace).",
            privacyTags = tags,
        )
    }

    /**
     * Executes Tiers 1..3 purely deterministically/locally without network or SLM calls.
     */
    internal suspend fun tryResolveBeforeModel(
        query: String,
        confirmedFacts: List<MemoryFact>,
        memoryCore: LocalMemoryCore? = null,
        hasImage: Boolean = false,
    ): OrchestratedInferenceResult? {
        if (hasImage) return null
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return null

        // Tier 1: Deterministic Instant Skills
        InstantSkills.tryExecute(trimmed)?.let { instant ->
            AirTelemetryStore.recordDeterministicHit(instant.skillName, instant.executionTimeMs)
            return OrchestratedInferenceResult(
                tier = InferenceRouteTier.LOCAL_SKILL,
                responseText = instant.resultText,
                metricsLabel = "Tier 1 Deterministic (${instant.skillName}) · 0 tokens · ${instant.executionTimeMs} ms",
                statusLabel = "Solved offline by deterministic local skill.",
                latencyMs = instant.executionTimeMs,
            )
        }

        // Tier 2: AIR Symbolic / Factual / Contradiction / Temporal / HDC reasoning
        when (val air = AirRuntimeOrchestrator.trySolveFromConfirmedMemory(trimmed, confirmedFacts)) {
            is AirSolveOutcome.Solved -> {
                AirTelemetryStore.recordAirHit(air.solverTier, air.latencyMs)
                return OrchestratedInferenceResult(
                    tier = InferenceRouteTier.AIR_SYMBOLIC,
                    responseText = air.answerText,
                    metricsLabel = "Tier 2 AIR (${air.solverTier.name}) · 0 LLM tokens · ${air.latencyMs} ms",
                    statusLabel = "Solved locally via AIR reasoning.",
                    latencyMs = air.latencyMs,
                )
            }
            is AirSolveOutcome.Abstained -> {
                if (air.conflictingValues.isNotEmpty()) {
                    AirTelemetryStore.recordAbstention(air.reason, air.latencyMs)
                    return OrchestratedInferenceResult(
                        tier = InferenceRouteTier.ABSTAINED,
                        responseText = air.reason,
                        metricsLabel = "Tier 2 AIR Abstained (conflict) · ${air.latencyMs} ms",
                        statusLabel = "Conflicting local memory facts detected; confirm before acting.",
                        latencyMs = air.latencyMs,
                    )
                }
                AirTelemetryStore.recordAbstention(air.reason, air.latencyMs)
            }
        }

        // Tier 3: Confirmed local FTS5 knowledge retrieval for explicit "search knowledge:" queries
        val knowledgePrefix = listOf("search knowledge:", "knowledge:", "find in my notes:")
            .firstOrNull { trimmed.startsWith(it, ignoreCase = true) }
        if (knowledgePrefix != null && memoryCore != null) {
            val started = System.nanoTime()
            val q = trimmed.substring(knowledgePrefix.length).trim()
            val hits = memoryCore.searchFts(
                MemoryScopePolicy.PERSONAL_USER,
                MemoryScopePolicy.PERSONAL_CLIENT,
                q,
                limit = 5,
            )
            val ms = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(0L)
            if (hits.isNotEmpty()) {
                val formatted = buildString {
                    appendLine("Confirmed from SQLite FTS5 Knowledge (0 LLM tokens):")
                    hits.forEachIndexed { idx, node ->
                        appendLine("[${idx + 1}] ${node.content.take(240)} (ref=${node.id.take(8)})")
                    }
                }.trim()
                return OrchestratedInferenceResult(
                    tier = InferenceRouteTier.LOCAL_KNOWLEDGE,
                    responseText = formatted,
                    metricsLabel = "Tier 3 Local FTS5 · ${hits.size} source(s) · 0 LLM tokens · $ms ms",
                    statusLabel = "Retrieved from confirmed local FTS5 storage.",
                    latencyMs = ms,
                )
            }
        }

        return null
    }

    /**
     * Unified remote cloud execution wrapped with ProviderRouter planning, PreUnderstanding compression/redaction,
     * timeout, bounded retries with exponential backoff, health circuit-breaking, and BridgeRoutingLog.
     */
    suspend fun executeCloudViaRouter(
        context: Context,
        settings: CloudProviderSettings = CloudProviderSettingsStore.load(context),
        systemPrompt: String,
        userPrompt: String,
        isNetworkAvailable: Boolean = true,
        auditLog: OfflineAuditLog? = null,
        maxRetries: Int = 1,
        timeoutMs: Long = 45_000L,
    ): OrchestratedInferenceResult {
        val plan = planModelOrRemoteRoute(
            prompt = userPrompt,
            hasLocalModel = false,
            localSupportsImages = false,
            requiresImage = false,
            isNetworkAvailable = isNetworkAvailable,
            selfHostedEnabled = false,
            mcpRelayConnected = false,
            cloudSettings = settings,
        )
        if (plan.selectedTier != InferenceRouteTier.CLOUD_BYOK) {
            val reason = plan.blockedReason ?: "Cloud routing blocked by policy."
            auditLog?.record(
                AuditLogEntry(
                    timestampMs = System.currentTimeMillis(),
                    category = "provider_routing",
                    target = plan.endpointId,
                    allowed = false,
                    detail = reason,
                )
            )
            error(reason)
        }

        val redacted = PreUnderstandingModule.compressAndRedact(userPrompt, maxChars = 6000)
        val providerId = plan.endpointId
        var lastError: Exception? = null
        val startedNs = System.nanoTime()

        for (attempt in 0..maxRetries) {
            try {
                val res = withTimeout(timeoutMs) {
                    CloudLlmProviderClient.complete(
                        context = context,
                        settings = settings,
                        systemPrompt = systemPrompt,
                        userPrompt = redacted.compressedText.ifBlank { userPrompt },
                    )
                }
                val elapsed = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)
                ProviderHealthRegistry.recordSuccess(providerId)
                AirTelemetryStore.recordRemoteCall(res.provider.displayName, elapsed)
                BridgeRoutingLog.record(
                    RoutingLogEntry(
                        timestampMs = System.currentTimeMillis(),
                        route = InferenceRouteTier.CLOUD_BYOK.name,
                        endpointId = "${res.provider.name}:${res.modelName}",
                        fallbackReason = null,
                        effectiveTokens = (redacted.compressedChars / 4).coerceAtLeast(1),
                        cacheHit = false,
                        e2eeEnabled = false,
                    )
                )
                auditLog?.record(
                    AuditLogEntry(
                        timestampMs = System.currentTimeMillis(),
                        category = "provider_routing",
                        target = res.provider.displayName,
                        allowed = true,
                        detail = "Completed in $elapsed ms (redactedSecrets=${redacted.redactedCount})",
                    )
                )
                return OrchestratedInferenceResult(
                    tier = InferenceRouteTier.CLOUD_BYOK,
                    responseText = res.text,
                    metricsLabel = "Tier 7 Cloud BYOK: ${res.provider.displayName} (${res.modelName}) · $elapsed ms",
                    statusLabel = "Answered via ${res.provider.displayName} (routed & redacted).",
                    providerLabel = res.provider.displayName,
                    latencyMs = elapsed,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                lastError = error
                if (attempt < maxRetries && isTransientFailure(error)) {
                    delay(250L * (attempt + 1))
                } else {
                    break
                }
            }
        }

        ProviderHealthRegistry.recordFailure(providerId, lastError?.message)
        BridgeRoutingLog.record(
            RoutingLogEntry(
                timestampMs = System.currentTimeMillis(),
                route = "CLOUD_BYOK_FAILED",
                endpointId = providerId,
                fallbackReason = lastError?.message?.take(120),
                effectiveTokens = 0,
                cacheHit = false,
                e2eeEnabled = false,
            )
        )
        throw lastError ?: IllegalStateException("Cloud provider request failed.")
    }

    /**
     * Streams local model output while tracking telemetry and digesting context bounds consistently.
     */
    internal fun streamLocalModel(
        runtime: OnDeviceInferenceRuntime,
        prompt: String,
        imageFile: File? = null,
    ): Flow<String> {
        BridgeRoutingLog.record(
            RoutingLogEntry(
                timestampMs = System.currentTimeMillis(),
                route = InferenceRouteTier.LOCAL_MODEL.name,
                endpointId = "${runtime.runtimeName}:${runtime.backendName}",
                fallbackReason = null,
                effectiveTokens = (prompt.length / 4).coerceAtLeast(1),
                cacheHit = false,
                e2eeEnabled = true,
            )
        )
        return runtime.stream(prompt, imageFile).flowOn(Dispatchers.Default)
    }

    internal suspend fun loadConfirmedFacts(memoryCore: LocalMemoryCore): List<MemoryFact> = withContext(Dispatchers.IO) {
        memoryCore.listFacts(MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT)
    }

    private fun isTransientFailure(error: Exception): Boolean {
        val msg = error.message.orEmpty().lowercase()
        return msg.contains("timeout") || msg.contains("timed out") || msg.contains("429") || msg.contains("503") || msg.contains("502")
    }

    internal fun promptSha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
