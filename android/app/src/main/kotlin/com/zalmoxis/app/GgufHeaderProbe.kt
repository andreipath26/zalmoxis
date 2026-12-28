package com.zalmoxis.app

import java.io.File
import java.io.RandomAccessFile

/** Minimal, side-effect-free GGUF container validation before llama.cpp is invoked. */
internal object GgufHeaderProbe {
    private const val HEADER_BYTES = 24L
    private const val MAX_REASONABLE_COUNT = 100_000_000L

    data class Header(val version: Int, val tensorCount: Long, val metadataCount: Long)

    fun inspect(file: File): Result<Header> = runCatching {
        require(file.isFile) { "GGUF artifact is missing." }
        require(file.length() >= HEADER_BYTES) { "GGUF artifact is smaller than its header." }
        RandomAccessFile(file, "r").use { input ->
            val magic = ByteArray(4)
            input.readFully(magic)
            require(magic.contentEquals(byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte()))) {
                "GGUF magic bytes are invalid."
            }
            val version = Integer.reverseBytes(input.readInt())
            require(version in 2..3) { "Unsupported GGUF version: $version." }
            val tensorCount = Long.reverseBytes(input.readLong())
            val metadataCount = Long.reverseBytes(input.readLong())
            require(tensorCount in 0..MAX_REASONABLE_COUNT) { "GGUF tensor count is invalid." }
            require(metadataCount in 0..MAX_REASONABLE_COUNT) { "GGUF metadata count is invalid." }
            Header(version, tensorCount, metadataCount)
        }
    }
}
