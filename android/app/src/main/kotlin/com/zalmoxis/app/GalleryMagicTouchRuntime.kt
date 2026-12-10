/*
 * Copyright 2026 Google LLC
 *
 * Licensed under the Apache License, Version 2.0.
 * Adapted from Google AI Edge Gallery Android 1.0.24 SegmenterFactory and ScrapbookViewModel.
 */
package com.zalmoxis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.tasks.components.containers.NormalizedKeypoint
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.interactivesegmenter.InteractiveSegmenter
import com.google.mediapipe.tasks.vision.interactivesegmenter.InteractiveSegmenterOptions
import com.google.mediapipe.tasks.vision.interactivesegmenter.Stroke
import java.io.File
import java.nio.ByteOrder

/** MediaPipe Magic touch runtime from Gallery's Scrapbook task. Coordinates are normalized 0..1. */
internal class GalleryMagicTouchRuntime private constructor(
    private val segmenter: InteractiveSegmenter,
) : AutoCloseable {
    @Synchronized
    fun cutout(source: Bitmap, points: List<Pair<Float, Float>>): Bitmap {
        require(points.isNotEmpty()) { "Tap the subject in the image first." }
        val safePoints = points.map { (x, y) ->
            require(x.isFinite() && y.isFinite())
            NormalizedKeypoint.create(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
        }
        val stroke = Stroke.builder()
            .setBrushMode(Stroke.BrushMode.POSITIVE)
            .setPoints(safePoints)
            .setCompleted(true)
            .build()
        BitmapImageBuilder(source).build().use { image ->
            segmenter.setImage(image)
            val result = segmenter.segment(listOf(stroke))
            try {
                val buffer = ByteBufferExtractor.extract(result).order(ByteOrder.nativeOrder()).asFloatBuffer()
                val pixels = IntArray(source.width * source.height)
                val sourcePixels = IntArray(pixels.size)
                source.getPixels(sourcePixels, 0, source.width, 0, 0, source.width, source.height)
                val available = minOf(pixels.size, buffer.remaining())
                for (i in 0 until available) {
                    pixels[i] = if (buffer.get() > MASK_THRESHOLD) sourcePixels[i] else Color.TRANSPARENT
                }
                return Bitmap.createBitmap(pixels, source.width, source.height, Bitmap.Config.ARGB_8888)
            } finally {
                result.close()
            }
        }
    }

    override fun close() = segmenter.close()

    companion object {
        private const val MASK_THRESHOLD = 0.5f
        private const val WARMUP_SIZE = 64

        fun open(context: Context, modelFile: File): GalleryMagicTouchRuntime {
            require(modelFile.isFile && modelFile.length() > 0) { "Magic touch model is not installed." }
            LocalModelCatalog.verify(context, modelFile)
            val gpu = createVerified(context, modelFile, Delegate.GPU)
            val segmenter = gpu ?: create(context, modelFile, Delegate.CPU)
            return GalleryMagicTouchRuntime(segmenter)
        }

        private fun create(context: Context, file: File, delegate: Delegate): InteractiveSegmenter =
            InteractiveSegmenter.createFromOptions(
                context,
                InteractiveSegmenterOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath(file.absolutePath).setDelegate(delegate).build())
                    .build(),
            )

        private fun createVerified(context: Context, file: File, delegate: Delegate): InteractiveSegmenter? {
            var segmenter: InteractiveSegmenter? = null
            return try {
                segmenter = create(context, file, delegate)
                val image = createBitmap(WARMUP_SIZE, WARMUP_SIZE)
                val stroke = Stroke.builder()
                    .setBrushMode(Stroke.BrushMode.POSITIVE)
                    .setPoints(listOf(NormalizedKeypoint.create(0.5f, 0.5f)))
                    .setCompleted(true)
                    .build()
                BitmapImageBuilder(image).build().use { mpImage ->
                    segmenter.setImage(mpImage)
                    segmenter.segment(listOf(stroke)).close()
                }
                segmenter
            } catch (_: Exception) {
                segmenter?.close()
                null
            }
        }
    }
}
