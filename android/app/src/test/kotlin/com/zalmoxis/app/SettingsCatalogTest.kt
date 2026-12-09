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
}
