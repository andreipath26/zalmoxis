package com.zalmoxis.app

import com.zalmoxis.app.proactive.AgentReachObserver
import org.junit.Assert.assertEquals
import org.junit.Test

class AgentReachObserverTest {

    @Test
    fun `records adapter success, failure, and policy denial counts without content`() {
        AgentReachObserver.clearForTesting()
        AgentReachObserver.recordSuccess("github_search", 140L)
        AgentReachObserver.recordFailure("github_fetch", 85L, "SocketTimeoutException")
        AgentReachObserver.recordPolicyDenial("web_fetch", "Domain not in explicit scope")

        val stats = AgentReachObserver.snapshotAll().associateBy { it.adapterName }
        assertEquals(1, stats["github_search"]?.successCount)
        assertEquals(140L, stats["github_search"]?.lastLatencyMs)
        assertEquals(1, stats["github_fetch"]?.failureCount)
        assertEquals(1, stats["web_fetch"]?.policyDeniedCount)
    }
}
