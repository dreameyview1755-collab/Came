package com.example.ai

import android.graphics.Bitmap
import com.example.core.QrScanResult
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Bundled offline QR & barcode scanner powered by com.google.mlkit:barcode-scanning:17.3.0.
 * Model ships inside the APK — zero internet download required.
 */
class QrCodeScannerEngine {

    private val scanner by lazy {
        val opts = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_AZTEC,
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_UPC_A
            )
            .build()
        BarcodeScanning.getClient(opts)
    }

    suspend fun scanBitmap(bitmap: Bitmap): QrScanResult? = suspendCancellableCoroutine { cont ->
        val input = InputImage.fromBitmap(bitmap, 0)
        val w = bitmap.width.coerceAtLeast(1).toFloat()
        val h = bitmap.height.coerceAtLeast(1).toFloat()

        scanner.process(input)
            .addOnSuccessListener { barcodes ->
                val b = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                if (b == null) {
                    if (cont.isActive) cont.resume(null)
                    return@addOnSuccessListener
                }
                val box = b.boundingBox
                val formatLabel = when (b.format) {
                    Barcode.FORMAT_QR_CODE -> "QR Code"
                    Barcode.FORMAT_EAN_13 -> "EAN-13"
                    Barcode.FORMAT_CODE_128 -> "Code 128"
                    Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
                    Barcode.FORMAT_AZTEC -> "Aztec"
                    Barcode.FORMAT_UPC_A -> "UPC-A"
                    else -> "Barcode"
                }
                val value = b.rawValue ?: ""
                val isUrl = value.startsWith("http://", ignoreCase = true) ||
                    value.startsWith("https://", ignoreCase = true)
                if (cont.isActive) {
                    cont.resume(
                        QrScanResult(
                            rawValue = value,
                            formatLabel = formatLabel,
                            isUrl = isUrl,
                            normLeft = (box?.left ?: 0) / w,
                            normTop = (box?.top ?: 0) / h,
                            normRight = (box?.right ?: bitmap.width) / w,
                            normBottom = (box?.bottom ?: bitmap.height) / h
                        )
                    )
                }
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(null)
            }
    }

    fun close() {
        runCatching { scanner.close() }
    }
}
