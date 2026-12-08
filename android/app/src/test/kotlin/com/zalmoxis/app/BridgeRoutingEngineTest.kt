package com.zalmoxis.app

import com.zalmoxis.app.bridge.BridgeRoutingLog
import com.zalmoxis.app.bridge.MercuryFallbackChain
import com.zalmoxis.app.bridge.PreUnderstandingModule
import com.zalmoxis.app.bridge.PromptCachePolicy
import com.zalmoxis.app.bridge.ProviderEndpoint
import com.zalmoxis.app.bridge.ProviderTier
import com.zalmoxis.app.bridge.RoutingLogEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeRoutingEngineTest {

    @Test
    fun `pre-understanding redacts secrets and deduplicates lines`() {
        val raw = """
            Summarize project roadmap
            Summarize project roadmap
            API key sk-proj-1234567890abcdef
            password: supersecretvalue
        """.trimIndent()
        val res = PreUnderstandingModule.compressAndRedact(raw)
        assertTrue(res.redactedCount >= 2)
        assertFalse(res.compressedText.contains("1234567890abcdef"))
        assertFalse(res.compressedText.contains("supersecretvalue"))
        assertTrue(res.compressedChars < res.originalChars)
    }

    @Test
    fun `prompt cache policy applies 1_25x write and 0_1x hit pricing`() {
        val cache = mutableSetOf<String>()
        val (missCost, hit1) = PromptCachePolicy.computeEffectiveTokens(100, "prefix-hash-1", cache)
        assertFalse(hit1)
        assertEquals(125, missCost)

        val (hitCost, hit2) = PromptCachePolicy.computeEffectiveTokens(100, "prefix-hash-1", cache)
        assertTrue(hit2)
        assertEquals(10, hitCost)
    }

    @Test
    fun `mercury fallback chain routes sensitive or offline queries on-device and fails over cleanly`() {
        val endpoints = listOf(
            ProviderEndpoint("litert-local", "LiteRT On-Device", ProviderTier.ON_DEVICE, true, true, "AIR_GAPPED"),
            ProviderEndpoint("local-kiln-desktop", "Desktop KILN", ProviderTier.LOCAL_DESKTOP_KILN, false, true, "LOCAL_ENCRYPTED"),
            ProviderEndpoint("hosted-mcp-bridge", "Hosted MCP", ProviderTier.HOSTED_MCP_BRIDGE, true, false, "HOSTED_ISOLATED"),
        )
        val sensitive = MercuryFallbackChain.resolveWithFailover(
            preferredIds = listOf("hosted-mcp-bridge"),
            isNetworkAvailable = true,
            requiresImage = false,
            isSensitiveQuery = true,
            endpoints = endpoints,
        )
        assertEquals("litert-local", sensitive.selectedEndpoint.id)

        val failover = MercuryFallbackChain.resolveWithFailover(
            preferredIds = listOf("local-kiln-desktop", "hosted-mcp-bridge"),
            isNetworkAvailable = true,
            requiresImage = false,
            isSensitiveQuery = false,
            endpoints = endpoints,
        )
        assertEquals("hosted-mcp-bridge", failover.selectedEndpoint.id)

        BridgeRoutingLog.clearForTesting()
        BridgeRoutingLog.record(RoutingLogEntry(1000L, "HYBRID", "hosted-mcp-bridge", null, 10, true, true))
        assertEquals(1, BridgeRoutingLog.listRecent().size)
    }
}
