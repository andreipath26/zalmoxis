package com.zalmoxis.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class NativeGgufTest {
    @Test fun importsAndRoutesGguf() {
        assertTrue(LocalModelCatalog.supportedImportName("test.GGUF"))
        assertTrue(LocalModelCatalog.supportedImportName("test.litertlm"))
        assertFalse(LocalModelCatalog.supportedImportName("test.gguf.exe"))
        assertTrue(LocalInferenceRuntimeFactory.createFor(File("test.gguf")) is KilnLlamaCppRuntime)
    }
    @Test fun handlesSplitUtf8() {
        val decoder = GgufUtf8Stream()
        val bytes = "é".toByteArray(Charsets.UTF_8)
        assertEquals("", decoder.append(bytes.copyOfRange(0, 1)))
        assertEquals("é", decoder.append(bytes.copyOfRange(1, bytes.size)))
        assertEquals("", decoder.append(byteArrayOf(), true))
    }
}
