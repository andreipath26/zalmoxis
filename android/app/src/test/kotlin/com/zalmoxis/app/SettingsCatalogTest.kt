package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCatalogTest {
    @Test fun emptySearchReturnsAllCategories() {
        assertEquals(SettingsCatalog.categories.size, SettingsCatalog.search("  ").size)
    }

    @Test fun searchIsCaseInsensitiveAndFindsKeywords() {
        assertEquals(listOf("voice"), SettingsCatalog.search("VoIcE").map { it.id })
        assertEquals(listOf("research"), SettingsCatalog.search("multilingual").map { it.id })
    }

    @Test fun searchFindsDescriptiveTextAndUnknownTermsReturnNoResults() {
        assertTrue(SettingsCatalog.search("temporary files").any { it.id == "storage" })
        assertTrue(SettingsCatalog.search("not-a-setting").isEmpty())
    }

    @Test fun categoryIdsAreUniqueAndAllRoutesResolve() {
        assertEquals(SettingsCatalog.categories.size, SettingsCatalog.categories.map { it.id }.toSet().size)
        SettingsCatalog.categories.forEach { assertEquals(it, SettingsCatalog.byId(it.id)) }
    }
    @Test fun searchableSettingsExposeSecurityResearchAndDeviceControls() {
        assertEquals(listOf("privacy"), SettingsCatalog.search("scoped grant").map { it.id })
        assertEquals(listOf("research"), SettingsCatalog.search("background research").map { it.id })
        assertEquals(listOf("performance"), SettingsCatalog.search("power saving").map { it.id })
        assertEquals(listOf("about"), SettingsCatalog.search("threat model").map { it.id })
    }

    @Test fun storageLabelsUseHumanReadableUnits() {
        assertEquals("512 B", settingsSizeLabel(512))
        assertEquals("1 KB", settingsSizeLabel(1024))
        assertEquals("1.0 MB", settingsSizeLabel(1024L * 1024L))
    }

    @Test fun permissionSummaryDistinguishesUnrequestedFromDenied() {
        assertEquals("Not requested by this build", permissionStateLabel(requested = false, granted = false))
        assertEquals("Not allowed", permissionStateLabel(requested = true, granted = false))
        assertEquals("Allowed", permissionStateLabel(requested = true, granted = true))
    }

}
