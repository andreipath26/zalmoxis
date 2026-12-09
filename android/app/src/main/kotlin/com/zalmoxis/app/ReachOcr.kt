package com.zalmoxis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Bundled Latin-script recognition. No cloud requests or model-generated text. */
internal object ReachOcr {
    private suspend fun recognize(bitmap: Bitmap): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            return suspendCancellableCoroutine { continuation ->
                recognizer.process(InputImage.fromBitmap(bitmap,0))
                    .addOnSuccessListener { if(continuation.isActive) continuation.resume(it.text) }
                    .addOnFailureListener { if(continuation.isActive) continuation.resumeWithException(it) }
            }
        } finally { recognizer.close() }
    }
    suspend fun extract(file: File): String = withTimeout(45000L) {
        withContext(Dispatchers.IO) {
            require(file.isFile && file.length() in 1..32L*1024*1024)
            if(file.extension.equals("pdf",true)) {
                ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        val result=StringBuilder()
                        for(i in 0 until minOf(renderer.pageCount,8)) {
                            renderer.openPage(i).use { page ->
                                val scale=minOf(1600.0/page.width,1600.0/page.height,2.0)
                                val bitmap=Bitmap.createBitmap((page.width*scale).toInt().coerceAtLeast(1),(page.height*scale).toInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888)
                                try {
                                    bitmap.eraseColor(android.graphics.Color.WHITE)
                                    page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    result.append("Page ").append(i+1).append(":\n").append(recognize(bitmap)).append("\n")
                                } finally { bitmap.recycle() }
                            }
                        }
                        if(renderer.pageCount>8) result.append("\n[OCR limited to first eight pages]")
                        result.toString().take(64000)
                    }
                }
            } else {
                val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                BitmapFactory.decodeFile(file.path,bounds)
                require(bounds.outWidth>0 && bounds.outHeight>0)
                var sample=1
                while(maxOf(bounds.outWidth,bounds.outHeight)/sample>1600) sample*=2
                val bitmap=requireNotNull(BitmapFactory.decodeFile(file.path,BitmapFactory.Options().apply { inSampleSize=sample }))
                try { recognize(bitmap).take(64000) } finally { bitmap.recycle() }
            }
        }
    }
}
