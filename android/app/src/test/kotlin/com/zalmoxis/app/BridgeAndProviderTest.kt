package com.zalmoxis.app

import com.zalmoxis.app.bridge.NectarLinkCryptoPolicy
import com.zalmoxis.app.bridge.ProviderEndpoint
import com.zalmoxis.app.bridge.ProviderRouter
import com.zalmoxis.app.bridge.ProviderTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeAndProviderTest {

    @Test
    fun testNectarLinkE2EERoundtrip() {
        val pairingSecret = "super-secret-local-pairing-code-2026"
        val key = NectarLinkCryptoPolicy.deriveSharedKey(pairingSecret)

        val plaintext = "{\"action\":\"inference\",\"prompt\":\"Summarize contract\",\"model\":\"local-gemma\"}"
        val envelope = NectarLinkCryptoPolicy.encrypt(plaintext, key)

        assertNotNull(envelope.ivHex)
        assertNotNull(envelope.tagHex)
        assertNotNull(envelope.ciphertextHex)

        val decrypted = NectarLinkCryptoPolicy.decrypt(envelope, key)
        assertEquals(plaintext, decrypted)
    }

    @Test
    fun testProviderRouterEnforcesOnDeviceForSensitiveQueries() {
        val localEndpoint = ProviderEndpoint("local-litert", "On-Device", ProviderTier.ON_DEVICE, true, true, "AIR_GAPPED")
        val cloudEndpoint = ProviderEndpoint("hosted-deepseek", "Cloud DeepSeek", ProviderTier.HOSTED_MCP_BRIDGE, true, false, "HOSTED_ISOLATED")

        val res = ProviderRouter.resolveRoute(
            requestedProviderId = "hosted-deepseek",
            isNetworkAvailable = true,
            requiresImage = false,
            isSensitiveMemoryQuery = true, // SENSITIVE
            configuredEndpoints = listOf(localEndpoint, cloudEndpoint),
        )

        assertEquals("local-litert", res.selectedEndpoint.id)
        assertTrue(res.fallbackReason?.contains("Enforced on-device routing") == true)
    }

    @Test
    fun unavailableLocalProviderDoesNotBecomeExecutable() {
        val cloud = ProviderEndpoint("cloud", "Cloud", ProviderTier.HOSTED_MCP_BRIDGE, true, true, "HOSTED_ISOLATED")
        val missing = ProviderRouter.resolveRoute("cloud", true, false, true, listOf(cloud))
        assertEquals(ProviderTier.ON_DEVICE, missing.selectedEndpoint.tier)
        assertTrue(!missing.canExecute)
    }

    @Test
    fun selectsCompatibleAvailableLocalModel() {
        val unavailable = ProviderEndpoint("missing", "Missing", ProviderTier.ON_DEVICE, false, true, "AIR_GAPPED")
        val text = ProviderEndpoint("text", "Text", ProviderTier.ON_DEVICE, true, false, "AIR_GAPPED")
        val vision = ProviderEndpoint("vision", "Vision", ProviderTier.ON_DEVICE, true, true, "AIR_GAPPED")
        val result = ProviderRouter.resolveRoute(null, false, true, false, listOf(unavailable, text, vision))
        assertEquals("vision", result.selectedEndpoint.id)
        assertTrue(result.canExecute)
        assertTrue(!ProviderRouter.resolveRoute(null, false, true, false, listOf(text)).canExecute)
    }

    @Test
    fun testProviderRouterOfflineFallback() {
        val localEndpoint = ProviderEndpoint("local-litert", "On-Device", ProviderTier.ON_DEVICE, true, true, "AIR_GAPPED")
        val cloudEndpoint = ProviderEndpoint("hosted-claude", "Cloud Claude", ProviderTier.HOSTED_MCP_BRIDGE, true, true, "HOSTED_ISOLATED")

        val res = ProviderRouter.resolveRoute(
            requestedProviderId = "hosted-claude",
            isNetworkAvailable = false, // OFFLINE
            requiresImage = false,
            isSensitiveMemoryQuery = false,
            configuredEndpoints = listOf(localEndpoint, cloudEndpoint),
        )

        assertEquals("local-litert", res.selectedEndpoint.id)
        assertTrue(res.fallbackReason?.contains("Offline") == true)
    }

    @Test
    fun testProviderRouterImageSupportFallback() {
        val localEndpoint = ProviderEndpoint("local-litert", "On-Device", ProviderTier.ON_DEVICE, true, true, "AIR_GAPPED")
        val cloudEndpointNoVision = ProviderEndpoint("hosted-chatgpt", "Cloud ChatGPT", ProviderTier.HOSTED_MCP_BRIDGE, true, false, "HOSTED_ISOLATED")

        val res = ProviderRouter.resolveRoute(
            requestedProviderId = "hosted-chatgpt",
            isNetworkAvailable = true,
            requiresImage = true, // REQUIRES IMAGE
            isSensitiveMemoryQuery = false,
            configuredEndpoints = listOf(localEndpoint, cloudEndpointNoVision),
        )

        assertEquals("local-litert", res.selectedEndpoint.id)
        assertTrue(res.fallbackReason?.contains("does not support images") == true)
    }
}
