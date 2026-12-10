package com.zalmoxis.app

import android.content.Context
import android.net.Uri
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.text.textembedder.TextEmbedder
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Optional real MediaPipe text embedding model, selected locally by the user.
 * Neural retrieval never substitutes fabricated vectors when the model cannot load. */
internal object ReachNeuralEmbedding {
    private fun model(c: Context) = File(c.filesDir,"reach-embedding.tflite")
    private fun galleryModel(c: Context) = File(File(c.filesDir, "models"), "embeddinggemma-2-740m.litertlm")
    fun available(c: Context) = model(c).isFile || galleryModel(c).isFile
    suspend fun install(c: Context,uri: Uri) = withContext(Dispatchers.IO) {
        val target=model(c)
        val temp=File(c.filesDir,"reach-embedding.partial")
        try {
            requireNotNull(c.contentResolver.openInputStream(uri)).use { input ->
                temp.outputStream().use { output ->
                    val buffer=ByteArray(8192)
                    var size=0L
                    while(true) {
                        val n=input.read(buffer)
                        if(n<0) break
                        size+=n
                        require(size<=128L*1024*1024) { "Embedding model too large" }
                        output.write(buffer,0,n)
                    }
                }
            }
            open(c,temp).use { embed(it,"model validation") }
            check(temp.renameTo(target))
        } finally { temp.delete() }
    }
    fun clear(c: Context) { model(c).delete() }
    private fun open(c: Context,file: File): TextEmbedder {
        val buffer=java.io.RandomAccessFile(file,"r").use { raf ->
            raf.channel.map(java.nio.channels.FileChannel.MapMode.READ_ONLY,0,raf.length())
        }
        val options=TextEmbedder.TextEmbedderOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetBuffer(buffer).build()).build()
        return TextEmbedder.createFromOptions(c,options)
    }
    private fun embed(engine: TextEmbedder,text: String): FloatArray {
        val v=engine.embed(text.take(2000)).embeddingResult().embeddings().first().floatEmbedding()
        require(v.isNotEmpty() && v.size<=4096 && v.all { it.isFinite() })
        return v
    }
    suspend fun galleryTextEmbedding(c: Context, text: String): FloatArray? = withContext(Dispatchers.IO) {
        val file = galleryModel(c)
        if (!file.isFile) return@withContext null
        runCatching {
            LocalModelCatalog.verify(c, file)
            GalleryUniversalEmbedder.open(c, file).use { it.embedText(text) }
        }.getOrNull()
    }

    suspend fun galleryImageEmbedding(c: Context, uri: Uri): FloatArray? = withContext(Dispatchers.IO) {
        val file = galleryModel(c)
        if (!file.isFile) return@withContext null
        runCatching {
            LocalModelCatalog.verify(c, file)
            val image = c.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
            GalleryUniversalEmbedder.open(c, file).use { it.embedImage(image) }
        }.getOrNull()
    }

    suspend fun galleryAudioEmbedding(c: Context, monoPcm: FloatArray, sampleRateHz: Int): FloatArray? =
        withContext(Dispatchers.IO) {
            val file = galleryModel(c)
            if (!file.isFile) return@withContext null
            runCatching {
                LocalModelCatalog.verify(c, file)
                GalleryUniversalEmbedder.open(c, file).use { it.embedAudio(monoPcm, sampleRateHz) }
            }.getOrNull()
        }

    suspend fun scores(c: Context,query: String,docs: List<ReachKnowledgeIndex.Document>): Map<String,Double> = withContext(Dispatchers.IO) {
        if(!available(c)) return@withContext emptyMap()
        val gallery = galleryModel(c)
        if (gallery.isFile) {
            runCatching {
                LocalModelCatalog.verify(c, gallery)
                GalleryUniversalEmbedder.open(c, gallery).use { engine ->
                    val q = engine.embedText(query) ?: return@use emptyMap()
                    docs.take(32).mapNotNull { d ->
                        val vector = engine.embedText(d.source.name+"\n"+d.text.take(1800)) ?: return@mapNotNull null
                        d.source.id to LocalMemoryVectorCodec.cosineSimilarity(q, vector)
                    }.toMap()
                }
            }.getOrNull()?.let { return@withContext it }
        }
        val fallback = model(c)
        if (!fallback.isFile) return@withContext emptyMap()
        open(c,fallback).use { engine ->
            val q=embed(engine,query)
            docs.take(32).associate { d ->
                d.source.id to LocalMemoryVectorCodec.cosineSimilarity(q,embed(engine,d.source.name+"\n"+d.text.take(1800)))
            }
        }
    }
}
