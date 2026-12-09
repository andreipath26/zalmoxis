package com.zalmoxis.app

import org.junit.Test
import org.junit.Assert.*
import java.io.ByteArrayOutputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import com.zalmoxis.app.knowledge.OfficeDocumentParser
import com.zalmoxis.app.knowledge.SafeZipArchiveExtractor

class ReachOfficeLimitsTest {
    private fun archive(name: String, data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry() }
        return out.toByteArray()
    }
    @Test fun readsPresentationText() {
        val bytes = archive("ppt/slides/slide1.xml","<a:t>Research evidence</a:t>".toByteArray())
        assertTrue(OfficeDocumentParser.extractTextFromOfficeZip("test.pptx",bytes).contains("Research evidence"))
    }
    @Test fun rejectsExpansionDuringRead() {
        val bytes = archive("data.txt",ByteArray(8192))
        try { SafeZipArchiveExtractor.extract(bytes,maxTotalBytes=1024); fail("Expected bounded rejection") }
        catch(_: IllegalArgumentException) {}
    }
}
