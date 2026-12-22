package com.stripcheck.app.ml

import android.graphics.Bitmap
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage

/** Finds QR, Data Matrix and Code 128 codes. The model is inside the APK, so it works offline. */
class QrReader {
    /** Also used directly by the live camera preview. */
    val scanner: BarcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE, Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_CODE_128)
            .build(),
    )

    /** The first code in the photo that holds a batch, else the first code. */
    suspend fun read(photo: Bitmap): StripFields? {
        val codes = scanner.process(InputImage.fromBitmap(photo, 0)).await().mapNotNull { it.rawValue }.map(CodeParser::parse)
        return codes.firstOrNull { it.batch.isNotBlank() } ?: codes.firstOrNull()
    }
}
