package com.zalmoxis.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ModelTransferReliabilityTest {
    @Test fun resumeRangeMustMatchEntireRemainingFile() {
        assertTrue(ModelTransferEngine.isCompleteResumeRange(Triple(100L, 999L, 1000L), 100L, 1000L))
        assertTrue(ModelTransferEngine.isCompleteResumeRange(Triple(0L, 999L, 1000L), 0L, 1000L))
        assertFalse(ModelTransferEngine.isCompleteResumeRange(Triple(99L, 999L, 1000L), 100L, 1000L))
        assertFalse(ModelTransferEngine.isCompleteResumeRange(Triple(100L, 998L, 1000L), 100L, 1000L))
        assertFalse(ModelTransferEngine.isCompleteResumeRange(Triple(100L, 1000L, 1000L), 100L, 1000L))
        assertFalse(ModelTransferEngine.isCompleteResumeRange(Triple(100L, 999L, 1001L), 100L, 1000L))
        assertFalse(ModelTransferEngine.isCompleteResumeRange(Triple(1000L, 999L, 1000L), 1000L, 1000L))
        assertFalse(ModelTransferEngine.isCompleteResumeRange(Triple(0L, -1L, 0L), 0L, 0L))
    }

    @Test fun stagedModelRequiresPinnedLengthAndActualDigest() {
        val file = File.createTempFile("staged-model", ".part")
        val digest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        try {
            file.writeText("abc")
            assertTrue(LocalModelCatalog.matchesPinnedDigest(file, 3L, digest))
            assertFalse(LocalModelCatalog.matchesPinnedDigest(file, 4L, digest))
            assertFalse(LocalModelCatalog.matchesPinnedDigest(file, 3L, digest.take(32)))
            file.writeText("xyz")
            assertFalse(LocalModelCatalog.matchesPinnedDigest(file, 3L, digest))
        } finally {
            file.delete()
        }
        assertFalse(LocalModelCatalog.matchesPinnedDigest(file, 3L, digest))
    }
}
