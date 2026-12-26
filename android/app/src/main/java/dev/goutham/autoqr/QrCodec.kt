package dev.goutham.autoqr

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import kotlin.math.max
import kotlin.math.roundToInt

/** The QR as a square grid. No quiet zone: whoever draws it must leave four modules clear. */
class QrGrid(val size: Int, private val dark: BooleanArray) {
    operator fun get(x: Int, y: Int) = dark[y * size + x]
}

object QrCodec {
    private val hints = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
    )

    fun encode(payload: String): QrGrid {
        // Naming a charset adds a marker some scanners trip on, so only do it when the text needs it.
        val hints = if (payload.all { it.code < 128 }) emptyMap() else mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")
        val matrix = Encoder.encode(payload, ErrorCorrectionLevel.M, hints).matrix
        val size = matrix.width
        return QrGrid(size, BooleanArray(size * size) { matrix.get(it % size, it / size).toInt() == 1 })
    }

    /** Every distinct QR text found. Screenshots vary wildly, so it retries at several sizes and inverted. */
    fun decode(bitmap: Bitmap): List<String> {
        val longest = max(bitmap.width, bitmap.height)
        val sizes = (listOf(longest) + listOf(1800, 1200, 800, 500).filter { it < longest })
        for (target in sizes) {
            val scaled = if (target == longest) bitmap else {
                val k = target.toFloat() / longest
                Bitmap.createScaledBitmap(bitmap, max(1, (bitmap.width * k).roundToInt()), max(1, (bitmap.height * k).roundToInt()), true)
            }
            val pixels = IntArray(scaled.width * scaled.height)
            scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
            val source = RGBLuminanceSource(scaled.width, scaled.height, pixels)
            for (view in listOf<LuminanceSource>(source, source.invert())) {
                val found = read(view)
                if (found.isNotEmpty()) return found
            }
        }
        return emptyList()
    }

    private fun read(source: LuminanceSource): List<String> {
        for (binarizer in listOf(HybridBinarizer(source), GlobalHistogramBinarizer(source))) {
            val image = BinaryBitmap(binarizer)
            try {
                val many = QRCodeMultiReader().decodeMultiple(image, hints).map { it.text }.distinct()
                if (many.isNotEmpty()) return many
            } catch (_: NotFoundException) {
            }
            try {
                return listOf(QRCodeReader().decode(image, hints).text)
            } catch (_: ReaderException) {
            }
        }
        return emptyList()
    }
}
