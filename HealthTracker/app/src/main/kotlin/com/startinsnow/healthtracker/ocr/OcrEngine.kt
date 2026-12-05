package com.startinsnow.healthtracker.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** 裝置端 OCR（ML Kit 內建模型，照片不離開手機）。 */
object OcrEngine {
    suspend fun recognize(context: Context, uri: Uri): List<OcrLine> = process(InputImage.fromFilePath(context, uri))

    /** 辨識記憶體中的圖（放大框選、增強對比後的影像）。 */
    suspend fun recognize(bitmap: android.graphics.Bitmap): List<OcrLine> = process(InputImage.fromBitmap(bitmap, 0))

    private suspend fun process(image: InputImage): List<OcrLine> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (!cont.isActive) return@addOnSuccessListener
                    val lines = result.textBlocks.flatMap { it.lines }.map { l ->
                        OcrLine(
                            l.text, l.boundingBox?.height() ?: 0,
                            l.boundingBox?.left ?: 0, l.boundingBox?.top ?: 0, l.boundingBox?.right ?: 0, l.boundingBox?.bottom ?: 0,
                        )
                    }
                    cont.resume(lines)
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resumeWithException(it)
                }
                .addOnCompleteListener {
                    recognizer.close()
                }
        }
    }
}
