package com.zalmoxis.app
import org.junit.Test
import org.junit.Assert.*
class ReachPersistenceTest {
    @Test fun changesAreNotDuplicated() {
        assertEquals(listOf("c"),ReachWatch.changes(listOf("a","b"),listOf("b","c","c")))
    }
    @Test fun stableFingerprint() {
        assertEquals(ReachPersistence.hash("public source"),ReachPersistence.hash("public source"))
        assertNotEquals(ReachPersistence.hash("public source"),ReachPersistence.hash("changed source"))
    }
}
