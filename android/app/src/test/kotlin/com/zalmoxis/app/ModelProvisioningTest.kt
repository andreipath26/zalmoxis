package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ModelProvisioningTest {

    private fun receiptFor(entry: ModelCatalogEntry, name: String = entry.fileName, size: Long = entry.sizeBytes,
                           sha: String = entry.sha256, valid: Boolean = true) = LocalModel(
        name = name,
        file = File("/nonexistent/$name"),
        sizeBytes = size,
        sha256 = sha,
        sourceDescription = "test",
        licenseStatus = "test",
        importedAtEpochMs = 0L,
        provenanceValid = valid,
    )

    private val text = ModelProvisioningManager.requiredEntryFor(ModelCapability.TEXT_AND_COMMITMENTS)!!
    private val multimodal = ModelProvisioningManager.requiredEntryFor(ModelCapability.MULTIMODAL_AUDIO_VISION)!!

    @Test
    fun noModelsMeansNothingReady() {
        val none = ModelProvisioningManager.inspectStatus(emptyList())
        assertFalse(none.allRequiredInstalled)
        assertEquals(1, none.missingEntries.size)
        assertFalse(none.capabilityReadiness[ModelCapability.TEXT_AND_COMMITMENTS] == true)
    }

    @Test
    fun verifiedGalleryReceiptMarksBothSharedCapabilitiesReady() {
        val textOnly = ModelProvisioningManager.inspectStatus(listOf(receiptFor(text)))
        assertTrue(textOnly.capabilityReadiness[ModelCapability.TEXT_AND_COMMITMENTS] == true)
        assertTrue(textOnly.capabilityReadiness[ModelCapability.MULTIMODAL_AUDIO_VISION] == true)
        assertTrue(textOnly.allRequiredInstalled)
        assertEquals(0, textOnly.missingEntries.size)

        val all = ModelProvisioningManager.inspectStatus(listOf(receiptFor(text), receiptFor(multimodal)))
        assertTrue(all.allRequiredInstalled)
    }

    @Test
    fun renamedFileWithWrongDigestIsNotReady() {
        // e.g. an arbitrary .litertlm renamed to the pinned filename: legacy receipt records its real digest.
        val renamed = receiptFor(text, sha = "0".repeat(64))
        assertFalse(ModelProvisioningManager.inspectStatus(listOf(renamed)).capabilityReadiness[ModelCapability.TEXT_AND_COMMITMENTS] == true)
    }

    @Test
    fun truncatedFileIsNotReady() {
        val truncated = receiptFor(text, size = text.sizeBytes - 1)
        assertFalse(ModelProvisioningManager.isVerifiedInstall(text, truncated))
    }

    @Test
    fun invalidProvenanceIsNotReady() {
        assertFalse(ModelProvisioningManager.isVerifiedInstall(text, receiptFor(text, valid = false)))
    }

    @Test
    fun correctDigestUnderWrongNameIsNotReady() {
        assertFalse(ModelProvisioningManager.isVerifiedInstall(text, receiptFor(text, name = "other.litertlm")))
    }

    @Test
    fun digestComparisonIsCaseInsensitive() {
        assertTrue(ModelProvisioningManager.isVerifiedInstall(text, receiptFor(text, sha = text.sha256.uppercase())))
    }
}
