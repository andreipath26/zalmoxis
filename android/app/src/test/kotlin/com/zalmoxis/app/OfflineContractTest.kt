package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineContractTest {

    @Test
    fun `offline mode without model still keeps memory, today, tier1-2, and audit available`() {
        val report = OfflineContractEvaluator.evaluate(
            networkConnected = false,
            modelLoaded = false,
            loadedModelName = null,
            speechRecognitionAvailable = true,
            offlineTtsReady = true,
        )
        assertFalse(report.networkConnected)
        assertFalse(report.telemetrySent)
        assertFalse(report.crashReportsContainSensitiveData)

        val byId = report.capabilities.associateBy { it.id }
        assertEquals(OfflineCapabilityStatus.AVAILABLE_OFFLINE, byId["memory-vector"]?.status)
        assertEquals(OfflineCapabilityStatus.AVAILABLE_OFFLINE, byId["today-commitments"]?.status)
        assertEquals(OfflineCapabilityStatus.AVAILABLE_OFFLINE, byId["tier1-tier2"]?.status)
        assertEquals(OfflineCapabilityStatus.AVAILABLE_OFFLINE, byId["audit-export"]?.status)
        assertEquals(OfflineCapabilityStatus.REQUIRES_MODEL, byId["local-llm"]?.status)
        assertEquals(OfflineCapabilityStatus.REQUIRES_NETWORK, byId["network-research"]?.status)
    }

    @Test
    fun `loaded model promotes local llm to available offline`() {
        val report = OfflineContractEvaluator.evaluate(
            networkConnected = false,
            modelLoaded = true,
            loadedModelName = "Qwen2.5-1.5B-Instruct.litertlm",
            speechRecognitionAvailable = false,
            offlineTtsReady = true,
        )
        val llm = report.capabilities.first { it.id == "local-llm" }
        assertEquals(OfflineCapabilityStatus.AVAILABLE_OFFLINE, llm.status)
        assertTrue(llm.detail.contains("Qwen2.5-1.5B-Instruct.litertlm"))
    }
}
