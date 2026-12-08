package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelProvisioningTest {

    @Test
    fun inspectStatusDetectsMissingAndInstalledModels() {
        val noneInstalled = ModelProvisioningManager.inspectStatus(emptySet())
        assertFalse(noneInstalled.allRequiredInstalled)
        assertEquals(2, noneInstalled.missingEntries.size)
        assertFalse(noneInstalled.capabilityReadiness[ModelCapability.TEXT_AND_COMMITMENTS] == true)

        val textOnly = ModelProvisioningManager.inspectStatus(
            setOf("Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm")
        )
        assertTrue(textOnly.capabilityReadiness[ModelCapability.TEXT_AND_COMMITMENTS] == true)
        assertFalse(textOnly.capabilityReadiness[ModelCapability.MULTIMODAL_AUDIO_VISION] == true)
        assertEquals(1, textOnly.missingEntries.size)

        val allInstalled = ModelProvisioningManager.inspectStatus(
            setOf(
                "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
                "gemma-4-E2B-it.litertlm",
            )
        )
        assertTrue(allInstalled.allRequiredInstalled)
        assertEquals(0, allInstalled.missingEntries.size)
    }
}
