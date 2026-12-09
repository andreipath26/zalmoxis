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
    fun available(c: Context) = model(c).isFile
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
    suspend fun scores(c: Context,query: String,docs: List<ReachKnowledgeIndex.Document>): Map<String,Double> = withContext(Dispatchers.IO) {
        if(!available(c)) return@withContext emptyMap()
        open(c,model(c)).use { engine ->
            val q=embed(engine,query)
            docs.take(32).associate { d ->
                d.source.id to LocalMemoryVectorCodec.cosineSimilarity(q,embed(engine,d.source.name+"\n"+d.text.take(1800)))
            }
        }
    }
}
