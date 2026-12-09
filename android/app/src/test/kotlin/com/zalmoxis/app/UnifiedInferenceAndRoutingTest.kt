package com.zalmoxis.app

import com.zalmoxis.app.air.AirTelemetryStore
import com.zalmoxis.app.bridge.BridgeRoutingLog
import com.zalmoxis.app.cloud.CloudProviderKind
import com.zalmoxis.app.cloud.CloudProviderSettings
import com.zalmoxis.app.runtime.InferenceRouteTier
import com.zalmoxis.app.runtime.ProviderHealthRegistry
import com.zalmoxis.app.runtime.UnifiedInferenceOrchestrator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UnifiedInferenceAndRoutingTest {

    @Before
    fun resetState() {
        ProviderHealthRegistry.resetForTesting()
        BridgeRoutingLog.clearForTesting()
        AirTelemetryStore.resetForTesting()
    }

    @Test
    fun confidentialAndOfflineTrafficCannotEscapeLocalTiers() {
        val cloudOn = CloudProviderSettings(
            enabled = true,
            provider = CloudProviderKind.OPENAI,
            modelName = "gpt-4o-mini",
        )
        val confidentialPlan = UnifiedInferenceOrchestrator.planModelOrRemoteRoute(
            prompt = "Confidential: summarize my medical bill",
            hasLocalModel = false,
            localSupportsImages = false,
            requiresImage = false,
            isNetworkAvailable = true,
            selfHostedEnabled = false,
            mcpRelayConnected = true,
            cloudSettings = cloudOn,
        )
        assertEquals(InferenceRouteTier.ABSTAINED, confidentialPlan.selectedTier)
        assertTrue(confidentialPlan.blockedReason.orEmpty().contains("ConfidentialContactGuard"))

        val confidentialWithLocal = UnifiedInferenceOrchestrator.planModelOrRemoteRoute(
            prompt = "Private tax ID note",
            hasLocalModel = true,
            localSupportsImages = false,
            requiresImage = false,
            isNetworkAvailable = true,
            selfHostedEnabled = true,
            selfHostedEndpointUrl = "https://desktop.local",
            mcpRelayConnected = true,
            cloudSettings = cloudOn,
        )
        assertEquals(InferenceRouteTier.LOCAL_MODEL, confidentialWithLocal.selectedTier)

        val offlinePlan = UnifiedInferenceOrchestrator.planModelOrRemoteRoute(
            prompt = "Explain photosynthesis",
            hasLocalModel = false,
            localSupportsImages = false,
            requiresImage = false,
            isNetworkAvailable = false,
            selfHostedEnabled = false,
            mcpRelayConnected = true,
            cloudSettings = cloudOn,
        )
        assertEquals(InferenceRouteTier.ABSTAINED, offlinePlan.selectedTier)
        assertTrue(offlinePlan.blockedReason.orEmpty().contains("offline", ignoreCase = true))
    }

    @Test
    fun routingEnforcesStrictPrioritySelfHostedBeforeMcpBeforeByokAndRespectsCircuitBreaker() {
        val cloudOn = CloudProviderSettings(enabled = true, provider = CloudProviderKind.ANTHROPIC)

        val selfHostedFirst = UnifiedInferenceOrchestrator.planModelOrRemoteRoute(
            prompt = "Draft architectural memo",
            hasLocalModel = false,
            localSupportsImages = false,
            requiresImage = false,
            isNetworkAvailable = true,
            selfHostedEnabled = true,
            selfHostedEndpointUrl = "https://desktop.tailnet.ts.net",
            mcpRelayConnected = true,
            cloudSettings = cloudOn,
        )
        assertEquals(InferenceRouteTier.SELF_HOSTED, selfHostedFirst.selectedTier)

        // Trip self-hosted circuit breaker 3 times -> falls over cleanly to MCP_RELAY
        repeat(3) { ProviderHealthRegistry.recordFailure("self-hosted-lan", "timeout", nowMs = 1_000L) }
        val mcpFailover = UnifiedInferenceOrchestrator.planModelOrRemoteRoute(
            prompt = "Draft architectural memo",
            hasLocalModel = false,
            localSupportsImages = false,
            requiresImage = false,
            isNetworkAvailable = true,
            selfHostedEnabled = true,
            selfHostedEndpointUrl = "https://desktop.tailnet.ts.net",
            mcpRelayConnected = true,
            cloudSettings = cloudOn,
            nowMs = 2_000L,
        )
        assertEquals(InferenceRouteTier.MCP_RELAY, mcpFailover.selectedTier)

        // Trip MCP circuit breaker -> falls over cleanly to opt-in CLOUD_BYOK
        repeat(3) { ProviderHealthRegistry.recordFailure("mcp-relay", "HTTP 503", nowMs = 2_000L) }
        val cloudFallback = UnifiedInferenceOrchestrator.planModelOrRemoteRoute(
            prompt = "Draft architectural memo",
            hasLocalModel = false,
            localSupportsImages = false,
            requiresImage = false,
            isNetworkAvailable = true,
            selfHostedEnabled = true,
            selfHostedEndpointUrl = "https://desktop.tailnet.ts.net",
            mcpRelayConnected = true,
            cloudSettings = cloudOn,
            nowMs = 3_000L,
        )
        assertEquals(InferenceRouteTier.CLOUD_BYOK, cloudFallback.selectedTier)

        // Blocks SSRF/private custom BYOK URLs
        val badUrlCloud = cloudOn.copy(
            provider = CloudProviderKind.CUSTOM_OPENAI,
            customEndpointUrl = "http://169.254.169.254/latest",
        )
        val blockedSsrf = UnifiedInferenceOrchestrator.planModelOrRemoteRoute(
            prompt = "Normal question",
            hasLocalModel = false,
            localSupportsImages = false,
            requiresImage = false,
            isNetworkAvailable = true,
            selfHostedEnabled = false,
            mcpRelayConnected = false,
            cloudSettings = badUrlCloud,
            nowMs = 3_000L,
        )
        assertEquals(InferenceRouteTier.ABSTAINED, blockedSsrf.selectedTier)
        assertTrue(blockedSsrf.blockedReason.orEmpty().contains("EgressGuardPolicy"))
    }

    @Test
    fun deterministicSkillsAndAirResolveBeforeModelWithZeroLlmCalls() = runBlocking {
        val calcRes = UnifiedInferenceOrchestrator.tryResolveBeforeModel(
            query = "calculate 15% tip on 80",
            confirmedFacts = emptyList(),
        )
        assertNotNull(calcRes)
        assertEquals(InferenceRouteTier.LOCAL_SKILL, calcRes!!.tier)
        assertEquals(1, AirTelemetryStore.snapshot().deterministicHits)

        val facts = listOf(
            testFact("f-1", "Passport renewal date is 2027-04-12", 100L),
        )
        val airRes = UnifiedInferenceOrchestrator.tryResolveBeforeModel(
            query = "what is my passport renewal date?",
            confirmedFacts = facts,
        )
        assertNotNull(airRes)
        assertEquals(InferenceRouteTier.AIR_SYMBOLIC, airRes!!.tier)
        assertTrue(airRes.responseText.contains("2027-04-12"))

        val unknownRes = UnifiedInferenceOrchestrator.tryResolveBeforeModel(
            query = "Write a sonnet about autumn",
            confirmedFacts = facts,
        )
        assertNull(unknownRes)
    }
}
