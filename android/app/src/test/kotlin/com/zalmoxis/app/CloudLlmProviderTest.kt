package com.zalmoxis.app

import com.zalmoxis.app.cloud.CloudLlmProviderClient
import com.zalmoxis.app.cloud.CloudProviderKind
import com.zalmoxis.app.expansion.ProviderBudget
import com.zalmoxis.app.expansion.ProviderCostCircuitBreaker
import com.zalmoxis.app.security.EgressGuardPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudLlmProviderTest {

    @Test
    fun buildsAndParsesOpenAiAndAnthropicPayloads() {
        val openaiReq = CloudLlmProviderClient.buildRequestBody(
            CloudProviderKind.OPENAI,
            "gpt-4o-mini",
            "Be concise.",
            "Hello",
        )
        assertTrue(openaiReq.contains("gpt-4o-mini"))
        assertTrue(openaiReq.contains("Be concise."))

        val openaiResp = """{"choices":[{"message":{"content":"Hi from OpenAI"}}]}"""
        assertEquals("Hi from OpenAI", CloudLlmProviderClient.parseResponseText(CloudProviderKind.OPENAI, openaiResp))

        val anthropicReq = CloudLlmProviderClient.buildRequestBody(
            CloudProviderKind.ANTHROPIC,
            "claude-3-5-haiku-latest",
            "Be concise.",
            "Hello",
        )
        assertTrue(anthropicReq.contains("claude-3-5-haiku-latest"))
        assertTrue(anthropicReq.contains("\"system\":\"Be concise.\""))

        val anthropicResp = """{"content":[{"type":"text","text":"Hi from Claude"}]}"""
        assertEquals("Hi from Claude", CloudLlmProviderClient.parseResponseText(CloudProviderKind.ANTHROPIC, anthropicResp))
    }

    @Test
    fun enforcesHttpsEgressAndDailyBudgetCapsForAllProviders() {
        assertEquals(10, CloudProviderKind.values().size)
        CloudProviderKind.values().forEach { provider ->
            assertTrue("Expected HTTPS egress valid for ${provider.name}", EgressGuardPolicy.validateOutboundUrl(provider.endpointUrl).first)
            if (provider != CloudProviderKind.ANTHROPIC) {
                val req = CloudLlmProviderClient.buildRequestBody(provider, provider.defaultModel, "Sys", "Ping")
                assertTrue(req.contains(provider.defaultModel))
            }
        }
        assertFalse(ProviderCostCircuitBreaker.canSpend(ProviderBudget("OPENAI", 2.0, 2.0), 0.01))
        assertTrue(ProviderCostCircuitBreaker.canSpend(ProviderBudget("OPENAI", 2.0, 1.5), 0.01))
    }
}
