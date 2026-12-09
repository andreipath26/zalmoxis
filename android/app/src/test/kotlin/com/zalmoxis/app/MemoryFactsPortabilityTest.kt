package com.zalmoxis.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MemoryFactsPortabilityTest {
    @Test
    fun portableExportMatchesTheExistingFactImportContract() {
        val fact = MemoryFact(
            id = "fact-1",
            userId = MemoryScopePolicy.PERSONAL_USER,
            clientId = MemoryScopePolicy.PERSONAL_CLIENT,
            text = "Prefers concise summaries",
            sourceType = "explicit_user",
            sourceRef = "conversation:abc",
            createdAt = 100L,
            modifiedAt = 200L,
            revision = 2,
        )

        val exported = JSONObject(memoryFactsExportJson(listOf(fact), 300L))

        assertEquals("zalmoxis-portable-export-v1", exported.getString("format"))
        assertEquals(300L, exported.getLong("exported_at_ms"))
        assertEquals(1, exported.getJSONArray("facts").length())
        val exportedFact = exported.getJSONArray("facts").getJSONObject(0)
        assertEquals(fact.text, exportedFact.getString("text"))
        assertEquals(fact.sourceRef, exportedFact.getString("source_ref"))
        assertFalse(exported.has("commitments"))
        assertFalse(exported.has("strict_rules"))
    }
}
