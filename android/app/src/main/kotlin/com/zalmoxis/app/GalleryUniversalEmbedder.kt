/*
 * Copyright 2026 Google LLC
 *
 * Licensed under the Apache License, Version 2.0.
 * The embedding API and MediaPipe UniversalEmbedder task match Google AI Edge Gallery 1.0.24.
 */
package com.zalmoxis.app

import android.content.Context
import com.google.mediapipe.tasks.components.containers.AudioData
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.retrieval.universalembedder.UniversalEmbedder
import com.google.mediapipe.tasks.retrieval.universalembedder.UniversalEmbedderOptions
import java.io.File

/**
 * EmbeddingGemma-2 runtime for text, images and audio. It returns vectors only; it is not a
 * generative model and cannot answer a prompt by itself.
 */
internal class GalleryUniversalEmbedder private constructor(
    private val engine: UniversalEmbedder,
) : AutoCloseable {
    @Synchronized
    fun embedText(text: String): FloatArray? = runCatching {
        validate(engine.embedText(text.take(MAX_TEXT_CHARS)).embeddings().firstOrNull()?.floatEmbedding())
    }.getOrNull()

    /** MediaPipe UniversalEmbedder treats ByteArray as an image modality. */
    @Synchronized
    fun embedImage(encodedImage: ByteArray): FloatArray? = runCatching {
        require(encodedImage.isNotEmpty())
        validate(engine.embedContent(listOf(encodedImage)).embeddings().firstOrNull()?.floatEmbedding())
    }.getOrNull()

    @Synchronized
    fun embedAudio(pcm: FloatArray, sampleRateHz: Int): FloatArray? = runCatching {
        require(pcm.isNotEmpty() && sampleRateHz in 8_000..192_000)
        val audio = AudioData.create(
            AudioData.AudioDataFormat.builder()
                .setNumOfChannels(1)
                .setSampleRate(sampleRateHz.toFloat())
                .build(),
            pcm.size,
        ).apply { load(pcm) }
        validate(engine.embedContent(listOf(audio)).embeddings().firstOrNull()?.floatEmbedding())
    }.getOrNull()

    /** Creates one cross-modal vector from the text and all supplied images, preserving order. */
    @Synchronized
    fun embedTextAndImages(text: String, images: List<ByteArray>): FloatArray? = runCatching {
        val content = buildList<Any> {
            if (text.isNotBlank()) add(text.take(MAX_TEXT_CHARS))
            images.filter { it.isNotEmpty() }.forEach(::add)
        }
        require(content.isNotEmpty())
        validate(engine.embedContent(content).embeddings().firstOrNull()?.floatEmbedding())
    }.getOrNull()

    override fun close() = engine.close()

    companion object {
        private const val MAX_TEXT_CHARS = 4_000

        fun open(context: Context, modelFile: File): GalleryUniversalEmbedder {
            require(modelFile.isFile && modelFile.length() > 0L) {
                "EmbeddingGemma-2 is not installed."
            }
            var lastError: Throwable? = null
            for (delegate in listOf(Delegate.GPU, Delegate.CPU)) {
                try {
                    val options = UniversalEmbedderOptions.builder()
                        .setBaseOptions(
                            BaseOptions.builder()
                                .setModelAssetPath(modelFile.absolutePath)
                                .setDelegate(delegate)
                                .build(),
                        )
                        .setL2Normalize(true)
                        .setTextDelegate(Delegate.CPU)
                        .setVisionDelegate(Delegate.CPU)
                        .setAudioDelegate(Delegate.CPU)
                        .build()
                    return GalleryUniversalEmbedder(
                        UniversalEmbedder.createFromOptions(context, options),
                    )
                } catch (error: Throwable) {
                    lastError = error
                }
            }
            throw IllegalStateException("MediaPipe could not initialize EmbeddingGemma-2.", lastError)
        }

        private fun validate(vector: FloatArray?): FloatArray? =
            vector?.takeIf { it.isNotEmpty() && it.size <= 16_384 && it.all(Float::isFinite) }
    }
}
