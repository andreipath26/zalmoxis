package com.zalmoxis.app

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GgufHeaderProbeTest {
    @Test
    fun acceptsSupportedLittleEndianHeader() {
        val file = File.createTempFile("zalmoxis", ".gguf")
        try {
            file.writeBytes(ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
                .put("GGUF".toByteArray()).putInt(3).putLong(12).putLong(4).array())
            val header = GgufHeaderProbe.inspect(file).getOrThrow()
            assertEquals(3, header.version)
            assertEquals(12L, header.tensorCount)
            assertEquals(4L, header.metadataCount)
        } finally { file.delete() }
    }

    @Test
    fun rejectsInvalidMagic() {
        val file = File.createTempFile("zalmoxis", ".gguf")
        try {
            file.writeBytes(ByteArray(24))
            assertTrue(GgufHeaderProbe.inspect(file).exceptionOrNull()?.message.orEmpty().contains("magic"))
        } finally { file.delete() }
    }
}
