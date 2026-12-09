package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MemoryFactsPortabilityTest {
    @Test
    fun portableExportMatchesTheExistingFactImportContractAndEscapesJson() {
        val fact = MemoryFact(
            id = "fact-1",
            userId = MemoryScopePolicy.PERSONAL_USER,
            clientId = MemoryScopePolicy.PERSONAL_CLIENT,
            text = "Prefers \"short\" summaries\n",
            sourceType = "explicit_user",
            sourceRef = "conversation:abc",
            createdAt = 100L,
            modifiedAt = 200L,
            revision = 2,
        )

        val exported = memoryFactsExportJson(listOf(fact), 300L)

        assertEquals(
            """{"format":"zalmoxis-portable-export-v1","exported_at_ms":300,"facts":[{"id":"fact-1","text":"Prefers \\"short\\" summaries\\n","source_type":"explicit_user","source_ref":"conversation:abc","revision":2,"created_at":100,"modified_at":200}]}""",
            exported,
        )
        assertFalse(exported.contains("\"commitments\""))
        assertFalse(exported.contains("\"strict_rules\""))
    }
}
