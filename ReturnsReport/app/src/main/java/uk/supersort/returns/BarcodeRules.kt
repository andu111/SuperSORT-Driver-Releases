package uk.supersort.returns

import com.google.mlkit.vision.barcode.common.Barcode

/**
 * Single place that decides which barcodes the app accepts.
 * For now: QR codes and Code 128, any content. Once the real labels are known,
 * tighten [isAccepted] (prefix / length / regex) and, if needed, [normalise].
 */
object BarcodeRules {
    val formats = intArrayOf(Barcode.FORMAT_QR_CODE, Barcode.FORMAT_CODE_128)

    fun formatName(format: Int): String = when (format) {
        Barcode.FORMAT_QR_CODE -> "QR"
        Barcode.FORMAT_CODE_128 -> "Code 128"
        else -> "Other"
    }

    fun normalise(raw: String): String = raw.trim()

    fun isAccepted(value: String): Boolean = value.isNotBlank()
}
