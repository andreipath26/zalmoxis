package com.zalmoxis.app
import org.junit.Test
import org.junit.Assert.*
class ReachPlannerTest {
    @Test fun boundedPlans() {
        assertEquals(1,ReachPlanner.plan("Android versus Linux",ReachDepth.QUICK).size)
        val plan = ReachPlanner.plan("Android versus Linux",ReachDepth.DEEP)
        assertTrue(plan.contains("Android"))
        assertTrue(plan.contains("Linux"))
        assertTrue(plan.size <= 4)
    }
    @Test fun cooldownAndRecovery() {
        val id = "test-provider"
        repeat(3) { ReachCircuitBreaker.failure(id,1000L) }
        assertFalse(ReachCircuitBreaker.permits(id,1001L))
        assertTrue(ReachCircuitBreaker.permits(id,61000L))
        ReachCircuitBreaker.success(id)
        assertTrue(ReachCircuitBreaker.permits(id,1001L))
    }
}
