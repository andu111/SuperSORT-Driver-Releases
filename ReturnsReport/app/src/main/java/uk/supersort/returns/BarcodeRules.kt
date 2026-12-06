package uk.supersort.returns

import com.google.mlkit.vision.barcode.common.Barcode

/** How much we trust a scanned code as "the parcel's ID". */
enum class Rank { PRIMARY, FALLBACK }

/**
 * Single place that decides which barcodes the app accepts.
 *
 * Amazon labels carry several codes. Based on a sample label:
 *  - PRIMARY: the Data Matrix at the top-left of the white label, 2 letters + 10 digits (e.g. "UK" + number).
 *  - FALLBACK: the two Data Matrix codes in line at the bottom of the white label (same 16-char ID in both).
 *  - PRIMARY: yellow "Customer Return" / collection labels: the QR and the Code 128 both hold the same
 *    3 letters + 9 digits ID (e.g. "HPU" + number), also printed under the barcode.
 *  - Ignored: advert QR codes (URLs), the long Code 128 ("TD1" route code) and the other small codes.
 * These patterns come from ONE label; loosen or tighten them once more labels have been checked.
 */
object BarcodeRules {
    val formats = intArrayOf(Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_QR_CODE, Barcode.FORMAT_CODE_128)

    private val primary = Regex("^[A-Z]{2}\\d{10}$")
    private val customerReturn = Regex("^[A-Z]{3}\\d{9}$")
    private val fallback = Regex("^[A-Za-z0-9]{8,12}_[A-Za-z0-9]{1,4}_[A-Za-z0-9]{1,4}$")

    fun formatName(format: Int): String = when (format) {
        Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
        Barcode.FORMAT_QR_CODE -> "QR"
        Barcode.FORMAT_CODE_128 -> "Code 128"
        else -> "Other"
    }

    fun normalise(raw: String): String = raw.trim()

    /** Null = not a parcel code (ignore it). */
    fun classify(value: String): Rank? = when {
        primary.matches(value) || customerReturn.matches(value) -> Rank.PRIMARY
        fallback.matches(value) -> Rank.FALLBACK
        else -> null
    }
}
