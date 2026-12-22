package com.stripcheck.app.ml

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** [area] is the part of the photo that holds print, or null when nothing was read. */
data class OcrText(val text: String, val area: Rect?)

/** Reads print on the phone, in Latin letters and, for Hindi bills, Devanagari. */
class OcrReader {
    /** Also used directly by the live camera preview. */
    val latin: TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val devanagari = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())

    suspend fun read(photo: Bitmap): OcrText {
        val image = InputImage.fromBitmap(photo, 0)
        val main = latin.process(image).await()
        val lines = main.textBlocks.flatMap { it.lines }.map { it.text }.toMutableList()
        // The Devanagari model also reads Latin letters, less well. Only its Hindi lines are added.
        runCatching { devanagari.process(image).await() }.getOrNull()?.textBlocks.orEmpty()
            .flatMap { it.lines }.map { it.text }
            .filterTo(lines) { line -> line.any { it in '\u0900'..'\u097F' } }
        val area = main.textBlocks.mapNotNull { it.boundingBox }.reduceOrNull { all, box -> Rect(all).apply { union(box) } }
        return OcrText(lines.joinToString("\n"), area)
    }
}
