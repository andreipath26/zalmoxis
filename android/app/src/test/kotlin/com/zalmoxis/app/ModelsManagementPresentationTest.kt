package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelsManagementPresentationTest {
    @Test
    fun installedButUnverifiedModelNeedsReview() {
        assertEquals(
            "Needs review",
            modelCatalogStatusLabel(installed = true, provenanceValid = false, compatible = true, recommended = true),
        )
    }

    @Test
    fun installedModelIsNotAutomaticallyCalledLoaded() {
        assertEquals(
            "Installed",
            modelCatalogStatusLabel(installed = true, provenanceValid = true, compatible = true, recommended = true),
        )
    }

    @Test
    fun incompatibleCatalogEntryIsNotRecommendedEvenIfItWouldOtherwiseBePreferred() {
        assertEquals(
            "Not recommended for this device",
            modelCatalogStatusLabel(installed = false, provenanceValid = true, compatible = false, recommended = true),
        )
    }

    @Test
    fun compatiblePreferredEntryIsMarkedRecommended() {
        assertEquals(
            "Recommended",
            modelCatalogStatusLabel(installed = false, provenanceValid = true, compatible = true, recommended = true),
        )
    }
}
